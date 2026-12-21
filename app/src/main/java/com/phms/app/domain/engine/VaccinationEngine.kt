package com.phms.app.domain.engine

import com.phms.app.data.local.entity.AlertEntity
import com.phms.app.data.local.entity.HealthEventEntity
import com.phms.app.data.local.entity.PigEntity
import com.phms.app.data.local.entity.PregnancyEntity
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val DAY_MS = 86_400_000L

enum class VaccineStatus(val label: String) {
    OVERDUE("Overdue"),
    DUE_NOW("Due Now"),
    UPCOMING("Upcoming"),
    COMPLETED("Up to Date")
}

enum class VaccinePriority(val label: String) {
    CORE("Core"),
    BREEDING("Breeding"),
    PREVENTIVE("Preventive"),
    REGIONAL("Regional")
}

enum class VaccineTriggerType {
    AGE_DAYS,
    PRE_FARROWING,
    BREEDING_HERD,
    ALL_ACTIVE
}

data class VaccinationProtocol(
    val id: String,
    val name: String,
    val shortName: String,
    val eventType: String,              // "Vaccination", "Deworming", "Vitamin", "Treatment"
    val diseaseName: String,
    val priority: VaccinePriority,
    val triggerType: VaccineTriggerType,
    val minAgeDays: Int = 0,
    val targetAgeDays: Int = 0,
    val overdueAfterDays: Int = 0,
    val maxAgeDays: Int? = null,
    val femaleOnly: Boolean = false,
    val standardDosage: String,
    val route: String,                  // "IM", "SC", "Oral", "Topical", "Intranasal"
    val defaultWithdrawalDays: Int,
    val repeatIntervalDays: Int,        // 0 = single primary dose
    val recurForBreedingOnly: Boolean = false,
    val preFarrowLeadDays: Int = 21,    // Recommended days before expected farrowing
    val preFarrowWindowStartDays: Int = 35, // Show as upcoming starting 35 days pre-farrowing
    val timingDescription: String,
    val whyItMatters: String,
    val matchKeywords: List<String>,
    val defaultCategory: String? = null
)

data class HealthProductPreset(
    val label: String,
    val eventType: String,
    val productName: String,
    val diseaseName: String,
    val dosage: String,
    val route: String,
    val withdrawalDays: Int,
    val repeatIntervalDays: Int,
    val noteHint: String = ""
)

data class PigVaccineEvaluation(
    val protocol: VaccinationProtocol,
    val pig: PigEntity,
    val status: VaccineStatus,
    val dueDateMs: Long,
    val daysUntilDue: Int,
    val lastEvent: HealthEventEntity? = null,
    val nextBoosterDateMs: Long? = null,
    val statusDetail: String
)

data class ProtocolSummary(
    val protocol: VaccinationProtocol,
    val overallStatus: VaccineStatus,
    val eligibleCount: Int,
    val overdueItems: List<PigVaccineEvaluation>,
    val dueNowItems: List<PigVaccineEvaluation>,
    val upcomingItems: List<PigVaccineEvaluation>,
    val completedItems: List<PigVaccineEvaluation>,
    val earliestDueDateMs: Long?,
    val suggestedScope: String,
    val suggestedCategory: String?,
    val suggestedPigIds: List<Long>
) {
    val actionNeededItems: List<PigVaccineEvaluation>
        get() = overdueItems + dueNowItems

    val actionNeededCount: Int
        get() = overdueItems.size + dueNowItems.size

    val upToDateCount: Int
        get() = completedItems.size

    val coveragePct: Int
        get() = if (eligibleCount == 0) 0 else ((completedItems.size * 100.0) / eligibleCount).toInt().coerceIn(0, 100)
}

data class HerdVaccinationReport(
    val protocols: List<ProtocolSummary>,
    val overdueProtocolCount: Int,
    val dueNowProtocolCount: Int,
    val upcomingProtocolCount: Int,
    val completedProtocolCount: Int,
    val overdueDoseCount: Int,
    val dueNowDoseCount: Int,
    val totalEligibleDoses: Int,
    val totalCompletedDoses: Int
) {
    val overallCoveragePct: Int
        get() = if (totalEligibleDoses == 0) 0 else ((totalCompletedDoses * 100.0) / totalEligibleDoses).toInt().coerceIn(0, 100)
}

data class SmartScheduleItem(
    val type: String,
    val label: String,
    val pigTag: String,
    val dueDateMs: Long,
    val intervalDays: Int,
    val source: String, // "recurring" or "alert"
    val productName: String = "",
    val dosage: String = "",
    val route: String = "",
    val withdrawalDays: Int = 0,
    val diseaseName: String = "",
    val targetPigIds: List<Long> = emptyList(),
    val affectedCount: Int = 1,
    val protocolId: String? = null
)

object SwineVaccinationProtocols {

    const val VET_DISCLAIMER =
        "Standard guideline schedule — confirm local disease risks, vaccine brands, dosages, and withdrawal periods with a licensed veterinarian."

    const val ASF_BIOSECURITY_NOTE =
        "Note on African Swine Fever (ASF): No widely approved commercial vaccine is recommended for routine farm use. Prevent ASF strictly through biosecurity — footbaths, quarantine of new pigs, restricting visitors, and cooking or avoiding swill feed."

    val protocols: List<VaccinationProtocol> = listOf(
        VaccinationProtocol(
            id = "iron_dextran",
            name = "Iron Dextran 20%",
            shortName = "Iron Dextran",
            eventType = "Vitamin",
            diseaseName = "Iron Deficiency / Anemia",
            priority = VaccinePriority.CORE,
            triggerType = VaccineTriggerType.AGE_DAYS,
            minAgeDays = 2,
            targetAgeDays = 3,
            overdueAfterDays = 7,
            maxAgeDays = 35,
            standardDosage = "1–2 ml (200 mg Fe)",
            route = "IM",
            defaultWithdrawalDays = 0,
            repeatIntervalDays = 0,
            timingDescription = "Day 2–3 after birth (neck muscle)",
            whyItMatters = "Sow milk is very low in iron; early supplementation prevents piglet anemia, weakness, and poor growth before creep feeding.",
            matchKeywords = listOf("iron", "dextran", "gleptoferril", "ferros", "ferro"),
            defaultCategory = "Piglets"
        ),
        VaccinationProtocol(
            id = "coccidiosis_prev",
            name = "Toltrazuril 5% (Coccidiosis)",
            shortName = "Coccidiosis (Toltrazuril)",
            eventType = "Treatment",
            diseaseName = "Diarrhea / Scours",
            priority = VaccinePriority.PREVENTIVE,
            triggerType = VaccineTriggerType.AGE_DAYS,
            minAgeDays = 3,
            targetAgeDays = 4,
            overdueAfterDays = 10,
            maxAgeDays = 28,
            standardDosage = "0.4 ml/kg oral (check label)",
            route = "Oral",
            defaultWithdrawalDays = 70,
            repeatIntervalDays = 0,
            timingDescription = "Day 3–5 after birth (single oral drench)",
            whyItMatters = "Helps prevent neonatal coccidiosis scours that damage piglet gut lining and stunt weaning weights. Verify brand withdrawal label (often 70–77 days).",
            matchKeywords = listOf("toltrazuril", "coccid", "baycox"),
            defaultCategory = "Piglets"
        ),
        VaccinationProtocol(
            id = "mycoplasma",
            name = "Mycoplasma hyopneumoniae",
            shortName = "Mycoplasma (Pneumonia)",
            eventType = "Vaccination",
            diseaseName = "Pneumonia / Respiratory",
            priority = VaccinePriority.CORE,
            triggerType = VaccineTriggerType.AGE_DAYS,
            minAgeDays = 14,
            targetAgeDays = 21,
            overdueAfterDays = 35,
            maxAgeDays = 105,
            standardDosage = "2 ml (check label)",
            route = "IM",
            defaultWithdrawalDays = 0,
            repeatIntervalDays = 0,
            timingDescription = "Week 3 (Day 21); follow label if 2-dose brand",
            whyItMatters = "Protects growers and finishers against Enzootic Pneumonia coughing, depressed growth rate, and poor FCR.",
            matchKeywords = listOf("mycoplasma", "enzootic", "respisure", "m. hyo", "m hyo"),
            defaultCategory = "Piglets"
        ),
        VaccinationProtocol(
            id = "pcv2",
            name = "PCV2 (Circovirus)",
            shortName = "PCV2",
            eventType = "Vaccination",
            diseaseName = "Pneumonia / Respiratory",
            priority = VaccinePriority.CORE,
            triggerType = VaccineTriggerType.AGE_DAYS,
            minAgeDays = 14,
            targetAgeDays = 24,
            overdueAfterDays = 42,
            maxAgeDays = 105,
            standardDosage = "1–2 ml (check label)",
            route = "IM",
            defaultWithdrawalDays = 0,
            repeatIntervalDays = 0,
            timingDescription = "Week 3–4 (around weaning)",
            whyItMatters = "Prevents Post-weaning Multisystemic Wasting Syndrome (PMWS), runting, and respiratory co-infections in nursery/grower pigs.",
            matchKeywords = listOf("pcv2", "circovirus", "circoflex", "ingelvac circo"),
            defaultCategory = "Weaners"
        ),
        VaccinationProtocol(
            id = "deworming",
            name = "Deworming (Ivermectin / Albendazole)",
            shortName = "Deworming",
            eventType = "Deworming",
            diseaseName = "Internal / Skin Parasites",
            priority = VaccinePriority.CORE,
            triggerType = VaccineTriggerType.ALL_ACTIVE,
            minAgeDays = 42,
            targetAgeDays = 56,
            overdueAfterDays = 75,
            standardDosage = "1 ml / 33 kg SC (check label)",
            route = "SC",
            defaultWithdrawalDays = 28,
            repeatIntervalDays = 90,
            timingDescription = "From Week 6–8, then every 90 days",
            whyItMatters = "Controls roundworms, mange mites, and lice that reduce feed efficiency and damage liver/carcass value. Respect drug withdrawal before sale.",
            matchKeywords = listOf("deworm", "ivermectin", "albendazole", "levamisole", "fenbendazole", "piperaz", "mectin"),
            defaultCategory = "Growers"
        ),
        VaccinationProtocol(
            id = "csf",
            name = "Classical Swine Fever (CSF)",
            shortName = "CSF",
            eventType = "Vaccination",
            diseaseName = "Classical Swine Fever",
            priority = VaccinePriority.REGIONAL,
            triggerType = VaccineTriggerType.AGE_DAYS,
            minAgeDays = 42,
            targetAgeDays = 56,
            overdueAfterDays = 84,
            maxAgeDays = 200,
            standardDosage = "1–2 ml (check label)",
            route = "IM",
            defaultWithdrawalDays = 0,
            repeatIntervalDays = 0,
            timingDescription = "Week 6–8 (where endemic / advised by vet)",
            whyItMatters = "Only used where CSF risk is present and authorized by local veterinary authorities. Not effective against African Swine Fever (ASF).",
            matchKeywords = listOf("csf", "classical swine fever", "hog cholera", "swine fever"),
            defaultCategory = "Weaners"
        ),
        VaccinationProtocol(
            id = "erysipelas",
            name = "Swine Erysipelas Vaccine",
            shortName = "Erysipelas",
            eventType = "Vaccination",
            diseaseName = "Erysipelas / Diamond Skin",
            priority = VaccinePriority.CORE,
            triggerType = VaccineTriggerType.ALL_ACTIVE,
            minAgeDays = 56,
            targetAgeDays = 70,
            overdueAfterDays = 98,
            standardDosage = "2 ml (check label)",
            route = "IM",
            defaultWithdrawalDays = 0,
            repeatIntervalDays = 180,
            recurForBreedingOnly = true,
            timingDescription = "Week 8–10; breeding herd booster every 6 months",
            whyItMatters = "Prevents sudden fever, diamond-shaped skin lesions, joint arthritis, and abortions/infertility in breeding stock.",
            matchKeywords = listOf("erysipelas", "erysip", "diamond skin"),
            defaultCategory = "Growers"
        ),
        VaccinationProtocol(
            id = "fmd",
            name = "Foot & Mouth Disease (FMD)",
            shortName = "FMD",
            eventType = "Vaccination",
            diseaseName = "Foot & Mouth Disease",
            priority = VaccinePriority.REGIONAL,
            triggerType = VaccineTriggerType.ALL_ACTIVE,
            minAgeDays = 56,
            targetAgeDays = 84,
            overdueAfterDays = 112,
            standardDosage = "2 ml (check label)",
            route = "IM",
            defaultWithdrawalDays = 0,
            repeatIntervalDays = 180,
            timingDescription = "From Week 8–12, then every 6 months",
            whyItMatters = "Recommended in FMD-endemic regions (including parts of East Africa) to prevent painful blisters, lameness, and trade movement bans.",
            matchKeywords = listOf("fmd", "foot and mouth", "foot & mouth", "aftovax"),
            defaultCategory = "Growers"
        ),
        VaccinationProtocol(
            id = "parvovirus",
            name = "Porcine Parvovirus (PPV)",
            shortName = "Parvovirus (PPV)",
            eventType = "Vaccination",
            diseaseName = "Reproduction / Servicing",
            priority = VaccinePriority.BREEDING,
            triggerType = VaccineTriggerType.BREEDING_HERD,
            standardDosage = "2 ml (check label)",
            route = "IM",
            defaultWithdrawalDays = 0,
            repeatIntervalDays = 180,
            timingDescription = "Pre-mating (gilts) & every 6 months (sows/boars)",
            whyItMatters = "Essential breeding herd vaccine preventing SMEDI (stillbirths, mummified fetuses, embryonic death, and small litters).",
            matchKeywords = listOf("parvo", "ppv", "smedi", "farrowsure", "parvosuin"),
            defaultCategory = "Sows"
        ),
        VaccinationProtocol(
            id = "ecoli_prefarrow",
            name = "E. coli / Clostridial (Pre-Farrowing)",
            shortName = "E. coli Pre-Farrow",
            eventType = "Vaccination",
            diseaseName = "Diarrhea / Scours",
            priority = VaccinePriority.BREEDING,
            triggerType = VaccineTriggerType.PRE_FARROWING,
            femaleOnly = true,
            standardDosage = "2 ml (check label)",
            route = "IM",
            defaultWithdrawalDays = 0,
            repeatIntervalDays = 0,
            preFarrowLeadDays = 21,
            preFarrowWindowStartDays = 35,
            timingDescription = "2–3 weeks before expected farrowing (Day ~93–100)",
            whyItMatters = "Boosts protective antibodies in sow colostrum to guard newborn piglets against lethal E. coli and Clostridial scours.",
            matchKeywords = listOf("e. coli", "ecoli", "e.coli", "colistrid", "clostrid", "scours vac", "litterguard", "suiseng", "porcilis coli"),
            defaultCategory = "Sows"
        )
    )

    val quickLogPresets: List<HealthProductPreset> = protocols.map { p ->
        HealthProductPreset(
            label = "${p.shortName} (${p.eventType})",
            eventType = p.eventType,
            productName = p.name,
            diseaseName = p.diseaseName,
            dosage = p.standardDosage,
            route = p.route,
            withdrawalDays = p.defaultWithdrawalDays,
            repeatIntervalDays = p.repeatIntervalDays,
            noteHint = p.timingDescription
        )
    } + listOf(
        HealthProductPreset(
            label = "Multivitamin ADE (Vitamin)",
            eventType = "Vitamin",
            productName = "Multivitamin AD3E",
            diseaseName = "Routine Check / Treatment",
            dosage = "1–2 ml IM (per weight)",
            route = "IM",
            withdrawalDays = 0,
            repeatIntervalDays = 30,
            noteHint = "Post-weaning, stress, or recovery support"
        ),
        HealthProductPreset(
            label = "Levamisole / Albendazole Oral (Deworming)",
            eventType = "Deworming",
            productName = "Albendazole 10% Oral",
            diseaseName = "Internal / Skin Parasites",
            dosage = "Check label by kg",
            route = "Oral",
            withdrawalDays = 14,
            repeatIntervalDays = 90,
            noteHint = "Broad-spectrum internal worm control"
        )
    )

    fun presetsForEventType(eventType: String): List<HealthProductPreset> {
        val exact = quickLogPresets.filter { it.eventType.equals(eventType, ignoreCase = true) }
        return if (exact.isNotEmpty()) exact else quickLogPresets.filter { it.eventType == "Vaccination" }
    }

    fun findById(id: String): VaccinationProtocol? = protocols.find { it.id == id }
}

object VaccinationEngine {

    private val NON_VACCINE_EVENT_TYPES = setOf("mortality / death", "gilt/sow serviced", "breeding serviced")

    fun isBreedingStock(pig: PigEntity, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (pig.current_stage_id in setOf(6L, 7L, 8L)) return true
        val ageDays = ((nowMs - pig.birth_date) / DAY_MS).toInt()
        return ageDays >= 210 && pig.current_stage_id !in setOf(1L, 2L, 3L, 4L, 5L)
    }

    fun matchesProtocol(event: HealthEventEntity, protocol: VaccinationProtocol): Boolean {
        val typeLower = event.type.lowercase(Locale.ROOT)
        if (typeLower in NON_VACCINE_EVENT_TYPES) return false
        val haystack = "${event.product} ${event.disease_name.orEmpty()} ${event.notes.orEmpty()}".lowercase(Locale.ROOT)
        return protocol.matchKeywords.any { kw -> haystack.contains(kw.lowercase(Locale.ROOT)) }
    }

    fun evaluatePig(
        pig: PigEntity,
        activePregnancy: PregnancyEntity?,
        pigHealthEvents: List<HealthEventEntity>,
        nowMs: Long = System.currentTimeMillis()
    ): List<PigVaccineEvaluation> {
        if (pig.status != "Active") return emptyList()
        val results = mutableListOf<PigVaccineEvaluation>()
        for (protocol in SwineVaccinationProtocols.protocols) {
            val eval = evaluatePigForProtocol(pig, protocol, activePregnancy, pigHealthEvents, nowMs)
            if (eval != null) results.add(eval)
        }
        return sortEvaluations(results)
    }

    fun evaluatePigForProtocol(
        pig: PigEntity,
        protocol: VaccinationProtocol,
        activePregnancy: PregnancyEntity?,
        pigHealthEvents: List<HealthEventEntity>,
        nowMs: Long = System.currentTimeMillis()
    ): PigVaccineEvaluation? {
        if (pig.status != "Active") return null
        if (protocol.femaleOnly && !pig.sex.equals("F", ignoreCase = true)) return null

        val ageDays = ((nowMs - pig.birth_date).coerceAtLeast(0L) / DAY_MS).toInt()
        val todayStart = AutoFeedingEngine.dayStartMs(nowMs)
        val matchingEvents = pigHealthEvents
            .filter { (it.pig_id == pig.id || it.target_scope == "Herd") && matchesProtocol(it, protocol) }
            .sortedByDescending { it.date }
        val latestEvent = matchingEvents.firstOrNull()

        return when (protocol.triggerType) {
            VaccineTriggerType.PRE_FARROWING -> {
                if (activePregnancy == null || activePregnancy.status != "Active") return null
                val farrowStart = AutoFeedingEngine.dayStartMs(activePregnancy.expected_farrowing_date)
                val daysToFarrow = ((farrowStart - todayStart) / DAY_MS).toInt()
                if (daysToFarrow > protocol.preFarrowWindowStartDays && latestEvent?.let { it.date >= activePregnancy.insemination_date } != true) {
                    return null
                }
                val doneThisPregnancy = matchingEvents.firstOrNull { it.date >= activePregnancy.insemination_date }
                val dueDateMs = activePregnancy.expected_farrowing_date - protocol.preFarrowLeadDays * DAY_MS
                val daysUntilDue = ((AutoFeedingEngine.dayStartMs(dueDateMs) - todayStart) / DAY_MS).toInt()
                if (doneThisPregnancy != null) {
                    PigVaccineEvaluation(
                        protocol = protocol,
                        pig = pig,
                        status = VaccineStatus.COMPLETED,
                        dueDateMs = dueDateMs,
                        daysUntilDue = daysUntilDue,
                        lastEvent = doneThisPregnancy,
                        statusDetail = "Done for current pregnancy"
                    )
                } else {
                    val status = when {
                        daysToFarrow <= 10 || daysUntilDue < -3 -> VaccineStatus.OVERDUE
                        daysUntilDue <= 7 -> VaccineStatus.DUE_NOW
                        else -> VaccineStatus.UPCOMING
                    }
                    val detail = when {
                        daysToFarrow <= 0 -> "Farrowing due now — booster missed"
                        daysUntilDue < 0 -> "Overdue by ${-daysUntilDue}d (farrows in ${daysToFarrow}d)"
                        daysUntilDue == 0 -> "Due today (farrows in ${daysToFarrow}d)"
                        else -> "Due in ${daysUntilDue}d (farrows in ${daysToFarrow}d)"
                    }
                    PigVaccineEvaluation(protocol, pig, status, dueDateMs, daysUntilDue, latestEvent, null, detail)
                }
            }

            VaccineTriggerType.BREEDING_HERD -> {
                if (!isBreedingStock(pig, nowMs)) return null
                val interval = protocol.repeatIntervalDays.takeIf { it > 0 } ?: 180
                if (latestEvent != null) {
                    val nextDueMs = latestEvent.date + interval * DAY_MS
                    val daysUntil = ((AutoFeedingEngine.dayStartMs(nextDueMs) - todayStart) / DAY_MS).toInt()
                    val status = when {
                        daysUntil < 0 -> VaccineStatus.OVERDUE
                        daysUntil <= 7 -> VaccineStatus.DUE_NOW
                        else -> VaccineStatus.COMPLETED
                    }
                    val detail = when {
                        daysUntil < 0 -> "Booster overdue by ${-daysUntil}d"
                        daysUntil == 0 -> "Booster due today"
                        daysUntil <= 7 -> "Booster due in ${daysUntil}d"
                        else -> "Next booster in ${daysUntil}d"
                    }
                    PigVaccineEvaluation(protocol, pig, status, nextDueMs, daysUntil, latestEvent, nextDueMs, detail)
                } else {
                    PigVaccineEvaluation(
                        protocol = protocol,
                        pig = pig,
                        status = VaccineStatus.DUE_NOW,
                        dueDateMs = nowMs,
                        daysUntilDue = 0,
                        lastEvent = null,
                        statusDetail = "No dose recorded yet"
                    )
                }
            }

            VaccineTriggerType.AGE_DAYS, VaccineTriggerType.ALL_ACTIVE -> {
                val isBreeding = isBreedingStock(pig, nowMs)
                val shouldRecur = protocol.repeatIntervalDays > 0 && (!protocol.recurForBreedingOnly || isBreeding)

                // If primary-only window has passed and it was never logged, don't nag older pigs
                if (latestEvent == null && protocol.maxAgeDays != null && ageDays > protocol.maxAgeDays) {
                    return null
                }

                if (latestEvent != null) {
                    if (shouldRecur) {
                        val nextDueMs = latestEvent.date + protocol.repeatIntervalDays * DAY_MS
                        val daysUntil = ((AutoFeedingEngine.dayStartMs(nextDueMs) - todayStart) / DAY_MS).toInt()
                        val status = when {
                            daysUntil < 0 -> VaccineStatus.OVERDUE
                            daysUntil <= 7 -> VaccineStatus.DUE_NOW
                            else -> VaccineStatus.COMPLETED
                        }
                        val detail = when {
                            daysUntil < 0 -> "Repeat overdue by ${-daysUntil}d"
                            daysUntil == 0 -> "Repeat due today"
                            daysUntil <= 7 -> "Repeat due in ${daysUntil}d"
                            else -> "Next due in ${daysUntil}d"
                        }
                        PigVaccineEvaluation(protocol, pig, status, nextDueMs, daysUntil, latestEvent, nextDueMs, detail)
                    } else {
                        PigVaccineEvaluation(
                            protocol = protocol,
                            pig = pig,
                            status = VaccineStatus.COMPLETED,
                            dueDateMs = latestEvent.date,
                            daysUntilDue = 0,
                            lastEvent = latestEvent,
                            statusDetail = "Completed"
                        )
                    }
                } else {
                    // Never logged yet: compute target due date from birth date
                    val dueDateMs = pig.birth_date + protocol.targetAgeDays * DAY_MS
                    val daysUntil = ((AutoFeedingEngine.dayStartMs(dueDateMs) - todayStart) / DAY_MS).toInt()
                    val status = when {
                        ageDays > protocol.overdueAfterDays -> VaccineStatus.OVERDUE
                        ageDays >= protocol.minAgeDays || daysUntil <= 7 -> VaccineStatus.DUE_NOW
                        else -> VaccineStatus.UPCOMING
                    }
                    // Keep upcoming noise reasonable: only show if within 45 days of due date (or breeding/core)
                    if (status == VaccineStatus.UPCOMING && daysUntil > 60) {
                        return null
                    }
                    val detail = when {
                        status == VaccineStatus.OVERDUE -> "Overdue by ${ageDays - protocol.targetAgeDays}d (age ${formatAgeCompact(ageDays)})"
                        daysUntil <= 0 -> "Due now (age ${formatAgeCompact(ageDays)})"
                        else -> "Due in ${daysUntil}d (age ${formatAgeCompact(ageDays)})"
                    }
                    PigVaccineEvaluation(protocol, pig, status, dueDateMs, daysUntil, null, null, detail)
                }
            }
        }
    }

    fun evaluateHerd(
        activePigs: List<PigEntity>,
        activePregnancies: List<PregnancyEntity>,
        allHealthEvents: List<HealthEventEntity>,
        nowMs: Long = System.currentTimeMillis()
    ): HerdVaccinationReport {
        val pregBySow = activePregnancies
            .filter { it.status == "Active" }
            .groupBy { it.sow_id }
            .mapValues { (_, list) -> list.minByOrNull { it.expected_farrowing_date } }
        val eventsByPig = allHealthEvents.filter { it.pig_id != null }.groupBy { it.pig_id!! }
        val herdWideEvents = allHealthEvents.filter { it.pig_id == null && it.target_scope == "Herd" }

        val summaries = mutableListOf<ProtocolSummary>()

        for (protocol in SwineVaccinationProtocols.protocols) {
            val evals = activePigs.mapNotNull { pig ->
                val pigEvents = eventsByPig[pig.id].orEmpty() + herdWideEvents
                evaluatePigForProtocol(
                    pig = pig,
                    protocol = protocol,
                    activePregnancy = pregBySow[pig.id],
                    pigHealthEvents = pigEvents,
                    nowMs = nowMs
                )
            }
            if (evals.isEmpty()) continue

            val overdue = evals.filter { it.status == VaccineStatus.OVERDUE }.sortedBy { it.daysUntilDue }
            val dueNow = evals.filter { it.status == VaccineStatus.DUE_NOW }.sortedBy { it.daysUntilDue }
            val upcoming = evals.filter { it.status == VaccineStatus.UPCOMING }.sortedBy { it.daysUntilDue }
            val completed = evals.filter { it.status == VaccineStatus.COMPLETED }.sortedByDescending { it.lastEvent?.date ?: 0L }

            val overallStatus = when {
                overdue.isNotEmpty() -> VaccineStatus.OVERDUE
                dueNow.isNotEmpty() -> VaccineStatus.DUE_NOW
                upcoming.isNotEmpty() -> VaccineStatus.UPCOMING
                else -> VaccineStatus.COMPLETED
            }

            val actionTargets = overdue + dueNow
            val suggestedTargets = if (actionTargets.isNotEmpty()) actionTargets else upcoming
            val suggestedPigIds = suggestedTargets.map { it.pig.id }
            val suggestedScope = when {
                suggestedPigIds.size == 1 -> "Single Pig"
                suggestedPigIds.size == activePigs.size && activePigs.isNotEmpty() -> "Herd"
                suggestedPigIds.isNotEmpty() -> "Selected Pigs"
                else -> protocol.defaultCategory?.let { "Category" } ?: "Herd"
            }

            val earliestDue = (overdue + dueNow + upcoming).minOfOrNull { it.dueDateMs }

            summaries.add(
                ProtocolSummary(
                    protocol = protocol,
                    overallStatus = overallStatus,
                    eligibleCount = evals.size,
                    overdueItems = overdue,
                    dueNowItems = dueNow,
                    upcomingItems = upcoming,
                    completedItems = completed,
                    earliestDueDateMs = earliestDue,
                    suggestedScope = suggestedScope,
                    suggestedCategory = protocol.defaultCategory,
                    suggestedPigIds = suggestedPigIds
                )
            )
        }

        val sorted = summaries.sortedWith(
            compareBy<ProtocolSummary>(
                { statusRank(it.overallStatus) },
                { it.protocol.priority.ordinal },
                { it.earliestDueDateMs ?: Long.MAX_VALUE }
            )
        )

        return HerdVaccinationReport(
            protocols = sorted,
            overdueProtocolCount = sorted.count { it.overallStatus == VaccineStatus.OVERDUE },
            dueNowProtocolCount = sorted.count { it.overallStatus == VaccineStatus.DUE_NOW },
            upcomingProtocolCount = sorted.count { it.overallStatus == VaccineStatus.UPCOMING },
            completedProtocolCount = sorted.count { it.overallStatus == VaccineStatus.COMPLETED },
            overdueDoseCount = sorted.sumOf { it.overdueItems.size },
            dueNowDoseCount = sorted.sumOf { it.dueNowItems.size },
            totalEligibleDoses = sorted.sumOf { it.eligibleCount },
            totalCompletedDoses = sorted.sumOf { it.completedItems.size }
        )
    }

    /**
     * Builds a deduplicated, bug-free schedule combining:
     * 1) Latest recurring health event per (pig, type, normalized product), grouped when logged together on the same day.
     * 2) Active alerts matching health/breeding schedule types (case-insensitive to match legacy uppercase rows).
     */
    fun buildDeduplicatedSchedule(
        healthEvents: List<HealthEventEntity>,
        allAlerts: List<AlertEntity>,
        allPigs: List<PigEntity>,
        nowMs: Long = System.currentTimeMillis()
    ): List<SmartScheduleItem> {
        val items = mutableListOf<SmartScheduleItem>()
        val pigById = allPigs.associateBy { it.id }
        val activePigIds = allPigs.filter { it.status == "Active" }.map { it.id }.toSet()

        val scheduleTypes = setOf("vaccination", "deworming", "vitamin")

        // Keep only the LATEST event per (pig_id, type, normalized product) so completed boosters clear old overdue items
        val latestRecurringByKey = healthEvents
            .filter { ev ->
                ev.type.lowercase(Locale.ROOT) in scheduleTypes &&
                    (ev.pig_id == null || ev.pig_id in activePigIds)
            }
            .groupBy { ev ->
                Triple(
                    ev.pig_id ?: -1L,
                    ev.type.lowercase(Locale.ROOT),
                    normalizeProduct(ev.product)
                )
            }
            .mapNotNull { (_, events) ->
                val latest = events.maxByOrNull { it.date } ?: return@mapNotNull null
                if (latest.repeat_interval_days > 0) latest else null
            }

        // Group identical recurring reminders (same day, type, product, interval) into 1 card
        val groupedRecurring = latestRecurringByKey.groupBy { ev ->
            val dayBucket = AutoFeedingEngine.dayStartMs(ev.date)
            listOf(dayBucket.toString(), ev.type.lowercase(Locale.ROOT), normalizeProduct(ev.product), ev.repeat_interval_days.toString())
                .joinToString("|")
        }

        for ((_, group) in groupedRecurring) {
            val sample = group.first()
            val nextDue = sample.date + sample.repeat_interval_days * DAY_MS
            val pigIds = group.mapNotNull { it.pig_id }.distinct()
            val pigTag = when {
                pigIds.isEmpty() -> sample.target_category ?: "Herd"
                pigIds.size == 1 -> pigById[pigIds.first()]?.tag_number?.let { "Tag #$it" } ?: "Pig #${pigIds.first()}"
                pigIds.size <= 3 -> pigIds.mapNotNull { pigById[it]?.tag_number?.let { t -> "#$t" } }.joinToString(", ")
                else -> "${pigIds.size} pigs (${pigIds.take(2).mapNotNull { pigById[it]?.tag_number?.let { t -> "#$t" } }.joinToString(", ")}...)"
            }
            val matchedProtocol = SwineVaccinationProtocols.protocols.firstOrNull { matchesProtocol(sample, it) }
            items.add(
                SmartScheduleItem(
                    type = sample.type.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() },
                    label = sample.product,
                    pigTag = pigTag,
                    dueDateMs = nextDue,
                    intervalDays = sample.repeat_interval_days,
                    source = "recurring",
                    productName = sample.product,
                    dosage = sample.dosage,
                    route = matchedProtocol?.route ?: sample.route,
                    withdrawalDays = sample.withdrawal_days,
                    diseaseName = sample.disease_name ?: matchedProtocol?.diseaseName ?: "Routine Check / Treatment",
                    targetPigIds = pigIds,
                    affectedCount = maxOf(1, pigIds.size),
                    protocolId = matchedProtocol?.id
                )
            )
        }

        // Case-insensitive alert type filter (fixes legacy uppercase "VACCINATION" / "DEWORMING" / "VITAMIN" rows)
        val alertTypes = setOf("vaccination", "deworming", "vitamin", "heat check", "farrowing", "farrowing expected")
        allAlerts
            .filter { alert ->
                alert.status == "Active" &&
                    alert.type.lowercase(Locale.ROOT) in alertTypes
            }
            .forEach { alert ->
                val pigTag = alert.related_pig_id?.let { id ->
                    pigById[id]?.tag_number?.let { "Tag #$it" }
                } ?: "Herd"
                val displayType = alert.type
                    .lowercase(Locale.ROOT)
                    .split(" ")
                    .joinToString(" ") { w -> w.replaceFirstChar { it.titlecase(Locale.getDefault()) } }
                items.add(
                    SmartScheduleItem(
                        type = displayType,
                        label = alert.message,
                        pigTag = pigTag,
                        dueDateMs = alert.created_date,
                        intervalDays = 0,
                        source = "alert",
                        targetPigIds = listOfNotNull(alert.related_pig_id),
                        affectedCount = 1
                    )
                )
            }

        return items.sortedBy { it.dueDateMs }
    }

    private fun sortEvaluations(list: List<PigVaccineEvaluation>): List<PigVaccineEvaluation> {
        return list.sortedWith(
            compareBy<PigVaccineEvaluation>(
                { statusRank(it.status) },
                { it.protocol.priority.ordinal },
                { it.daysUntilDue }
            )
        )
    }

    private fun statusRank(status: VaccineStatus): Int = when (status) {
        VaccineStatus.OVERDUE -> 0
        VaccineStatus.DUE_NOW -> 1
        VaccineStatus.UPCOMING -> 2
        VaccineStatus.COMPLETED -> 3
    }

    private fun normalizeProduct(raw: String): String =
        raw.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")

    fun formatAgeCompact(ageDays: Int): String = when {
        ageDays < 14 -> "${ageDays}d"
        ageDays < 120 -> "${ageDays / 7}w"
        else -> "${ageDays / 30}mo"
    }
}
