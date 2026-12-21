package com.phms.app

import com.phms.app.data.local.entity.AlertEntity
import com.phms.app.data.local.entity.HealthEventEntity
import com.phms.app.data.local.entity.PigEntity
import com.phms.app.data.local.entity.PregnancyEntity
import com.phms.app.domain.engine.AutoFeedingEngine
import com.phms.app.domain.engine.SwineVaccinationProtocols
import com.phms.app.domain.engine.VaccinationEngine
import com.phms.app.domain.engine.VaccineStatus
import org.junit.Assert.*
import org.junit.Test

class VaccinationEngineTest {

    private val dayMs = 86_400_000L
    private val now = AutoFeedingEngine.dayStartMs(1_765_000_000_000L) + 9 * 3_600_000L

    private fun pig(
        id: Long,
        tag: String,
        sex: String = "F",
        ageDays: Int,
        stageId: Long,
        status: String = "Active"
    ) = PigEntity(
        id = id,
        tag_number = tag,
        breed = "Large White",
        sex = sex,
        birth_date = now - ageDays * dayMs,
        source = "Born",
        pen_id = 1L,
        batch_id = null,
        current_stage_id = stageId,
        status = status
    )

    private fun event(
        id: Long,
        pigId: Long?,
        daysAgo: Int,
        type: String,
        product: String,
        repeatDays: Int = 0,
        targetScope: String = "Single Pig",
        diseaseName: String? = null,
        notes: String? = null
    ) = HealthEventEntity(
        id = id,
        pig_id = pigId,
        date = now - daysAgo * dayMs,
        type = type,
        product = product,
        dosage = "2 ml",
        route = "IM",
        withdrawal_days = 0,
        vet_name = "Vet",
        target_scope = targetScope,
        cost = 0.0,
        notes = notes,
        disease_name = diseaseName,
        repeat_interval_days = repeatDays
    )

    @Test
    fun pigletAgeRecommendations_showIronDueAndDoNotLeakToAdults() {
        val piglet = pig(1L, "PG-01", ageDays = 3, stageId = 1L)
        val sow = pig(2L, "SOW-01", ageDays = 400, stageId = 6L)

        val pigletEvals = VaccinationEngine.evaluatePig(piglet, null, emptyList(), now)
        val sowEvals = VaccinationEngine.evaluatePig(sow, null, emptyList(), now)

        val pigletIron = pigletEvals.find { it.protocol.id == "iron_dextran" }
        assertNotNull("3-day-old piglet should get Iron Dextran recommendation", pigletIron)
        assertEquals(VaccineStatus.DUE_NOW, pigletIron!!.status)

        assertNull("Adult sow should not be flagged for day-3 Iron Dextran", sowEvals.find { it.protocol.id == "iron_dextran" })
        assertNotNull("Adult sow should be recommended Parvovirus", sowEvals.find { it.protocol.id == "parvovirus" })
    }

    @Test
    fun existingParvovirusEvent_marksSowUpToDateAndCalculatesNextBooster() {
        val sow = pig(1L, "SOW-001", ageDays = 400, stageId = 6L)
        val ev = event(10L, sow.id, daysAgo = 30, type = "Vaccination", product = "Parvovirus Vaccine")

        val eval = VaccinationEngine.evaluatePig(sow, null, listOf(ev), now)
            .find { it.protocol.id == "parvovirus" }

        assertNotNull(eval)
        assertEquals(VaccineStatus.COMPLETED, eval!!.status)
        assertEquals(150, eval.daysUntilDue)
    }

    @Test
    fun recurringDeworming_becomesOverdueAfterIntervalPasses() {
        val grower = pig(1L, "GR-01", ageDays = 140, stageId = 3L)
        val oldDeworm = event(1L, grower.id, daysAgo = 95, type = "Deworming", product = "Ivermectin 1%", repeatDays = 90)

        val eval = VaccinationEngine.evaluatePig(grower, null, listOf(oldDeworm), now)
            .find { it.protocol.id == "deworming" }

        assertNotNull(eval)
        assertEquals(VaccineStatus.OVERDUE, eval!!.status)
        assertEquals(-5, eval.daysUntilDue)

        val freshDeworm = event(2L, grower.id, daysAgo = 10, type = "Deworming", product = "Ivermectin 1%", repeatDays = 90)
        val updated = VaccinationEngine.evaluatePig(grower, null, listOf(oldDeworm, freshDeworm), now)
            .find { it.protocol.id == "deworming" }
        assertEquals(VaccineStatus.COMPLETED, updated!!.status)
        assertEquals(80, updated.daysUntilDue)
    }

    @Test
    fun preFarrowingEcoli_triggersOnlyForPregnantSowsAndMatchesCurrentPregnancy() {
        val sow = pig(1L, "SOW-1", ageDays = 380, stageId = 6L)
        val preg = PregnancyEntity(
            id = 1L,
            sow_id = sow.id,
            insemination_date = now - 100 * dayMs,
            expected_farrowing_date = now + 14 * dayMs,
            status = "Active"
        )
        // Dose from a previous pregnancy should NOT satisfy the current pregnancy
        val oldDose = event(1L, sow.id, daysAgo = 150, type = "Vaccination", product = "E. coli / Clostridial Scours Vac")
        val before = VaccinationEngine.evaluatePig(sow, preg, listOf(oldDose), now)
            .find { it.protocol.id == "ecoli_prefarrow" }
        assertNotNull(before)
        assertEquals(VaccineStatus.OVERDUE, before!!.status) // due 21d pre-farrow, now 14d pre-farrow (-7d)

        // Current pregnancy dose marks it completed
        val currentDose = event(2L, sow.id, daysAgo = 10, type = "Vaccination", product = "E. coli / Clostridial (Pre-Farrowing)")
        val after = VaccinationEngine.evaluatePig(sow, preg, listOf(oldDose, currentDose), now)
            .find { it.protocol.id == "ecoli_prefarrow" }
        assertEquals(VaccineStatus.COMPLETED, after!!.status)
    }

    @Test
    fun keywordMatching_doesNotFalseMatchRecoveryOrUnrelatedScoursTreatment() {
        val ery = SwineVaccinationProtocols.findById("erysipelas")!!
        val ecoli = SwineVaccinationProtocols.findById("ecoli_prefarrow")!!
        val myco = SwineVaccinationProtocols.findById("mycoplasma")!!
        val deworm = SwineVaccinationProtocols.findById("deworming")!!

        val unrelatedAntibiotic = event(
            id = 1L,
            pigId = 1L,
            daysAgo = 5,
            type = "Treatment",
            product = "Oxytetracycline 20%",
            diseaseName = "Pneumonia / Respiratory",
            notes = "Good recovery after surgery, no diarrhea or mange"
        )

        assertFalse("Word 'recovery' must not match Erysipelas", VaccinationEngine.matchesProtocol(unrelatedAntibiotic, ery))
        assertFalse("Antibiotic for pneumonia must not match Mycoplasma vaccine", VaccinationEngine.matchesProtocol(unrelatedAntibiotic, myco))
        assertFalse("General scours text must not match E. coli vaccine", VaccinationEngine.matchesProtocol(unrelatedAntibiotic, ecoli))
        assertFalse("Word 'mange' in notes must not falsely mark deworming done", VaccinationEngine.matchesProtocol(unrelatedAntibiotic, deworm))
    }

    @Test
    fun buildDeduplicatedSchedule_groupsHerdEventsMatchesUppercaseAlertsAndClearsSuperseded() {
        val p1 = pig(1L, "GR-1", ageDays = 100, stageId = 3L)
        val p2 = pig(2L, "GR-2", ageDays = 100, stageId = 3L)
        val p3 = pig(3L, "SOLD-1", ageDays = 120, stageId = 5L, status = "Sold")

        val oldP1 = event(1L, p1.id, daysAgo = 100, type = "Deworming", product = "Ivermectin 1%", repeatDays = 90, targetScope = "Herd")
        val oldP2 = event(2L, p2.id, daysAgo = 100, type = "Deworming", product = "Ivermectin 1%", repeatDays = 90, targetScope = "Herd")
        val oldSold = event(3L, p3.id, daysAgo = 100, type = "Deworming", product = "Ivermectin 1%", repeatDays = 90, targetScope = "Herd")
        val legacyUpperAlert = AlertEntity(
            id = 99L,
            type = "VACCINATION",
            priority = "High",
            related_pig_id = p1.id,
            message = "Repeat Vaccination due next week: FMD",
            created_date = now + 2 * dayMs,
            status = "Active"
        )

        val schedule = VaccinationEngine.buildDeduplicatedSchedule(
            healthEvents = listOf(oldP1, oldP2, oldSold),
            allAlerts = listOf(legacyUpperAlert),
            allPigs = listOf(p1, p2, p3),
            nowMs = now
        )

        val dewormItems = schedule.filter { it.source == "recurring" }
        assertEquals("Same-day herd recurring events should collapse into 1 card (excluding sold pig)", 1, dewormItems.size)
        assertEquals(2, dewormItems.first().affectedCount)

        val alertItems = schedule.filter { it.source == "alert" }
        assertEquals("Uppercase VACCINATION alert must appear in schedule", 1, alertItems.size)
        assertEquals("Vaccination", alertItems.first().type)

        // Newer dose logged for p1 removes p1 from the overdue recurring card
        val newP1 = event(4L, p1.id, daysAgo = 1, type = "Deworming", product = "Ivermectin 1%", repeatDays = 90)
        val afterP1 = VaccinationEngine.buildDeduplicatedSchedule(
            healthEvents = listOf(oldP1, oldP2, newP1),
            allAlerts = emptyList(),
            allPigs = listOf(p1, p2),
            nowMs = now
        )
        assertEquals(2, afterP1.size) // oldP2 overdue + newP1 due in 89d
        assertTrue(afterP1.any { it.targetPigIds == listOf(p2.id) && it.dueDateMs < now })
        assertTrue(afterP1.any { it.targetPigIds == listOf(p1.id) && it.dueDateMs > now })
    }

    @Test
    fun evaluateHerd_calculatesCoverageAndSortsOverdueFirst() {
        val sow1 = pig(1L, "SOW-1", ageDays = 400, stageId = 6L)
        val sow2 = pig(2L, "SOW-2", ageDays = 360, stageId = 6L)
        val parvo = event(1L, sow1.id, daysAgo = 20, type = "Vaccination", product = "Parvovirus Vaccine")

        val report = VaccinationEngine.evaluateHerd(listOf(sow1, sow2), emptyList(), listOf(parvo), now)
        val parvoSummary = report.protocols.find { it.protocol.id == "parvovirus" }

        assertNotNull(parvoSummary)
        assertEquals(2, parvoSummary!!.eligibleCount)
        assertEquals(1, parvoSummary.upToDateCount)
        assertEquals(50, parvoSummary.coveragePct)
        assertEquals(listOf(sow2.id), parvoSummary.suggestedPigIds)
        assertEquals("Single Pig", parvoSummary.suggestedScope)
    }
}
