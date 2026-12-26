package com.phms.app.data.seed

import androidx.room.withTransaction
import com.phms.app.data.local.database.AppDatabase
import com.phms.app.data.local.entity.*
import com.phms.app.domain.calculator.FarmExpenseCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.concurrent.TimeUnit

internal data class DemoSeedDataset(
    val stages: List<GrowthStageEntity>,
    val pens: List<PenEntity>,
    val batches: List<BatchEntity>,
    val pigs: List<PigEntity>,
    val weightRecords: List<WeightRecordEntity>,
    val stageHistories: List<PigStageHistoryEntity>,
    val occupancyHistories: List<PenOccupancyHistoryEntity>,
    val ingredients: List<FeedIngredientEntity>,
    val feedPurchases: List<FeedPurchaseEntity>,
    val mixedBatches: List<MixedBatchEntity>,
    val feedingLogs: List<FeedingLogEntity>,
    val healthEvents: List<HealthEventEntity>,
    val breedingEvents: List<BreedingEventEntity>,
    val pregnancies: List<PregnancyEntity>,
    val farrowingRecords: List<FarrowingRecordEntity>,
    val weaningRecords: List<WeaningRecordEntity>,
    val giltHeatRecords: List<GiltHeatRecordEntity>,
    val alerts: List<AlertEntity>,
    val buyers: List<BuyerEntity>,
    val sales: List<SaleEntity>,
    val expenses: List<ExpenseEntity>
)

object DemoDataSeeder {

    private fun noonDaysAgo(nowMs: Long, daysAgo: Int): Long {
        return Calendar.getInstance().apply {
            timeInMillis = nowMs - TimeUnit.DAYS.toMillis(daysAgo.toLong())
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    internal fun buildDemoDataset(now: Long = System.currentTimeMillis()): DemoSeedDataset {
        val dayMs = TimeUnit.DAYS.toMillis(1)

        // 1. Growth Stages (IDs 1..8)
        val stages = listOf(
            GrowthStageEntity(id = 1, name = "Piglet", min_age_weeks = 0, max_age_weeks = 4, min_weight_kg = 1.5, max_weight_kg = 7.0, display_order = 1),
            GrowthStageEntity(id = 2, name = "Weaner", min_age_weeks = 4, max_age_weeks = 10, min_weight_kg = 7.0, max_weight_kg = 25.0, display_order = 2),
            GrowthStageEntity(id = 3, name = "Grower", min_age_weeks = 10, max_age_weeks = 16, min_weight_kg = 25.0, max_weight_kg = 60.0, display_order = 3),
            GrowthStageEntity(id = 4, name = "Finisher", min_age_weeks = 16, max_age_weeks = 24, min_weight_kg = 60.0, max_weight_kg = 90.0, display_order = 4),
            GrowthStageEntity(id = 5, name = "Market Ready", min_age_weeks = 24, max_age_weeks = 40, min_weight_kg = 90.0, max_weight_kg = 110.0, display_order = 5),
            GrowthStageEntity(id = 6, name = "Sow", min_age_weeks = 32, max_age_weeks = 200, min_weight_kg = 120.0, max_weight_kg = 250.0, display_order = 6),
            GrowthStageEntity(id = 7, name = "Boar", min_age_weeks = 32, max_age_weeks = 200, min_weight_kg = 130.0, max_weight_kg = 300.0, display_order = 7),
            GrowthStageEntity(id = 8, name = "Gilt", min_age_weeks = 24, max_age_weeks = 32, min_weight_kg = 90.0, max_weight_kg = 120.0, display_order = 8)
        )

        // 2. Pens Setup (6 Pens, all balanced under capacity)
        val pens = listOf(
            PenEntity(id = 1, name = "Pen A1 (Farrowing & Creep)", capacity = 8, notes = "Heat lamp, creep box & low nipple drinkers"),
            PenEntity(id = 2, name = "Pen A2 (Nursery / Weaners)", capacity = 14, notes = "Raised slatted plastic floor & 2 troughs"),
            PenEntity(id = 3, name = "Pen B1 (Growers)", capacity = 12, notes = "Automatic brass nipple drinkers & dry zone"),
            PenEntity(id = 4, name = "Pen B2 (Finishers & Market)", capacity = 10, notes = "Sloped concrete floor & scale gate"),
            PenEntity(id = 5, name = "Pen C1 (Breeding Sows & Boar)", capacity = 6, notes = "Stalls for gestating dams & service boar"),
            PenEntity(id = 6, name = "Pen D1 (Quarantine & Gilts)", capacity = 4, notes = "Biosecurity isolation & replacement gilts")
        )

        // 3. Batches
        val batches = listOf(
            BatchEntity(id = 1, name = "Batch 2026-Alpha (Finishers)", stage_id = 4, created_date = now - (110 * dayMs)),
            BatchEntity(id = 2, name = "Batch 2026-Beta (Growers)", stage_id = 3, created_date = now - (55 * dayMs)),
            BatchEntity(id = 3, name = "Batch 2026-Gamma (Weaners)", stage_id = 2, created_date = now - (25 * dayMs))
        )

        // 4. Herd Roster (35 Active Pigs across all 8 stages + 1 Mortality case = 36 total rows)
        // Ordered with breeders/younger tiers first and Finishers/Market Ready last (higher IDs)
        // so DESC lists (Recent Pigs, ADG/FCR Leaderboard) highlight top grower/finisher records.
        val pigs = mutableListOf<PigEntity>()
        val weights = mutableListOf<WeightRecordEntity>()
        val stageHistories = mutableListOf<PigStageHistoryEntity>()
        val occupancyHistories = mutableListOf<PenOccupancyHistoryEntity>()
        val expenses = mutableListOf<ExpenseEntity>()

        var nextPigId = 1L
        var nextWeightId = 1L
        var nextHistId = 1L
        var nextExpenseId = 1L

        fun addWeight(pigId: Long, daysAgo: Int, kg: Double) {
            weights.add(WeightRecordEntity(id = nextWeightId++, pig_id = pigId, date = now - (daysAgo * dayMs), weight_kg = kg))
        }

        // 4A. Foundation Breeding Sows & Boar (IDs 1..3)
        val sow1Id = nextPigId++
        pigs.add(
            PigEntity(
                id = sow1Id, tag_number = "SOW-001", breed = "Landrace", sex = "F",
                birth_date = now - (460 * dayMs), source = "Purchased",
                pen_id = 5, batch_id = null, current_stage_id = 6, status = "Active",
                origin_farm = "Eldoret Pig Breeders Ltd", seller_contact = "+254711223344",
                purchase_price = 28000.0, transport_cost = 1500.0,
                notes = "Pregnant dam — farrowing due in 2 days"
            )
        )
        addWeight(sow1Id, 30, 184.0)
        addWeight(sow1Id, 2, 196.0)

        val sow2Id = nextPigId++
        pigs.add(
            PigEntity(
                id = sow2Id, tag_number = "SOW-002", breed = "Camborough", sex = "F",
                birth_date = now - (410 * dayMs), source = "Purchased",
                pen_id = 1, batch_id = null, current_stage_id = 6, status = "Active",
                origin_farm = "Rift Valley Genetics", seller_contact = "+254720556677",
                purchase_price = 26500.0, transport_cost = 1200.0,
                notes = "Lactating dam in Farrowing Bay (litter PG-401..404, 3d old)"
            )
        )
        addWeight(sow2Id, 30, 188.0)
        addWeight(sow2Id, 4, 174.5)

        val boar1Id = nextPigId++
        pigs.add(
            PigEntity(
                id = boar1Id, tag_number = "BOAR-01", breed = "Duroc", sex = "M",
                birth_date = now - (520 * dayMs), source = "Purchased",
                pen_id = 5, batch_id = null, current_stage_id = 7, status = "Active",
                origin_farm = "Farmers Choice Breeding Unit", seller_contact = "+254733445566",
                purchase_price = 32000.0, transport_cost = 2000.0,
                notes = "Primary Duroc terminal sire"
            )
        )
        addWeight(boar1Id, 30, 204.0)
        addWeight(boar1Id, 0, 210.0)

        // SOW-003 (home-bred daughter of SOW-001 x BOAR-01, recently weaned WN-301..309 and re-mated)
        val sow3Id = nextPigId++
        pigs.add(
            PigEntity(
                id = sow3Id, tag_number = "SOW-003", breed = "Large White × Landrace (F1)", sex = "F",
                birth_date = now - (380 * dayMs), source = "Born",
                pen_id = 5, batch_id = null, current_stage_id = 6, status = "Active",
                dam_id = sow1Id, sire_id = boar1Id,
                notes = "Home-bred F1 dam; weaned 9 weaners 17d ago and re-inseminated"
            )
        )
        addWeight(sow3Id, 30, 166.0)
        addWeight(sow3Id, 0, 172.0)

        // 4B. Replacement Gilts (Stage 8 — IDs 5..6)
        val glt501Id = nextPigId++
        pigs.add(
            PigEntity(
                id = glt501Id, tag_number = "GLT-501", breed = "Large White × Landrace (F1)", sex = "F",
                birth_date = now - (190 * dayMs), source = "Born",
                pen_id = 6, batch_id = null, current_stage_id = 8, status = "Active",
                dam_id = sow1Id, sire_id = boar1Id,
                notes = "Selected replacement gilt; first heat cycle observed 18d ago"
            )
        )
        addWeight(glt501Id, 14, 92.0)
        addWeight(glt501Id, 0, 99.5)
        stageHistories.add(
            PigStageHistoryEntity(
                id = nextHistId++, pig_id = glt501Id, old_stage_id = 3, new_stage_id = 8,
                promotion_date = now - (22 * dayMs), weight_at_promotion = 89.0, age_at_promotion_weeks = 24,
                old_pen_id = 3, new_pen_id = 6, promoted_by = "Manager", notes = "Selected for F1 maternal breeding herd"
            )
        )

        val glt502Id = nextPigId++
        pigs.add(
            PigEntity(
                id = glt502Id, tag_number = "GLT-502", breed = "Camborough", sex = "F",
                birth_date = now - (182 * dayMs), source = "Purchased",
                pen_id = 6, batch_id = null, current_stage_id = 8, status = "Active",
                origin_farm = "Nakuru Pig Hub", seller_contact = "+254724112233",
                purchase_price = 18500.0, transport_cost = 1000.0,
                notes = "Purchased clean maternal-line replacement gilt"
            )
        )
        addWeight(glt502Id, 14, 88.5)
        addWeight(glt502Id, 0, 95.5)

        // 4C. Piglets (Stage 1 — 4 active newborn piglets, 3 days old — eligible for Iron Dextran & Toltrazuril!)
        val pigletIds = mutableListOf<Long>()
        for (i in 1..4) {
            val pid = nextPigId++
            pigletIds.add(pid)
            pigs.add(
                PigEntity(
                    id = pid, tag_number = "PG-40$i", breed = "Duroc Cross",
                    sex = if (i % 2 == 0) "M" else "F",
                    birth_date = now - (3 * dayMs), source = "Born",
                    pen_id = 1, batch_id = null, current_stage_id = 1, status = "Active",
                    dam_id = sow2Id, sire_id = boar1Id,
                    notes = "3-day-old suckling piglet (Litter SOW-002); due Iron Dextran Day 3"
                )
            )
            addWeight(pid, 2, 1.35 + (i * 0.08))
            addWeight(pid, 0, 1.85 + (i * 0.12))
        }

        // 4D. Weaners (Stage 2 — 9 active weaners in Pen A2, offspring of SOW-003 x BOAR-01)
        val weanerIds = mutableListOf<Long>()
        for (i in 1..9) {
            val pid = nextPigId++
            weanerIds.add(pid)
            pigs.add(
                PigEntity(
                    id = pid, tag_number = "WN-30$i", breed = "Landrace",
                    sex = if (i % 2 == 0) "M" else "F",
                    birth_date = now - (45 * dayMs), source = "Born",
                    pen_id = 2, batch_id = 3, current_stage_id = 2, status = "Active",
                    dam_id = sow3Id, sire_id = boar1Id
                )
            )
            addWeight(pid, 7, 13.0 + (i * 0.6))
            addWeight(pid, 0, 15.8 + (i * 0.65))
            stageHistories.add(
                PigStageHistoryEntity(
                    id = nextHistId++, pig_id = pid, batch_id = 3, old_stage_id = 1, new_stage_id = 2,
                    promotion_date = now - (17 * dayMs), weight_at_promotion = 7.4 + (i * 0.1),
                    age_at_promotion_weeks = 4, old_pen_id = 1, new_pen_id = 2,
                    promoted_by = "System (Weight Auto)", notes = "Weaned at 4 weeks into Nursery Pen A2"
                )
            )
        }

        // 4E. Mortality Loss Case (GR-209 — Status Dead, logged 8 days ago)
        val deadGrowerId = nextPigId++
        pigs.add(
            PigEntity(
                id = deadGrowerId, tag_number = "GR-209", breed = "Large White", sex = "M",
                birth_date = now - (98 * dayMs), source = "Born",
                pen_id = 3, batch_id = 2, current_stage_id = 3, status = "Dead",
                dam_id = sow1Id, sire_id = boar1Id,
                notes = "Mortality case recorded 8 days ago (acute pneumonia)"
            )
        )
        addWeight(deadGrowerId, 21, 31.5)
        addWeight(deadGrowerId, 8, 38.0)

        // 4F. Growers (Stage 3 — 8 active growers in Pen B1)
        val growerIds = mutableListOf<Long>()
        for (i in 1..8) {
            val pid = nextPigId++
            growerIds.add(pid)
            pigs.add(
                PigEntity(
                    id = pid, tag_number = "GR-20$i", breed = "Large White",
                    sex = if (i % 2 == 0) "M" else "F",
                    birth_date = now - (90 * dayMs), source = "Born",
                    pen_id = 3, batch_id = 2, current_stage_id = 3, status = "Active",
                    dam_id = sow1Id, sire_id = boar1Id,
                    notes = if (i == 8) "Highest grower weight (56.9kg) — nearly ready for Finisher promotion" else null
                )
            )
            addWeight(pid, 7, 38.0 + (i * 1.8))
            addWeight(pid, 0, 42.6 + (i * 1.8))
            stageHistories.add(
                PigStageHistoryEntity(
                    id = nextHistId++, pig_id = pid, batch_id = 2, old_stage_id = 2, new_stage_id = 3,
                    promotion_date = now - (28 * dayMs), weight_at_promotion = 25.8 + (i * 0.4),
                    age_at_promotion_weeks = 9, old_pen_id = 2, new_pen_id = 3,
                    promoted_by = "System (Weight Auto)", notes = "Promoted Weaner -> Grower"
                )
            )
        }

        // 4G. Finishers (Stage 4 — 4 active finishers in Pen B2, 74–88.5 kg — active 90 kg predictor countdown!)
        val finisherIds = mutableListOf<Long>()
        val finisherStartWeights = listOf(68.0, 71.0, 74.5, 82.5)
        val finisherEndWeights = listOf(73.6, 76.8, 80.2, 88.5)
        for (i in 0 until 4) {
            val pid = nextPigId++
            finisherIds.add(pid)
            val tagNum = 151 + i
            pigs.add(
                PigEntity(
                    id = pid, tag_number = "FN-$tagNum", breed = "Large White",
                    sex = if (i % 2 == 0) "F" else "M",
                    birth_date = now - (140 * dayMs), source = "Born",
                    pen_id = 4, batch_id = 1, current_stage_id = 4, status = "Active",
                    dam_id = sow2Id, sire_id = boar1Id,
                    notes = if (i == 3) "At 88.5 kg — logging >= 90 kg auto-promotes to Market Ready" else null
                )
            )
            addWeight(pid, 7, finisherStartWeights[i])
            addWeight(pid, 0, finisherEndWeights[i])
            stageHistories.add(
                PigStageHistoryEntity(
                    id = nextHistId++, pig_id = pid, batch_id = 1, old_stage_id = 3, new_stage_id = 4,
                    promotion_date = now - (25 * dayMs), weight_at_promotion = 60.5 + (i * 1.1),
                    age_at_promotion_weeks = 16, old_pen_id = 3, new_pen_id = 4,
                    promoted_by = "Manager", notes = "Moved into Pen B2 Finisher phase"
                )
            )
        }

        // 4H. Market Ready (Stage 5 — 4 active pigs in Pen B2; MR-101 under withdrawal, MR-104 Purchased feeder stock)
        val marketIds = mutableListOf<Long>()
        val mrStartWeights = listOf(90.8, 92.2, 93.8, 95.6)
        val mrEndWeights = listOf(96.3, 97.9, 99.4, 101.4)
        for (i in 0 until 4) {
            val pid = nextPigId++
            marketIds.add(pid)
            val isPurchasedFeeder = (i == 3)
            pigs.add(
                PigEntity(
                    id = pid,
                    tag_number = "MR-10${i + 1}",
                    breed = "Duroc Cross",
                    sex = if (i % 2 == 0) "F" else "M",
                    birth_date = now - (178 * dayMs),
                    source = if (isPurchasedFeeder) "Purchased" else "Born",
                    pen_id = 4,
                    batch_id = 1,
                    current_stage_id = 5,
                    status = "Active",
                    origin_farm = if (isPurchasedFeeder) "Eldoret Pig Breeders Ltd" else null,
                    seller_contact = if (isPurchasedFeeder) "+254711223344" else null,
                    purchase_price = if (isPurchasedFeeder) 6500.0 else null,
                    transport_cost = if (isPurchasedFeeder) 500.0 else null,
                    dam_id = if (isPurchasedFeeder) null else sow1Id,
                    sire_id = if (isPurchasedFeeder) null else boar1Id,
                    notes = when (i) {
                        0 -> "Under Oxytetracycline 20% LA withdrawal — hard sales block active"
                        3 -> "Bought as 25kg grower; demonstrates full stock + feed + meds ROI"
                        else -> "Cleared & ready for weigh-in sale"
                    }
                )
            )
            addWeight(pid, 7, mrStartWeights[i])
            addWeight(pid, 0, mrEndWeights[i])
            stageHistories.add(
                PigStageHistoryEntity(
                    id = nextHistId++, pig_id = pid, batch_id = 1, old_stage_id = 3, new_stage_id = 4,
                    promotion_date = now - (45 * dayMs), weight_at_promotion = 61.5 + i,
                    age_at_promotion_weeks = 19, old_pen_id = 3, new_pen_id = 4,
                    promoted_by = "System (Weight Auto)", notes = "Reached 60kg Finisher stage"
                )
            )
            stageHistories.add(
                PigStageHistoryEntity(
                    id = nextHistId++, pig_id = pid, batch_id = 1, old_stage_id = 4, new_stage_id = 5,
                    promotion_date = now - (10 * dayMs), weight_at_promotion = 90.4 + i,
                    age_at_promotion_weeks = 24, old_pen_id = 4, new_pen_id = 4,
                    promoted_by = "System (Weight Auto)", notes = "Crossed 90kg Market Ready threshold"
                )
            )
        }

        val mr101Id = marketIds[0]
        val mr102Id = marketIds[1]
        val fn154Id = finisherIds[3]
        val gr208Id = growerIds[7]
        val wn301Id = weanerIds[0]

        // Sample pen occupancy history entries
        occupancyHistories.add(PenOccupancyHistoryEntity(id = 1L, pen_id = 1, pig_id = sow2Id, start_date = now - (5 * dayMs), reason = "farrowing"))
        occupancyHistories.add(PenOccupancyHistoryEntity(id = 2L, pen_id = 4, pig_id = mr101Id, start_date = now - (45 * dayMs), reason = "promotion"))

        // 5. Feed Ingredients, Commercial Premix Bags & Purchases (IDs 1..10)
        // Formulator compatibility: 8/11 ingredients automatically priced & stocked.
        val ingredients = listOf(
            FeedIngredientEntity(id = 1, name = "Maize Germ / Crushed Maize", stock_kg = 480.0, cost_per_kg = 38.0, reorder_level = 120.0, type = "Raw Ingredient"),
            FeedIngredientEntity(id = 2, name = "Wheat Pollard", stock_kg = 220.0, cost_per_kg = 32.0, reorder_level = 80.0, type = "Raw Ingredient"),
            FeedIngredientEntity(id = 3, name = "Soya Bean Meal", stock_kg = 35.0, cost_per_kg = 88.0, reorder_level = 50.0, type = "Raw Ingredient"), // Low Stock!
            FeedIngredientEntity(id = 4, name = "Sunflower Cake", stock_kg = 95.0, cost_per_kg = 48.0, reorder_level = 30.0, type = "Raw Ingredient"),
            FeedIngredientEntity(id = 5, name = "Omena / Fishmeal", stock_kg = 40.0, cost_per_kg = 145.0, reorder_level = 15.0, type = "Raw Ingredient"),
            FeedIngredientEntity(id = 6, name = "2% Pig Feed Premix", stock_kg = 12.0, cost_per_kg = 280.0, reorder_level = 15.0, type = "Raw Ingredient"), // Low Stock!
            FeedIngredientEntity(id = 7, name = "Feed Lime (Limestone)", stock_kg = 25.0, cost_per_kg = 18.0, reorder_level = 10.0, type = "Raw Ingredient"),
            FeedIngredientEntity(id = 8, name = "Stock / Animal Salt", stock_kg = 15.0, cost_per_kg = 30.0, reorder_level = 5.0, type = "Raw Ingredient"),
            FeedIngredientEntity(
                id = 9, name = "Pembe Pig Finisher 70kg Bag", stock_kg = 210.0, cost_per_kg = 50.0, reorder_level = 70.0,
                type = "Commercial Premix", brand_name = "Pembe Feeds", bag_size_kg = 70.0, price_per_bag = 3500.0, stage_category = "Finisher"
            ),
            FeedIngredientEntity(
                id = 10, name = "Unga Pig Creep Pellets 25kg", stock_kg = 25.0, cost_per_kg = 78.0, reorder_level = 25.0,
                type = "Commercial Premix", brand_name = "Unga Farmcare", bag_size_kg = 25.0, price_per_bag = 1950.0, stage_category = "Creep/Starter"
            ) // At reorder alert level!
        )

        val feedPurchases = listOf(
            FeedPurchaseEntity(id = 1, ingredient_id = 1, date = now - (18 * dayMs), quantity_kg = 700.0, total_cost = 26600.0),
            FeedPurchaseEntity(id = 2, ingredient_id = 2, date = now - (18 * dayMs), quantity_kg = 300.0, total_cost = 9600.0),
            FeedPurchaseEntity(id = 3, ingredient_id = 3, date = now - (18 * dayMs), quantity_kg = 100.0, total_cost = 8800.0),
            FeedPurchaseEntity(id = 4, ingredient_id = 4, date = now - (18 * dayMs), quantity_kg = 120.0, total_cost = 5760.0),
            FeedPurchaseEntity(id = 5, ingredient_id = 5, date = now - (12 * dayMs), quantity_kg = 50.0, total_cost = 7250.0),
            FeedPurchaseEntity(id = 6, ingredient_id = 6, date = now - (12 * dayMs), quantity_kg = 20.0, total_cost = 5600.0),
            FeedPurchaseEntity(id = 7, ingredient_id = 7, date = now - (12 * dayMs), quantity_kg = 30.0, total_cost = 540.0),
            FeedPurchaseEntity(id = 8, ingredient_id = 8, date = now - (12 * dayMs), quantity_kg = 20.0, total_cost = 600.0),
            FeedPurchaseEntity(id = 9, ingredient_id = 9, date = now - (9 * dayMs), quantity_kg = 280.0, total_cost = 14000.0),
            FeedPurchaseEntity(id = 10, ingredient_id = 10, date = now - (5 * dayMs), quantity_kg = 25.0, total_cost = 1950.0)
        )

        // 6. Ready Mixed Batches (IDs 1..2 — created 7d ago so -6d..-1d logs produce accurate 7d burn rate & FCR!)
        val batchCreatedMs = now - (7 * dayMs)
        val growerBatchId = 1L
        val weanerBatchId = 2L
        val mixedBatches = listOf(
            MixedBatchEntity(
                id = growerBatchId,
                name = "Grower Complete Mix – 350 kg",
                formula_name = "Grower",
                total_kg = 350.0,
                remaining_kg = 159.2, // 350.0 - (6 days * 31.8 kg/day) = 159.2 kg -> ~5.8d left (Green/Warm)
                cost_per_kg = 46.8,
                total_cost = 16380.0,
                ingredients_used_json = "[{\"name\":\"Maize Germ / Crushed Maize\",\"kg\":230.0,\"cost_per_kg\":38.0},{\"name\":\"Wheat Pollard\",\"kg\":35.0,\"cost_per_kg\":32.0},{\"name\":\"Soya Bean Meal\",\"kg\":40.0,\"cost_per_kg\":88.0},{\"name\":\"Sunflower Cake\",\"kg\":22.0,\"cost_per_kg\":48.0},{\"name\":\"Omena / Fishmeal\",\"kg\":10.0,\"cost_per_kg\":145.0},{\"name\":\"2% Pig Feed Premix\",\"kg\":7.0,\"cost_per_kg\":280.0},{\"name\":\"Feed Lime (Limestone)\",\"kg\":4.0,\"cost_per_kg\":18.0},{\"name\":\"Stock / Animal Salt\",\"kg\":2.0,\"cost_per_kg\":30.0}]",
                skipped_ingredients_json = "[\"Cotton Seedcake\",\"Vegetable Oil\",\"DCP (Bone Meal)\"]",
                is_complete_formula = true,
                created_date = batchCreatedMs,
                notes = "Added 0.5 kg Toxin Binder (+KSh 450)"
            ),
            MixedBatchEntity(
                id = weanerBatchId,
                name = "Weaner Starter Mix – 85 kg",
                formula_name = "Weaner/Starter",
                total_kg = 85.0,
                remaining_kg = 31.0, // 85.0 - (6 days * 9.0 kg/day) = 31.0 kg -> ~4.0d left (Amber <=5d warning!)
                cost_per_kg = 56.5,
                total_cost = 4802.5,
                ingredients_used_json = "[{\"name\":\"Maize Germ / Crushed Maize\",\"kg\":52.0,\"cost_per_kg\":38.0},{\"name\":\"Soya Bean Meal\",\"kg\":16.0,\"cost_per_kg\":88.0},{\"name\":\"Wheat Pollard\",\"kg\":9.0,\"cost_per_kg\":32.0},{\"name\":\"Omena / Fishmeal\",\"kg\":5.0,\"cost_per_kg\":145.0},{\"name\":\"2% Pig Feed Premix\",\"kg\":2.0,\"cost_per_kg\":280.0},{\"name\":\"Feed Lime (Limestone)\",\"kg\":1.0,\"cost_per_kg\":18.0}]",
                skipped_ingredients_json = "[\"Sunflower Cake\",\"Cotton Seedcake\"]",
                is_complete_formula = true,
                created_date = batchCreatedMs,
                notes = "Nursery Pen A2 starter mash"
            )
        )

        // 7. Feeding Logs (-7d Unlinked Backlog Repair demo + 6 Linked Daily Ration Days [-6d..-1d], Today left due!)
        val feedingLogs = mutableListOf<FeedingLogEntity>()
        var nextLogId = 1L

        // -7d: One unlinked legacy auto-log on same day as batch creation -> triggers "Deduct Stock & Fix Costs (1 days)"
        feedingLogs.add(
            FeedingLogEntity(
                id = nextLogId++,
                date = noonDaysAgo(now, 7),
                feeding_time = "Daily Ration",
                feed_type = "Daily Herd Ration",
                quantity_kg = 56.0,
                num_pigs = 31,
                target_scope = "Full Herd",
                category = null,
                mixed_batch_id = null,
                ingredient_id = null,
                cost_per_kg = 0.0,
                deducted_kg = null,
                notes = "Automated daily ration (unlinked legacy backlog)"
            )
        )

        // -6d..-1d: Linked category feeding logs matching active herd rations cleanly
        for (daysAgo in 6 downTo 1) {
            val ts = noonDaysAgo(now, daysAgo)
            // Weaners (9 pigs * 1.0 kg = 9.0 kg/day)
            feedingLogs.add(
                FeedingLogEntity(
                    id = nextLogId++, date = ts, feeding_time = "Daily Ration",
                    feed_type = "Weaner Starter Mix – 85 kg", quantity_kg = 9.0, num_pigs = 9,
                    target_scope = "Category", category = "Weaners",
                    mixed_batch_id = weanerBatchId, cost_per_kg = 56.5, deducted_kg = 9.0,
                    notes = "Automated daily ration: 1.0 kg/pig (18%–20% Crude Protein)"
                )
            )
            // Growers (8 pigs * 1.8 kg = 14.4 kg/day)
            feedingLogs.add(
                FeedingLogEntity(
                    id = nextLogId++, date = ts, feeding_time = "Daily Ration",
                    feed_type = "Grower Complete Mix – 350 kg", quantity_kg = 14.4, num_pigs = 8,
                    target_scope = "Category", category = "Growers",
                    mixed_batch_id = growerBatchId, cost_per_kg = 46.8, deducted_kg = 14.4,
                    notes = "Automated daily ration: 1.8 kg/pig (16%–17% Crude Protein)"
                )
            )
            // Finishers (4 pigs * 2.5 kg = 10.0 kg/day) -> Commercial Finisher bag
            feedingLogs.add(
                FeedingLogEntity(
                    id = nextLogId++, date = ts, feeding_time = "Daily Ration",
                    feed_type = "Pembe Pig Finisher 70kg Bag", quantity_kg = 10.0, num_pigs = 4,
                    target_scope = "Category", category = "Finishers",
                    ingredient_id = 9, cost_per_kg = 50.0, deducted_kg = 10.0,
                    notes = "Automated daily ration: 2.5 kg/pig (14%–15% Crude Protein)"
                )
            )
            // Market Ready (4 pigs * 2.8 kg = 11.2 kg/day) -> Commercial Finisher bag
            feedingLogs.add(
                FeedingLogEntity(
                    id = nextLogId++, date = ts, feeding_time = "Daily Ration",
                    feed_type = "Pembe Pig Finisher 70kg Bag", quantity_kg = 11.2, num_pigs = 4,
                    target_scope = "Category", category = "Market Ready",
                    ingredient_id = 9, cost_per_kg = 50.0, deducted_kg = 11.2,
                    notes = "Automated daily ration: 2.8 kg/pig (14%–15% Crude Protein)"
                )
            )
            // Breeding herd from Grower batch (Pregnant Sows 5.0 + Lactating 5.5 + Gilts 4.4 + Boar 2.5 = 17.4 kg/day)
            feedingLogs.add(
                FeedingLogEntity(
                    id = nextLogId++, date = ts, feeding_time = "Daily Ration",
                    feed_type = "Grower Complete Mix – 350 kg", quantity_kg = 5.0, num_pigs = 2,
                    target_scope = "Category", category = "Pregnant Sows",
                    mixed_batch_id = growerBatchId, cost_per_kg = 46.8, deducted_kg = 5.0,
                    notes = "Automated daily ration: 2.5 kg/pig (Gestation Ration)"
                )
            )
            feedingLogs.add(
                FeedingLogEntity(
                    id = nextLogId++, date = ts, feeding_time = "Daily Ration",
                    feed_type = "Grower Complete Mix – 350 kg", quantity_kg = 5.5, num_pigs = 1,
                    target_scope = "Category", category = "Lactating Sows",
                    mixed_batch_id = growerBatchId, cost_per_kg = 46.8, deducted_kg = 5.5,
                    notes = "Automated daily ration: 5.5 kg/pig (Lactation Boost)"
                )
            )
            feedingLogs.add(
                FeedingLogEntity(
                    id = nextLogId++, date = ts, feeding_time = "Daily Ration",
                    feed_type = "Grower Complete Mix – 350 kg", quantity_kg = 4.4, num_pigs = 2,
                    target_scope = "Category", category = "Gilts",
                    mixed_batch_id = growerBatchId, cost_per_kg = 46.8, deducted_kg = 4.4,
                    notes = "Automated daily ration: 2.2 kg/pig (Developer Ration)"
                )
            )
            feedingLogs.add(
                FeedingLogEntity(
                    id = nextLogId++, date = ts, feeding_time = "Daily Ration",
                    feed_type = "Grower Complete Mix – 350 kg", quantity_kg = 2.5, num_pigs = 1,
                    target_scope = "Category", category = "Boars",
                    mixed_batch_id = growerBatchId, cost_per_kg = 46.8, deducted_kg = 2.5,
                    notes = "Automated daily ration: 2.5 kg/pig (Maintenance Ration)"
                )
            )
            // Newborn Piglets added on Day -2 & -1 only (born Day -3; creep from Day -2)
            if (daysAgo <= 2) {
                feedingLogs.add(
                    FeedingLogEntity(
                        id = nextLogId++, date = ts, feeding_time = "Daily Ration",
                        feed_type = "Unga Pig Creep Pellets 25kg", quantity_kg = 1.2, num_pigs = 4,
                        target_scope = "Category", category = "Piglets",
                        ingredient_id = 10, cost_per_kg = 78.0, deducted_kg = 1.2,
                        notes = "Automated daily ration: 0.3 kg/pig (20%–22% Creep Starter)"
                    )
                )
            }
        }

        // 8. Health Events: Active Withdrawal, Recurring Vaccines/Deworming/Vitamin Schedule, Mortality Loss & Breeding Sync
        val healthEvents = mutableListOf<HealthEventEntity>()
        var nextHealthId = 1L

        fun addPricedHealthEvent(ev: HealthEventEntity, payee: String) {
            healthEvents.add(ev)
            if (ev.cost > 0.0) {
                // Format matches PnLCalculator.isAutoGeneratedHealthExpense so Health Cost is never double-counted
                expenses.add(
                    ExpenseEntity(
                        id = nextExpenseId++,
                        category = "Health & Vet",
                        amount = ev.cost,
                        date = ev.date,
                        target_scope = ev.target_scope,
                        target_id = ev.pig_id?.toString() ?: ev.target_category ?: "Herd",
                        payee = payee,
                        notes = "${ev.type} - ${ev.product} (${ev.dosage})"
                    )
                )
            }
        }

        // Active Withdrawal on MR-101 (logged 2 days ago, 14-day withdrawal -> 12 days remaining)
        addPricedHealthEvent(
            HealthEventEntity(
                id = nextHealthId++, pig_id = mr101Id, date = now - (2 * dayMs),
                type = "Treatment", product = "Oxytetracycline 20% LA", dosage = "6ml", route = "IM",
                withdrawal_days = 14, vet_name = "Dr. Wafula", target_scope = "Single Pig",
                cost = 450.0, disease_name = "Pneumonia / Respiratory", age_weeks = 25, weight_kg = 96.3,
                notes = "Respiratory antibiotic therapy — strict 14-day meat withdrawal active"
            ),
            payee = "Dr. Wafula Vet Clinic"
        )

        // Mortality Loss Event on GR-209 (8 days ago -> shows 1 Loss on Dashboard & Deaths in Reports)
        addPricedHealthEvent(
            HealthEventEntity(
                id = nextHealthId++, pig_id = deadGrowerId, date = now - (8 * dayMs),
                type = "Mortality / Death", product = "Post-Mortem / Mortality Record", dosage = "N/A", route = "N/A",
                withdrawal_days = 0, vet_name = "Dr. Wafula", target_scope = "Single Pig",
                cost = 500.0, disease_name = "Pneumonia / Respiratory", age_weeks = 13, weight_kg = 38.0,
                notes = "Acute respiratory loss in Pen B1; biosecurity disinfection completed"
            ),
            payee = "Dr. Wafula Vet Clinic"
        )

        // Recurring Vitamin on WN-301 (logged 28d ago, 30d repeat -> Booster due in 2 days!)
        addPricedHealthEvent(
            HealthEventEntity(
                id = nextHealthId++, pig_id = wn301Id, date = now - (28 * dayMs),
                type = "Vitamin", product = "Multivitamin AD3E", dosage = "2ml", route = "IM",
                withdrawal_days = 0, vet_name = "Farm Manager", target_scope = "Single Pig",
                cost = 300.0, disease_name = "Iron Deficiency / Anemia", age_weeks = 2, weight_kg = 4.2,
                repeat_interval_days = 30,
                notes = "Post-weaning stress support — 30-day booster cycle"
            ),
            payee = "Trans Nzoia Agrovet"
        )

        // Recurring Parvovirus Vaccine on SOW-002 (logged 175d ago, 180d repeat -> DUE SOON in 5 days!)
        addPricedHealthEvent(
            HealthEventEntity(
                id = nextHealthId++, pig_id = sow2Id, date = now - (175 * dayMs),
                type = "Vaccination", product = "Porcine Parvovirus (PPV)", dosage = "2ml", route = "IM",
                withdrawal_days = 0, vet_name = "Dr. Wafula", target_scope = "Single Pig",
                cost = 450.0, disease_name = "Reproduction / Servicing", age_weeks = 34, weight_kg = 158.0,
                repeat_interval_days = 180,
                notes = "Breeding sow 6-month Parvovirus immunization"
            ),
            payee = "Dr. Wafula Vet Clinic"
        )

        // Up-to-date Parvovirus on SOW-001 & BOAR-01 (logged 40d ago -> COMPLETED state example in Vaccines tab)
        addPricedHealthEvent(
            HealthEventEntity(
                id = nextHealthId++, pig_id = sow1Id, date = now - (40 * dayMs),
                type = "Vaccination", product = "Porcine Parvovirus (PPV)", dosage = "2ml", route = "IM",
                withdrawal_days = 0, vet_name = "Dr. Wafula", target_scope = "Single Pig",
                cost = 0.0, disease_name = "Reproduction / Servicing",
                repeat_interval_days = 180,
                notes = "Pre-service Parvovirus coverage"
            ),
            payee = "Dr. Wafula Vet Clinic"
        )

        // Grouped Recurring Deworming on GR-201..204 (logged 85d ago, 90d repeat -> Grouped 4 pigs booster due in 5 days!)
        val dewormDate = now - (85 * dayMs)
        growerIds.take(4).forEachIndexed { idx, gid ->
            healthEvents.add(
                HealthEventEntity(
                    id = nextHealthId++, pig_id = gid, date = dewormDate,
                    type = "Deworming", product = "Ivermectin 1% SC", dosage = "1ml / 33kg", route = "SC",
                    withdrawal_days = 28, vet_name = "Farm Manager", target_scope = "Selected Pigs",
                    cost = 150.0, disease_name = "Internal / Skin Parasites", age_weeks = 1, weight_kg = 2.0,
                    repeat_interval_days = 90,
                    notes = "Quarterly parasite control (grouped cohort)"
                )
            )
            if (idx == 0) {
                expenses.add(
                    ExpenseEntity(
                        id = nextExpenseId++,
                        category = "Health & Vet",
                        amount = 600.0,
                        date = dewormDate,
                        target_scope = "Selected Pigs",
                        target_id = "4 pigs",
                        payee = "Trans Nzoia Agrovet",
                        notes = "Deworming - Ivermectin 1% SC (1ml / 33kg)"
                    )
                )
            }
        }

        // Erysipelas on MR-102 (logged 45d ago -> contributes to Erysipelas compliance & Break-Even Med cost)
        addPricedHealthEvent(
            HealthEventEntity(
                id = nextHealthId++, pig_id = mr102Id, date = now - (45 * dayMs),
                type = "Vaccination", product = "Swine Erysipelas Vaccine", dosage = "2ml", route = "IM",
                withdrawal_days = 0, vet_name = "Dr. Wafula", target_scope = "Single Pig",
                cost = 250.0, disease_name = "Erysipelas / Diamond Skin", age_weeks = 19, weight_kg = 65.0,
                repeat_interval_days = 0,
                notes = "Grower-finisher Erysipelas protection"
            ),
            payee = "Dr. Wafula Vet Clinic"
        )

        // Breeding service & gilt heat audit events within last 30d (populates Reports -> Breeding summary)
        healthEvents.add(
            HealthEventEntity(
                id = nextHealthId++, pig_id = sow3Id, date = now - (12 * dayMs),
                type = "Breeding Serviced", product = "Natural Service (Boar #BOAR-01)", dosage = "1 Dose", route = "N/A",
                withdrawal_days = 0, vet_name = "Farm Manager", target_scope = "Single Pig",
                cost = 0.0, disease_name = "Reproduction / Servicing",
                notes = "Serviced post-weaning SOW-003 with Duroc BOAR-01"
            )
        )
        healthEvents.add(
            HealthEventEntity(
                id = nextHealthId++, pig_id = glt501Id, date = now - (18 * dayMs),
                type = "Heat Check", product = "Standing Heat Observation", dosage = "Observation", route = "N/A",
                withdrawal_days = 0, vet_name = "Farm Manager", target_scope = "Single Pig",
                cost = 0.0, disease_name = "Reproduction / Servicing",
                notes = "Strong standing reflex & vulva swelling recorded; Day 21 check scheduled"
            )
        )

        // 9. Breeding Events, Active Pregnancies, Farrowing, Weaning & Gilt Heat
        val breedingEvents = listOf(
            BreedingEventEntity(
                id = 1, sow_id = sow1Id, boar_id = boar1Id, date = now - (112 * dayMs),
                type = "AI", notes = "Landrace x Duroc AI service; confirmed pregnant Day 28"
            ),
            BreedingEventEntity(
                id = 2, sow_id = sow3Id, boar_id = boar1Id, date = now - (12 * dayMs),
                type = "Mating", notes = "Post-weaning heat natural service by BOAR-01"
            )
        )

        val pregnancies = listOf(
            // Urgent pregnancy due in +2 days -> triggers Breeding Countdown Banner, Dashboard Chore, and Critical Alert
            PregnancyEntity(
                id = 1, sow_id = sow1Id, insemination_date = now - (112 * dayMs),
                expected_farrowing_date = now + (2 * dayMs), confirmed_date = now - (84 * dayMs), status = "Active"
            ),
            // Early gestation -> gives Active Gestations tab 2 distinct progress bars (112/114 vs 12/114 days)
            PregnancyEntity(
                id = 2, sow_id = sow3Id, insemination_date = now - (12 * dayMs),
                expected_farrowing_date = now + (102 * dayMs), confirmed_date = null, status = "Active"
            )
        )

        // Farrowed 3 days ago (matches 3-day-old piglets PG-401..404 AND populates This Month Reports + Lactating feeding plan)
        val farrowingRecords = listOf(
            FarrowingRecordEntity(
                id = 1, sow_id = sow2Id, farrowing_date = now - (3 * dayMs),
                total_born = 11, born_alive = 10, stillborn = 1, mummified = 0, avg_birth_weight = 1.45
            )
        )

        // Weaned 17 days ago (matches 45d-old weaners WN-301..309 AND populates This Month Reproductive Output)
        val weaningRecords = listOf(
            WeaningRecordEntity(
                id = 1, sow_id = sow3Id, weaning_date = now - (17 * dayMs),
                piglets_weaned = 9, avg_weaning_weight = 7.5
            )
        )

        val giltHeatRecords = listOf(
            GiltHeatRecordEntity(
                id = 1, pig_id = glt501Id, heat_date = now - (18 * dayMs),
                standing_heat_observed = true, symptoms = "Standing Reflex, Vulva Swelling",
                next_heat_alert_date = now + (3 * dayMs), status = "Active",
                notes = "First observed heat; ready for service on Day 21 return (+3 days)"
            )
        )

        // 10. Alerts across ALL 4 priorities (Critical, High, Medium, Low)
        val alerts = listOf(
            AlertEntity(
                id = 1, type = "Withdrawal Active", priority = "Critical", related_pig_id = mr101Id,
                message = "WITHDRAWAL ACTIVE: Pig #MR-101 is under Oxytetracycline 20% LA withdrawal (12 days left). HARD SALES BLOCK ENFORCED.",
                created_date = now - (2 * dayMs)
            ),
            AlertEntity(
                id = 2, type = "Farrowing", priority = "Critical", related_pig_id = sow1Id,
                message = "UPCOMING FARROWING: Sow #SOW-001 is due in 2 days. Prepare farrowing pen, clean straw & heat lamp.",
                created_date = now
            ),
            AlertEntity(
                id = 3, type = "Low Feed", priority = "High", related_batch_id = weanerBatchId,
                message = "Low stock alert: Soya Bean Meal (35kg) & 2% Pig Feed Premix (12kg) are below reorder levels; Weaner Starter Mix has ~4.0d left.",
                created_date = now
            ),
            AlertEntity(
                id = 4, type = "Heat Check", priority = "High", related_pig_id = glt501Id,
                message = "Gilt #GLT-501 approaches her 21-day return heat check in 3 days. Monitor standing reflex for breeding.",
                created_date = now
            ),
            AlertEntity(
                id = 5, type = "Promotion Ready", priority = "Medium", related_pig_id = fn154Id,
                message = "Finisher #FN-154 (88.5kg) & Grower #GR-208 (56.9kg) are nearing next growth-stage weight promotion.",
                created_date = now
            ),
            AlertEntity(
                id = 6, type = "Daily Feeding Logged", priority = "Low", related_pig_id = gr208Id,
                message = "Yesterday's herd ration (64.4 kg) deducted from Grower Complete Mix, Weaner Mix & commercial bags.",
                created_date = now - dayMs
            )
        )

        // 11. Kenya Buyers Directory (all valid Counties, Sub-Counties & Wards from KenyaLocations) & Sales
        val buyers = listOf(
            BuyerEntity(
                id = 1, name = "Kitale Quality Butchery", phone = "+254712345678",
                location = "Waitaluk, Kiminini, Trans Nzoia",
                county = "Trans Nzoia", sub_county = "Kiminini", ward = "Waitaluk",
                type = "Butchery", notes = "Regular buyer of 90kg+ live finishers",
                is_synced = false, is_community = false
            ),
            BuyerEntity(
                id = 2, name = "Western Meat Wholesalers", phone = "+254722987654",
                location = "Kapsoya, Ainabkoi, Uasin Gishu",
                county = "Uasin Gishu", sub_county = "Ainabkoi", ward = "Kapsoya",
                type = "Wholesaler", notes = "Prefers Duroc crossbred baconers; lorry pickup available",
                is_synced = false, is_community = false
            ),
            BuyerEntity(
                id = 3, name = "Farmers Choice Thika Depot", phone = "+254710889900",
                location = "Township, Thika Town, Kiambu",
                county = "Kiambu", sub_county = "Thika Town", ward = "Township",
                type = "Processor", notes = "Contract intake for graded baconers & porkers",
                is_synced = true, is_community = true
            ),
            BuyerEntity(
                id = 4, name = "Rift Valley Pork & Choma Joint", phone = "+254725334455",
                location = "Biashara, Nakuru East, Nakuru",
                county = "Nakuru", sub_county = "Nakuru East", ward = "Biashara",
                type = "Retailer", notes = "Weekly cash purchaser for 85-105kg finishers",
                is_synced = true, is_community = true
            )
        )

        val sales = listOf(
            SaleEntity(
                id = 1, buyer_id = 1, date = now - (15 * dayMs), pig_ids_json = "[991, 992]",
                total_weight = 195.0, price_per_kg = 350.0, total_amount = 68250.0, payment_status = "Paid"
            ),
            SaleEntity(
                id = 2, buyer_id = 2, date = now - (6 * dayMs), pig_ids_json = "[993, 994, 995]",
                total_weight = 288.0, price_per_kg = 360.0, total_amount = 103680.0, payment_status = "Partial"
            )
        )

        // 12. Expenses: Building Materials, Input Materials & Equipment, Repairs, Labor & Foundation Stock Purchases
        expenses.addAll(
            listOf(
                ExpenseEntity(
                    id = nextExpenseId++, category = "Building Materials", amount = 10200.0, date = now - (16 * dayMs),
                    target_scope = "Pig House / Pen", target_id = "Pen B2 (Finishers & Market)", payee = "Kitale Builders Hardware",
                    notes = FarmExpenseCatalog.formatExpenseNotes("Cement (50kg Bag)", 12.0, "bags", 850.0, "Pen B2 concrete floor & drainage", "Building Materials")
                ),
                ExpenseEntity(
                    id = nextExpenseId++, category = "Building Materials", amount = 11500.0, date = now - (14 * dayMs),
                    target_scope = "Pig House / Pen", target_id = "Pen A1 (Farrowing & Creep)", payee = "Eldoret Mabati Yard",
                    notes = FarmExpenseCatalog.formatExpenseNotes("Iron Sheets (Mabati)", 10.0, "sheets", 1150.0, "Farrowing bay roof extension", "Building Materials")
                ),
                ExpenseEntity(
                    id = nextExpenseId++, category = "Input Materials", amount = 3040.0, date = now - (11 * dayMs),
                    target_scope = "Pig House / Pen", target_id = "Pen B1 (Growers)", payee = "Trans Nzoia Agrovet",
                    notes = FarmExpenseCatalog.formatExpenseNotes("Nipple Drinkers", 8.0, "pcs", 380.0, "Automatic brass drinker valves", "Input Materials")
                ),
                ExpenseEntity(
                    id = nextExpenseId++, category = "Input Materials", amount = 2900.0, date = now - (5 * dayMs),
                    target_scope = "Pig House / Pen", target_id = "Pen A1 (Farrowing & Creep)", payee = "Farmers Agrovet Supplies",
                    notes = FarmExpenseCatalog.formatExpenseNotes("Creep Feeders (Piglets)", 2.0, "pcs", 1450.0, "Creep pans for litter PG-401..404", "Input Materials")
                ),
                ExpenseEntity(
                    id = nextExpenseId++, category = "Repairs & Maintenance", amount = 900.0, date = now - (6 * dayMs),
                    target_scope = "Pig House / Pen", target_id = "Pen B1 (Growers)", payee = "Juma Plumber",
                    notes = FarmExpenseCatalog.formatExpenseNotes("Nipple / Pipe Leak Repair", 2.0, "pcs", 450.0, "Replaced PVC elbow & seal", "Repairs & Maintenance")
                ),
                ExpenseEntity(
                    id = nextExpenseId++, category = "Labor", amount = 2000.0, date = now - (4 * dayMs),
                    target_scope = "Full Farm", target_id = "Full Farm", payee = "Peter Wanjala",
                    notes = FarmExpenseCatalog.formatExpenseNotes("Casual Worker / Pen Wash", 4.0, "days", 500.0, "Deep disinfection & fresh bedding", "Labor")
                ),
                // Matching Purchase records for all 5 Purchased pigs (>30d ago so 30D vs All-Time Capex distinction shines)
                ExpenseEntity(
                    id = nextExpenseId++, category = "Purchase", amount = 29500.0, date = now - (240 * dayMs),
                    target_scope = "Single Pig", target_id = "SOW-001", payee = "Eldoret Pig Breeders Ltd",
                    notes = "Purchase of pig #SOW-001 from Eldoret Pig Breeders Ltd"
                ),
                ExpenseEntity(
                    id = nextExpenseId++, category = "Purchase", amount = 27700.0, date = now - (200 * dayMs),
                    target_scope = "Single Pig", target_id = "SOW-002", payee = "Rift Valley Genetics",
                    notes = "Purchase of pig #SOW-002 from Rift Valley Genetics"
                ),
                ExpenseEntity(
                    id = nextExpenseId++, category = "Purchase", amount = 34000.0, date = now - (280 * dayMs),
                    target_scope = "Single Pig", target_id = "BOAR-01", payee = "Farmers Choice Breeding Unit",
                    notes = "Purchase of pig #BOAR-01 from Farmers Choice Breeding Unit"
                ),
                ExpenseEntity(
                    id = nextExpenseId++, category = "Purchase", amount = 19500.0, date = now - (45 * dayMs),
                    target_scope = "Single Pig", target_id = "GLT-502", payee = "Nakuru Pig Hub",
                    notes = "Purchase of pig #GLT-502 from Nakuru Pig Hub"
                ),
                ExpenseEntity(
                    id = nextExpenseId++, category = "Purchase", amount = 7000.0, date = now - (90 * dayMs),
                    target_scope = "Single Pig", target_id = "MR-104", payee = "Eldoret Pig Breeders Ltd",
                    notes = "Purchase of pig #MR-104 from Eldoret Pig Breeders Ltd"
                )
            )
        )

        return DemoSeedDataset(
            stages = stages,
            pens = pens,
            batches = batches,
            pigs = pigs,
            weightRecords = weights,
            stageHistories = stageHistories,
            occupancyHistories = occupancyHistories,
            ingredients = ingredients,
            feedPurchases = feedPurchases,
            mixedBatches = mixedBatches,
            feedingLogs = feedingLogs,
            healthEvents = healthEvents,
            breedingEvents = breedingEvents,
            pregnancies = pregnancies,
            farrowingRecords = farrowingRecords,
            weaningRecords = weaningRecords,
            giltHeatRecords = giltHeatRecords,
            alerts = alerts,
            buyers = buyers,
            sales = sales,
            expenses = expenses
        )
    }

    suspend fun seedDatabase(db: AppDatabase) = withContext(Dispatchers.IO) {
        val data = buildDemoDataset()
        db.withTransaction {
            db.growthStageDao().insertStages(data.stages)
            db.penDao().insertAllPens(data.pens)
            db.batchDao().insertAllBatches(data.batches)
            db.pigDao().insertAllPigs(data.pigs)
            db.pigDao().insertAllWeightRecords(data.weightRecords)
            db.growthStageDao().insertAllStageHistory(data.stageHistories)
            db.growthStageDao().insertAllOccupancyHistory(data.occupancyHistories)
            db.feedDao().insertAllIngredients(data.ingredients)
            db.feedDao().insertAllFeedPurchases(data.feedPurchases)
            db.mixedBatchDao().insertAllMixedBatches(data.mixedBatches)
            db.feedDao().insertAllFeedingLogs(data.feedingLogs)
            db.healthDao().insertAllHealthEvents(data.healthEvents)
            db.breedingDao().insertAllBreedingEvents(data.breedingEvents)
            db.breedingDao().insertAllPregnancies(data.pregnancies)
            db.breedingDao().insertAllFarrowingRecords(data.farrowingRecords)
            db.breedingDao().insertAllWeaningRecords(data.weaningRecords)
            db.breedingDao().insertAllGiltHeatRecords(data.giltHeatRecords)
            db.alertDao().insertAllAlerts(data.alerts)
            db.marketDao().insertAllBuyers(data.buyers)
            db.marketDao().insertAllSales(data.sales)
            db.expenseDao().insertAllExpenses(data.expenses)
        }
    }
}
