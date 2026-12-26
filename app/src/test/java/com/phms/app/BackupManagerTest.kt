package com.phms.app

import com.phms.app.data.backup.BackupManager
import com.phms.app.data.backup.CURRENT_BACKUP_VERSION
import com.phms.app.data.backup.PHMSBackup
import com.phms.app.data.local.entity.*
import com.phms.app.data.repository.FarmSettings
import org.junit.Assert.*
import org.junit.Test

class BackupManagerTest {

    @Test
    fun v2Backup_roundTripsAllEntitiesSettingsAndPhotosLosslessly() {
        val settings = FarmSettings(
            farmName = "Wekesa Real Piggery",
            farmerName = "Harrison Wekesa",
            farmLocation = "Hospital Ward, Kiminini, Trans Nzoia",
            currencySymbol = "KSh",
            alertVaccination = true,
            alertFarrowing = true,
            alertLowFeed = false,
            alertPromotion = true,
            alertWithdrawal = true,
            autoFeedingEnabled = true,
            isOnboarded = true,
            showTourOnFirstOpen = false,
            isDarkTheme = true,
            lastAutoFeedDateMs = 1_797_800_000_000L
        )

        val original = PHMSBackup(
            version = CURRENT_BACKUP_VERSION,
            exportedAt = 1_797_811_200_000L,
            exportedAtReadable = "2026-12-25 12:00",
            pigs = listOf(
                PigEntity(
                    id = 7L,
                    tag_number = "REAL-007",
                    breed = "Large White",
                    sex = "F",
                    birth_date = 1_780_000_000_000L,
                    source = "Purchased",
                    pen_id = 2L,
                    batch_id = 1L,
                    current_stage_id = 4L,
                    status = "Active",
                    photo_path = "file:///data/user/0/com.phms.app/files/pig_photos/pig_photo_1.jpg",
                    origin_farm = "Kitale Breeders",
                    purchase_price = 12000.0,
                    transport_cost = 500.0
                )
            ),
            pens = listOf(PenEntity(id = 2L, name = "Real Finisher Bay", capacity = 12, notes = "Nipple drinkers")),
            batches = listOf(BatchEntity(id = 1L, name = "Oct-Batch", stage_id = 4L, created_date = 1_790_000_000_000L)),
            weightRecords = listOf(WeightRecordEntity(id = 5L, pig_id = 7L, date = 1_797_000_000_000L, weight_kg = 78.5)),
            feedIngredients = listOf(FeedIngredientEntity(id = 3L, name = "Maize Meal", stock_kg = 240.0, cost_per_kg = 42.0, reorder_level = 50.0)),
            feedingLogs = listOf(
                FeedingLogEntity(
                    id = 9L,
                    pen_id = 2L,
                    date = 1_797_800_000_000L,
                    feeding_time = "Daily Ration",
                    feed_type = "Finisher Mix",
                    quantity_kg = 2.5,
                    num_pigs = 1,
                    mixed_batch_id = 11L,
                    cost_per_kg = 46.5,
                    deducted_kg = 2.5
                )
            ),
            feedPurchases = listOf(FeedPurchaseEntity(id = 4L, ingredient_id = 3L, date = 1_796_000_000_000L, quantity_kg = 300.0, total_cost = 12600.0)),
            healthEvents = listOf(
                HealthEventEntity(
                    id = 12L,
                    pig_id = 7L,
                    date = 1_797_700_000_000L,
                    type = "Treatment",
                    product = "Oxytetracycline 20%",
                    dosage = "4ml",
                    route = "IM",
                    withdrawal_days = 14,
                    cost = 350.0,
                    repeat_interval_days = 90
                )
            ),
            breedingEvents = listOf(BreedingEventEntity(id = 1L, sow_id = 7L, boar_id = null, date = 1_795_000_000_000L, type = "AI")),
            pregnancies = listOf(PregnancyEntity(id = 2L, sow_id = 7L, insemination_date = 1_795_000_000_000L, expected_farrowing_date = 1_804_849_600_000L)),
            farrowingRecords = listOf(FarrowingRecordEntity(id = 3L, sow_id = 7L, farrowing_date = 1_785_000_000_000L, total_born = 11, born_alive = 10, stillborn = 1, mummified = 0, avg_birth_weight = 1.45)),
            weaningRecords = listOf(WeaningRecordEntity(id = 4L, sow_id = 7L, weaning_date = 1_788_000_000_000L, piglets_weaned = 10, avg_weaning_weight = 7.2)),
            giltHeatRecords = listOf(GiltHeatRecordEntity(id = 6L, pig_id = 7L, heat_date = 1_794_000_000_000L, standing_heat_observed = true, symptoms = "Standing Reflex", next_heat_alert_date = 1_795_814_400_000L)),
            alerts = listOf(AlertEntity(id = 8L, type = "Withdrawal Active", priority = "Critical", related_pig_id = 7L, message = "Active WD", created_date = 1_797_700_000_000L)),
            buyers = listOf(BuyerEntity(id = 10L, name = "Private Contract Butcher", phone = "+254700111222", type = "Butchery", county = "Trans Nzoia")),
            sales = listOf(SaleEntity(id = 13L, buyer_id = 10L, date = 1_796_500_000_000L, pig_ids_json = "[1,2]", total_weight = 190.0, price_per_kg = 360.0, total_amount = 68400.0, payment_status = "Paid")),
            expenses = listOf(ExpenseEntity(id = 14L, category = "Input Materials", amount = 2800.0, date = 1_797_500_000_000L, target_scope = "Pig House / Pen", target_id = "Real Finisher Bay", payee = "Kitale Hardware", notes = "Nipple Drinkers (8 pcs @ KSh 350)")),
            growthStages = listOf(GrowthStageEntity(id = 4L, name = "Finisher", min_age_weeks = 16, max_age_weeks = 24, min_weight_kg = 60.0, max_weight_kg = 90.0, display_order = 4)),
            pigStageHistory = listOf(PigStageHistoryEntity(id = 15L, pig_id = 7L, old_stage_id = 3L, new_stage_id = 4L, promotion_date = 1_796_000_000_000L, weight_at_promotion = 61.0, age_at_promotion_weeks = 16, new_pen_id = 2L)),
            penOccupancyHistory = listOf(PenOccupancyHistoryEntity(id = 16L, pen_id = 2L, pig_id = 7L, start_date = 1_796_000_000_000L, reason = "promotion")),
            growthTargets = listOf(GrowthTargetEntity(id = 17L, stage_id = 4L, week_number = 20, target_weight_kg = 75.0, target_feed_kg_per_day = 2.4)),
            feedFormulas = listOf(FeedFormulaEntity(id = 18L, name = "Custom Finisher", stage_id = 4L, ingredients_json = "{\"3\":100.0}", cost_per_kg = 46.5)),
            mixedBatches = listOf(MixedBatchEntity(id = 11L, name = "Finisher Mix - 250 kg", formula_name = "Finisher", total_kg = 250.0, remaining_kg = 187.5, cost_per_kg = 46.5, total_cost = 11625.0, ingredients_used_json = "[{\"name\":\"Maize Meal\",\"kg\":180.0,\"cost_per_kg\":42.0}]", created_date = 1_797_400_000_000L, notes = "+1 kg Toxin Binder")),
            symptoms = listOf(SymptomEntity(id = 19L, pig_id = 7L, pen_id = 2L, date = 1_797_600_000_000L, symptom = "Mild Cough", severity = "Mild")),
            quarantines = listOf(QuarantineEntity(id = 20L, pig_id = 7L, start_date = 1_797_600_000_000L, end_date = 1_798_200_000_000L, status = "Active")),
            farmSettings = settings,
            pigPhotosBase64 = mapOf("file:///data/user/0/com.phms.app/files/pig_photos/pig_photo_1.jpg" to "AQIDBA==")
        )

        val json = BackupManager.toJson(original)
        val restored = BackupManager.parseBackupJson(json)

        assertNotNull(restored)
        assertEquals(CURRENT_BACKUP_VERSION, restored!!.version)
        assertEquals(original.pigs, restored.pigs)
        assertEquals(original.mixedBatches, restored.mixedBatches)
        assertEquals(original.pigStageHistory, restored.pigStageHistory)
        assertEquals(original.penOccupancyHistory, restored.penOccupancyHistory)
        assertEquals(original.feedFormulas, restored.feedFormulas)
        assertEquals(original.symptoms, restored.symptoms)
        assertEquals(original.quarantines, restored.quarantines)
        assertEquals(original.growthStages, restored.growthStages)
        assertEquals(original.growthTargets, restored.growthTargets)
        assertEquals(original.expenses, restored.expenses)
        assertEquals(settings, restored.farmSettings)
        assertEquals(original.pigPhotosBase64, restored.pigPhotosBase64)
    }

    @Test
    fun legacyV1Json_deserializesSafelyWithoutNullCollectionNpe() {
        val v1Json = """
            {
              "version": 1,
              "exportedAt": 1790000000000,
              "exportedAtReadable": "2026-10-01 09:00",
              "pigs": [
                {
                  "id": 1,
                  "tag_number": "OLD-01",
                  "breed": "Duroc",
                  "sex": "M",
                  "birth_date": 1780000000000,
                  "source": "Born",
                  "pen_id": null,
                  "batch_id": null,
                  "current_stage_id": 3,
                  "status": "Active"
                }
              ],
              "expenses": [
                {
                  "id": 2,
                  "category": "Building Materials",
                  "amount": 5000.0,
                  "date": 1789000000000,
                  "target_scope": "Herd",
                  "payee": "Hardware"
                }
              ]
            }
        """.trimIndent()

        val parsed = BackupManager.parseBackupJson(v1Json)

        assertNotNull(parsed)
        assertEquals(1, parsed!!.version)
        assertEquals(1, parsed.pigs.size)
        assertEquals("OLD-01", parsed.pigs[0].tag_number)
        assertEquals(1, parsed.expenses.size)
        // Must never be runtime null even though omitted in v1 JSON
        assertTrue(parsed.mixedBatches.isEmpty())
        assertTrue(parsed.pigStageHistory.isEmpty())
        assertTrue(parsed.penOccupancyHistory.isEmpty())
        assertTrue(parsed.feedFormulas.isEmpty())
        assertTrue(parsed.symptoms.isEmpty())
        assertTrue(parsed.quarantines.isEmpty())
        assertTrue(parsed.growthStages.isEmpty())
        assertTrue(parsed.pigPhotosBase64.isEmpty())
        assertNull(parsed.farmSettings)
    }
}
