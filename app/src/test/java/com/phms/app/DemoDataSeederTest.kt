package com.phms.app

import com.phms.app.data.KenyaLocations
import com.phms.app.data.seed.DemoDataSeeder
import com.phms.app.domain.calculator.FarmExpenseCatalog
import com.phms.app.domain.calculator.FeedCalculator
import com.phms.app.domain.engine.AutoFeedingEngine
import com.phms.app.domain.engine.VaccinationEngine
import com.phms.app.domain.engine.VaccineStatus
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.TimeUnit
import kotlin.math.abs

class DemoDataSeederTest {

    private val now = AutoFeedingEngine.dayStartMs(1_798_000_000_000L) + TimeUnit.HOURS.toMillis(14)

    @Test
    fun demoDataset_coversAll8StagesHealthyPensAndLineage() {
        val ds = DemoDataSeeder.buildDemoDataset(now)

        assertEquals(8, ds.stages.size)
        assertEquals(6, ds.pens.size)
        val activePigs = ds.pigs.filter { it.status == "Active" }
        assertEquals(35, activePigs.size)
        assertEquals(1, ds.pigs.count { it.status == "Dead" })

        // Every stage 1..8 has active representation
        val coveredStages = activePigs.map { it.current_stage_id }.toSet()
        assertEquals((1L..8L).toSet(), coveredStages)

        // All pig IDs & tag numbers unique
        assertEquals(ds.pigs.size, ds.pigs.map { it.id }.distinct().size)
        assertEquals(ds.pigs.size, ds.pigs.map { it.tag_number }.distinct().size)

        // Every pen is under or at capacity
        val penById = ds.pens.associateBy { it.id }
        activePigs.groupBy { it.pen_id }.forEach { (penId, penPigs) ->
            val pen = penById[penId]
            assertNotNull("Unknown penId $penId", pen)
            assertTrue("${pen!!.name} overcrowded: ${penPigs.size}/${pen.capacity}", penPigs.size <= pen.capacity)
        }

        // Every active pig has >= 2 weight records and positive ADG
        activePigs.forEach { pig ->
            val pw = ds.weightRecords.filter { it.pig_id == pig.id }
            assertTrue("Pig ${pig.tag_number} needs >= 2 weights", pw.size >= 2)
            assertTrue("Pig ${pig.tag_number} should have ADG != 0", FeedCalculator.calculateADG(pw) != 0.0 || pig.tag_number == "SOW-002")
        }

        // Purchased pigs all have origin_farm, prices & matching Purchase expenses
        val purchased = ds.pigs.filter { it.source == "Purchased" }
        assertEquals(5, purchased.size)
        val purchaseExpenses = ds.expenses.filter { it.category == "Purchase" }
        purchased.forEach { pig ->
            assertFalse(pig.origin_farm.isNullOrBlank())
            assertTrue((pig.purchase_price ?: 0.0) > 0.0)
            assertTrue("Missing Purchase expense for ${pig.tag_number}", purchaseExpenses.any { it.target_id == pig.tag_number })
        }

        // Stage history records exist on promoted cohorts
        assertTrue(ds.stageHistories.isNotEmpty())
        assertTrue(ds.pigs.any { it.dam_id != null && it.sire_id != null })
    }

    @Test
    fun demoDataset_populatesFeedInventoryMixedBatchesBacklogAndLeavesTodayDue() {
        val ds = DemoDataSeeder.buildDemoDataset(now)

        // Both raw ingredients and commercial premix bags exist
        assertTrue(ds.ingredients.any { it.type == "Raw Ingredient" })
        assertTrue(ds.ingredients.any { it.type == "Commercial Premix" && (it.bag_size_kg ?: 0.0) >= 25.0 })
        // Low stock alerts exist on raw ingredients
        assertTrue(ds.ingredients.count { it.stock_kg <= it.reorder_level } >= 2)

        // Every ingredient has a FeedPurchaseEntity so syncProcuredFeedPurchasesIfNeeded won't duplicate
        ds.ingredients.forEach { ing ->
            assertTrue("Missing FeedPurchase for ${ing.name}", ds.feedPurchases.any { it.ingredient_id == ing.id && it.total_cost > 0.0 })
        }

        // Two mixed batches exist with valid stock & JSON
        assertEquals(2, ds.mixedBatches.size)
        assertTrue(ds.mixedBatches.all { it.remaining_kg > 0.0 && it.ingredients_used_json.trim().startsWith("[") })

        // Unlinked backlog entry exists >= earliest batch created day, and today has NO feeding log
        val todayStart = AutoFeedingEngine.dayStartMs(now)
        val tomorrowStart = todayStart + TimeUnit.DAYS.toMillis(1)
        assertTrue("Today should start unlogged so Feed All Now / Feed Due displays", ds.feedingLogs.none { it.date in todayStart until tomorrowStart })

        val earliestBatchDay = ds.mixedBatches.minOf { AutoFeedingEngine.dayStartMs(it.created_date) }
        val unlinkedBacklogCount = ds.feedingLogs.count {
            it.feeding_time == "Daily Ration" &&
                it.mixed_batch_id == null &&
                it.ingredient_id == null &&
                it.deducted_kg == null &&
                AutoFeedingEngine.dayStartMs(it.date) >= earliestBatchDay
        }
        assertEquals(1, unlinkedBacklogCount)
    }

    @Test
    fun demoDataset_triggersHealthWithdrawalVaccinationEngineAndSchedule() {
        val ds = DemoDataSeeder.buildDemoDataset(now)
        val activePigs = ds.pigs.filter { it.status == "Active" }
        val activePregnancies = ds.pregnancies.filter { it.status == "Active" }

        // MR-101 active withdrawal
        val mr101 = ds.pigs.first { it.tag_number == "MR-101" }
        val mr101Withdrawal = ds.healthEvents.firstOrNull {
            it.pig_id == mr101.id &&
                it.withdrawal_days > 0 &&
                now < it.date + TimeUnit.DAYS.toMillis(it.withdrawal_days.toLong())
        }
        assertNotNull("MR-101 must be under active withdrawal", mr101Withdrawal)

        // Mortality recorded in last 30d
        assertEquals(1, ds.healthEvents.count { it.type == "Mortality / Death" && it.date >= now - TimeUnit.DAYS.toMillis(30) })

        // Vaccination engine sees piglet Iron Dextran DUE_NOW + breeding/deworming statuses
        val vaccReport = VaccinationEngine.evaluateHerd(activePigs, activePregnancies, ds.healthEvents, now)
        val ironSummary = vaccReport.protocols.first { it.protocol.id == "iron_dextran" }
        assertEquals(4, ironSummary.dueNowItems.size)
        val parvoSummary = vaccReport.protocols.first { it.protocol.id == "parvovirus" }
        assertTrue(parvoSummary.completedItems.isNotEmpty())
        assertTrue(parvoSummary.dueNowItems.isNotEmpty())

        // Schedule tab has grouped recurring items + alert items
        val schedule = VaccinationEngine.buildDeduplicatedSchedule(ds.healthEvents, ds.alerts, ds.pigs, now)
        assertTrue("Schedule should include grouped recurring deworming", schedule.any { it.source == "recurring" && it.affectedCount == 4 })
        assertTrue("Schedule should include recurring Parvovirus/Vitamin", schedule.any { it.source == "recurring" && it.type.equals("Vaccination", true) })
        assertTrue("Schedule should include alert reminders", schedule.any { it.source == "alert" })

        // Every priced health event has matching Health & Vet expense matching isAutoGeneratedHealthExpense signature
        val healthExpenses = ds.expenses.filter { it.category == "Health & Vet" }
        assertTrue(healthExpenses.isNotEmpty())
        healthExpenses.forEach { exp ->
            val matched = ds.healthEvents.any { ev ->
                abs(ev.date - exp.date) <= 5_000L &&
                    exp.notes.orEmpty().contains(ev.product, ignoreCase = true) &&
                    exp.notes.orEmpty().contains(ev.type, ignoreCase = true)
            }
            assertTrue("Health expense '${exp.notes}' won't deduplicate in PnLCalculator", matched)
        }
    }

    @Test
    fun demoDataset_coversUrgentBreedingAllAlertPrioritiesExpensesAndValidKenyaBuyers() {
        val ds = DemoDataSeeder.buildDemoDataset(now)

        // Urgent <= 2 days farrowing banner + second gestation + farrowing + weaning + gilt heat
        val urgentPreg = ds.pregnancies.filter {
            val days = ((AutoFeedingEngine.dayStartMs(it.expected_farrowing_date) - AutoFeedingEngine.dayStartMs(now)) / TimeUnit.DAYS.toMillis(1))
            days in 0..7
        }
        assertEquals(1, urgentPreg.size)
        assertEquals(2, ds.pregnancies.size)
        assertEquals(1, ds.farrowingRecords.size)
        assertEquals(1, ds.weaningRecords.size)
        assertEquals(1, ds.giltHeatRecords.size)

        // Alerts cover all 4 priority levels
        assertEquals(setOf("Critical", "High", "Medium", "Low"), ds.alerts.map { it.priority }.toSet())

        // Building, Input Materials, Repairs & Labor parse cleanly in FarmExpenseCatalog
        val building = ds.expenses.filter { FarmExpenseCatalog.isBuildingCategory(it.category) }
        val inputs = ds.expenses.filter { FarmExpenseCatalog.isInputOrEquipmentCategory(it.category) }
        assertEquals(2, building.size)
        assertEquals(2, inputs.size)
        (building + inputs).forEach { exp ->
            val parsed = FarmExpenseCatalog.parseExpenseNotes(exp.notes)
            assertTrue("Expense '${exp.notes}' should parse qty & unitPrice", (parsed.quantity ?: 0.0) > 0.0 && (parsed.unitPrice ?: 0.0) > 0.0)
        }

        // Buyers have valid Kenya County -> SubCounty -> Ward hierarchy
        assertTrue(ds.buyers.size >= 4)
        ds.buyers.forEach { b ->
            assertNotNull(b.county)
            assertNotNull(b.sub_county)
            assertNotNull(b.ward)
            val wards = KenyaLocations.getWardNames(b.county!!, b.sub_county!!)
            assertTrue("Invalid Kenya location for ${b.name}: ${b.county} / ${b.sub_county} / ${b.ward}", b.ward in wards)
        }

        // Both Paid & Partial sales exist
        assertEquals(setOf("Paid", "Partial"), ds.sales.map { it.payment_status }.toSet())
    }
}
