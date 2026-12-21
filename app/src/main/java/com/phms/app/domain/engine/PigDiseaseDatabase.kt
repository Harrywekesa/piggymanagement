package com.phms.app.domain.engine

import java.util.Locale

enum class DiseaseCategory(val label: String) {
    ALL("All"),
    VIRAL("Viral"),
    BACTERIAL("Bacterial"),
    PARASITIC("Parasitic"),
    NUTRITIONAL("Nutritional")
}

enum class DiseaseSeverity(val label: String) {
    CRITICAL("Critical"),
    HIGH("High"),
    MODERATE("Moderate")
}

data class PigDiseaseInfo(
    val id: String,
    val name: String,
    val alias: String = "",
    val category: DiseaseCategory,
    val severity: DiseaseSeverity,
    val isNotifiable: Boolean = false,
    val isZoonotic: Boolean = false,
    val affectedStages: String,
    val summary: String,
    val signsAndSymptoms: List<String>,
    val detailedCause: String,
    val transmission: String,
    val prevention: List<String>,
    val medicationAndManagement: List<String>,
    val typicalWithdrawalNote: String,
    val vetActionTrigger: String,
    val linkedProtocolId: String? = null,
    val quickLogEventType: String = "Treatment",
    val quickLogProduct: String = "",
    val quickLogDosage: String = "",
    val quickLogRoute: String = "IM",
    val quickLogWithdrawalDays: Int = 0,
    val quickLogDiseaseName: String = ""
)

object PigDiseaseDatabase {

    const val VET_DISCLAIMER =
        "Educational veterinary reference only — many pig diseases look alike. Confirm diagnosis, drug choice, exact dosage, and meat withdrawal period with a licensed veterinarian before administering medication."

    val diseases: List<PigDiseaseInfo> = listOf(
        // ── 1. VIRAL & HIGH-ALERT ──────────────────────────────────────────────
        PigDiseaseInfo(
            id = "asf",
            name = "African Swine Fever (ASF)",
            alias = "Hemorrhagic Fever of Pigs",
            category = DiseaseCategory.VIRAL,
            severity = DiseaseSeverity.CRITICAL,
            isNotifiable = true,
            affectedStages = "All ages & breeds",
            summary = "Highly contagious, often fatal viral hemorrhagic disease with NO approved routine vaccine or cure. Strictly controlled by biosecurity.",
            signsAndSymptoms = listOf(
                "Sudden high fever (40.5–42 °C) and loss of appetite",
                "Reddish-purple/blue blotches on ears, snout, abdomen, and legs",
                "Severe lethargy, huddling together, and unsteady walking",
                "Bloody diarrhea, vomiting, and frothy/bloody discharge from nose",
                "Abortions in pregnant sows and sudden unexplained deaths (up to 90–100% mortality in acute cases)"
            ),
            detailedCause = "Caused by African Swine Fever Virus (ASFV), a very hardy large DNA virus (Asfarviridae) that survives months in refrigerated/frozen pork, cured meats, dried blood, contaminated pens, boots, and vehicles.",
            transmission = "Direct contact with infected domestic or wild pigs (warthogs/bushpigs), soft ticks (Ornithodoros), feeding uncooked pork/kitchen swill, or contaminated boots, clothes, syringes, and trucks.",
            prevention = listOf(
                "Enforce strict perimeter fencing, locked gates, and disinfectant footbaths (e.g. Virkon, sodium hypochlorite, caustic soda as directed)",
                "NEVER feed uncooked kitchen/hotel swill or pork scraps",
                "Quarantine all newly purchased pigs for at least 21–30 days in a separate pen",
                "Use dedicated farm boots/coveralls and ban unnecessary visitors and livestock trucks",
                "Do not share syringes, castration tools, or boars across farms"
            ),
            medicationAndManagement = listOf(
                "NO cure, NO effective antibiotic, and NO widely approved routine vaccine exists",
                "Do NOT attempt home treatment or sell sick/exposed pigs — movement spreads outbreaks rapidly",
                "Isolate affected pens immediately and stop all pig/pork movement off the farm",
                "Follow veterinary authority directives for testing, humane control, deep burial/incineration, and full disinfection"
            ),
            typicalWithdrawalNote = "Do NOT slaughter or sell suspect/exposed pigs for meat.",
            vetActionTrigger = "Report IMMEDIATELY to your county/sub-county veterinary office on any sudden multiple deaths, high fever with purple skin, or hemorrhagic signs.",
            quickLogEventType = "Checkup",
            quickLogProduct = "Suspected ASF — Vet Isolation",
            quickLogDosage = "N/A",
            quickLogRoute = "Topical",
            quickLogWithdrawalDays = 0,
            quickLogDiseaseName = "African Swine Fever"
        ),
        PigDiseaseInfo(
            id = "csf",
            name = "Classical Swine Fever (CSF)",
            alias = "Hog Cholera",
            category = DiseaseCategory.VIRAL,
            severity = DiseaseSeverity.CRITICAL,
            isNotifiable = true,
            affectedStages = "All ages (most severe in young pigs)",
            summary = "Contagious viral fever causing purple skin, huddling, neurological tremors, and high mortality. Vaccine-preventable where authorized.",
            signsAndSymptoms = listOf(
                "High fever (40–42 °C), shivering, and piling on top of each other",
                "Sticky/crusty discharge gluing the eyelids shut (conjunctivitis)",
                "Purple discoloration on ears, snout, belly, and lower legs",
                "Constipation followed by watery yellowish-grey diarrhea",
                "Staggering gait, weak hindquarters, convulsions, and abortions/stillbirths"
            ),
            detailedCause = "Caused by Classical Swine Fever Virus (Pestivirus, Flaviviridae). Clinically resembles African Swine Fever, so laboratory testing is required to tell them apart.",
            transmission = "Direct nose-to-nose contact with infected pigs, contaminated clothing/equipment, raw swill containing infected pork, or vertical spread from sow to piglets.",
            prevention = listOf(
                "Vaccinate from 6–8 weeks of age ONLY where authorized by local veterinary authorities",
                "Apply the same strict swill-boiling, quarantine (21–30 days), and visitor biosecurity used for ASF",
                "Disinfect pens, boots, and transport vehicles thoroughly between batches"
            ),
            medicationAndManagement = listOf(
                "NO specific antiviral drug or cure exists for infected pigs",
                "Antibiotics do NOT kill the virus and should not mask a notifiable outbreak",
                "Isolate affected pens immediately and stop animal movement until veterinary testing confirms diagnosis"
            ),
            typicalWithdrawalNote = "Do NOT sell or slaughter suspect cases; follow veterinary authority orders.",
            vetActionTrigger = "Report IMMEDIATELY to veterinary authorities — CSF is indistinguishable from ASF without lab testing.",
            linkedProtocolId = "csf",
            quickLogEventType = "Vaccination",
            quickLogProduct = "Classical Swine Fever (CSF)",
            quickLogDosage = "1–2 ml (check label)",
            quickLogRoute = "IM",
            quickLogWithdrawalDays = 0,
            quickLogDiseaseName = "Classical Swine Fever"
        ),
        PigDiseaseInfo(
            id = "fmd",
            name = "Foot & Mouth Disease (FMD)",
            alias = "Hoof & Mouth Disease",
            category = DiseaseCategory.VIRAL,
            severity = DiseaseSeverity.CRITICAL,
            isNotifiable = true,
            affectedStages = "All ages (high death rate in suckling piglets)",
            summary = "Extremely contagious viral disease causing painful blisters on the snout, mouth, and hooves, causing severe lameness and drooling.",
            signsAndSymptoms = listOf(
                "Painful fluid-filled blisters (vesicles) on the snout, lips, tongue, and coronary band of hooves",
                "Sudden severe lameness, reluctant to stand or walk (often kneeling on knees)",
                "Excessive drooling/smacking lips and sudden drop in feed intake",
                "High fever (40–41.5 °C) and blisters on sow teats",
                "Sudden heart-failure deaths in very young piglets ('tiger heart')"
            ),
            detailedCause = "Caused by Foot-and-Mouth Disease Virus (Aphthovirus), with multiple serotypes (e.g., O, A, SAT1, SAT2 in East Africa). Immunity to one serotype does not protect against others.",
            transmission = "Spreads rapidly through aerosols, saliva, blister fluid, milk, contaminated boots/trucks, markets, and contact with cattle, sheep, or goats.",
            prevention = listOf(
                "Vaccinate every 6 months from 8–12 weeks using a serotype-matched vaccine approved locally",
                "Strict farm-gate biosecurity — disinfect wheels, boots, and equipment (citric acid or approved virucidal disinfectants)",
                "Quarantine new stock (including ruminants entering shared farms) for 21–30 days"
            ),
            medicationAndManagement = listOf(
                "NO specific cure for the virus; quarantine immediately to stop spread",
                "Provide soft/mashed wet feed, plenty of clean water, and dry soft bedding to protect sore feet",
                "Vet may prescribe gentle antiseptic foot/mouth washes, NSAID pain relief, and antibiotics ONLY to prevent secondary bacterial foot infections"
            ),
            typicalWithdrawalNote = "Quarantine movement ban applies; follow vet withdrawal period on any painkillers/antibiotics.",
            vetActionTrigger = "Report IMMEDIATELY to veterinary authorities upon seeing blisters on snout/hooves with sudden herd lameness.",
            linkedProtocolId = "fmd",
            quickLogEventType = "Vaccination",
            quickLogProduct = "Foot & Mouth Disease (FMD)",
            quickLogDosage = "2 ml (check label)",
            quickLogRoute = "IM",
            quickLogWithdrawalDays = 0,
            quickLogDiseaseName = "Foot & Mouth Disease"
        ),
        PigDiseaseInfo(
            id = "prrs",
            name = "PRRS (Blue Ear Disease)",
            alias = "Porcine Reproductive & Respiratory Syndrome",
            category = DiseaseCategory.VIRAL,
            severity = DiseaseSeverity.HIGH,
            affectedStages = "Pregnant sows, piglets, and nursery/grower pigs",
            summary = "Viral syndrome causing late-term abortions and weak piglets in sows, plus blue-tinged ears and stubborn pneumonia in young pigs.",
            signsAndSymptoms = listOf(
                "Late-term abortions (days 105–112 of gestation), stillbirths, and mummified fetuses",
                "Temporary blue/purple discoloration of ears, snout, and vulva ('Blue Ear')",
                "Weak newborn piglets with labored breathing ('thumping') and swollen eyelids",
                "Persistent fever, sneezing, coughing, and poor weight gain in weaners/growers",
                "Delayed return to heat and reduced fertility in breeding sows"
            ),
            detailedCause = "Caused by PRRS Virus (Arterivirus), which attacks immune macrophages in the lungs and crosses the placenta, suppressing immunity and opening the door to severe bacterial co-infections.",
            transmission = "Direct contact between pigs, infected semen/AI doses, contaminated needles/boots, airborne drift between nearby barns, and carrier sows.",
            prevention = listOf(
                "Source replacement gilts/boars and AI semen only from PRRS-negative or monitored herds",
                "Quarantine and isolate new animals (30+ days) and practice all-in/all-out pen management",
                "Use a new sterile needle per litter/sow and discuss vaccination options with a swine vet in high-risk regions"
            ),
            medicationAndManagement = listOf(
                "NO direct antiviral treatment exists for PRRS",
                "Vet-guided supportive care: NSAIDs/antipyretics for fever, electrolytes, and targeted antibiotics only for secondary bacterial pneumonia",
                "Keep nursery pens warm, draft-free, and uncrowded; nurse weak piglets with colostrum"
            ),
            typicalWithdrawalNote = "Depends on any secondary antibiotics or anti-inflammatories prescribed (commonly 7–28 days).",
            vetActionTrigger = "Call a vet for clusters of late-term abortions, weak 'thumping' piglets, or unresponsive nursery pneumonia.",
            quickLogEventType = "Treatment",
            quickLogProduct = "PRRS Supportive Care (Vet Directed)",
            quickLogDosage = "Per vet Rx",
            quickLogRoute = "IM",
            quickLogWithdrawalDays = 14,
            quickLogDiseaseName = "Pneumonia / Respiratory"
        ),
        PigDiseaseInfo(
            id = "pcv2",
            name = "PCV2 (Circovirus / PMWS)",
            alias = "Post-Weaning Multisystemic Wasting Syndrome",
            category = DiseaseCategory.VIRAL,
            severity = DiseaseSeverity.HIGH,
            affectedStages = "Weaners & growers (6–16 weeks)",
            summary = "Ubiquitous virus causing severe wasting ('runting'), enlarged lymph nodes, pale/jaundiced skin, and poor growth after weaning.",
            signsAndSymptoms = listOf(
                "Progressive weight loss, gaunt backbone, and rough staring coat",
                "Pale or yellowish (jaundiced) skin and mucous membranes",
                "Rapid labored breathing and chronic unresponsiveness to antibiotics",
                "Enlarged lymph nodes (notably inguinal nodes between hind legs)",
                "Dark purple skin patches on hind legs/belly in PDNS form, plus diarrhea"
            ),
            detailedCause = "Caused by Porcine Circovirus Type 2 (PCV2), a hardy non-enveloped virus. Disease severity escalates dramatically when combined with stress, overcrowding, Mycoplasma, or Parvovirus.",
            transmission = "Direct contact, feces, urine, nasal secretions, contaminated pens/equipment, and sow-to-piglet transmission.",
            prevention = listOf(
                "Vaccinate piglets at 3–4 weeks of age (around weaning) — highly effective",
                "Reduce stress: maintain strict all-in/all-out batching, avoid mixing age groups, keep pens dry and warm",
                "Control co-infections (Mycoplasma, internal worms, and mycotoxins)"
            ),
            medicationAndManagement = listOf(
                "NO cure once severe wasting develops; antibiotics do not eliminate PCV2",
                "Isolate affected runts in a warm hospital pen with soft high-protein creep/starter mash and electrolytes",
                "Vet may treat secondary bacterial pneumonia or consider humane culling for severely wasted pigs"
            ),
            typicalWithdrawalNote = "0 days for PCV2 vaccine; verify withdrawal for any secondary antibiotics given.",
            vetActionTrigger = "Consult a vet if post-weaning mortality spikes or multiple pigs fail to grow despite good feed.",
            linkedProtocolId = "pcv2",
            quickLogEventType = "Vaccination",
            quickLogProduct = "PCV2 (Circovirus)",
            quickLogDosage = "1–2 ml (check label)",
            quickLogRoute = "IM",
            quickLogWithdrawalDays = 0,
            quickLogDiseaseName = "Pneumonia / Respiratory"
        ),
        PigDiseaseInfo(
            id = "parvo",
            name = "Porcine Parvovirus (PPV / SMEDI)",
            alias = "SMEDI Syndrome",
            category = DiseaseCategory.VIRAL,
            severity = DiseaseSeverity.HIGH,
            affectedStages = "Unvaccinated gilts, pregnant sows & boars",
            summary = "Major reproductive virus causing Stillbirths, Mummified fetuses, Embryonic Death, and Infertility (small litters) with otherwise healthy-looking sows.",
            signsAndSymptoms = listOf(
                "Small litter sizes (often 4–6 piglets instead of 10–12)",
                "Mummified (dark, shriveled, dry) fetuses born alongside normal piglets",
                "Increased stillbirths and irregular returns to heat",
                "Sows appear bright and healthy with NO fever or diarrhea (classic clue)",
                "Gilts in first pregnancy are the most severely affected"
            ),
            detailedCause = "Caused by Porcine Parvovirus (PPV), extremely resistant in the environment and able to survive standard disinfectants for months.",
            transmission = "Direct contact with infected pigs, feces, birth fluids/placentas, contaminated pens, and boar semen.",
            prevention = listOf(
                "Vaccinate replacement gilts BEFORE first mating (follow 1- or 2-dose brand schedule)",
                "Booster breeding sows and boars every 6 months (commonly post-farrowing/pre-service)",
                "Maintain clean breeding pens and remove placentas/mummified fetuses immediately"
            ),
            medicationAndManagement = listOf(
                "NO treatment exists once a pregnant sow's fetuses are infected",
                "Isolate affected sows during farrowing to prevent contaminating other gilts",
                "Vaccinate the remaining breeding herd promptly to protect future litters"
            ),
            typicalWithdrawalNote = "0 days for standard inactivated PPV vaccines (confirm label).",
            vetActionTrigger = "Consult a vet whenever mummified fetuses exceed 2% or multiple gilts deliver abnormally small litters.",
            linkedProtocolId = "parvovirus",
            quickLogEventType = "Vaccination",
            quickLogProduct = "Porcine Parvovirus (PPV)",
            quickLogDosage = "2 ml (check label)",
            quickLogRoute = "IM",
            quickLogWithdrawalDays = 0,
            quickLogDiseaseName = "Reproduction / Servicing"
        ),
        PigDiseaseInfo(
            id = "swine_flu",
            name = "Swine Influenza (Swine Flu)",
            alias = "Porcine Influenza Virus",
            category = DiseaseCategory.VIRAL,
            severity = DiseaseSeverity.MODERATE,
            isZoonotic = true,
            affectedStages = "All ages (often sudden herd-wide outbreaks)",
            summary = "Sudden-onset respiratory virus causing loud 'barking' coughs, fever, and watery eyes across a pen almost overnight. Usually low mortality.",
            signsAndSymptoms = listOf(
                "Explosive onset of loud 'barking' cough and sneezing across entire pen",
                "High fever (40.5–42 °C), lethargy, and pigs unwilling to rise",
                "Runny nose, watery red eyes, and rapid drop in feed intake",
                "Occasional abortions in sows from high fever",
                "Rapid recovery in 5–7 days unless complicated by bacterial pneumonia"
            ),
            detailedCause = "Caused by Influenza A viruses (commonly H1N1, H1N2, H3N2). Certain strains can transmit between pigs and humans (and birds).",
            transmission = "Airborne droplets from coughing/sneezing, nose-to-nose contact, contaminated hands/equipment, and sick farm staff with flu symptoms.",
            prevention = listOf(
                "Good barn ventilation without cold drafts, dry bedding, and avoiding overcrowding",
                "Keep staff with human flu symptoms away from pigs (or wear masks/gloves)",
                "Quarantine new pigs and keep wild birds/poultry out of pig houses"
            ),
            medicationAndManagement = listOf(
                "NO antiviral cure; focus on supportive nursing care",
                "Provide warm dry bedding, fresh clean water with electrolytes, and easy-to-eat wet feed",
                "Vet may give NSAIDs (anti-fever/pain relief) and antibiotics only for secondary bacterial lung infections"
            ),
            typicalWithdrawalNote = "Verify withdrawal for any antipyretics or secondary antibiotics (typically 5–21 days).",
            vetActionTrigger = "Call a vet if labored breathing persists past 5 days, deaths occur, or pregnant sows spike high fevers.",
            quickLogEventType = "Treatment",
            quickLogProduct = "Supportive Electrolytes / Vet Rx",
            quickLogDosage = "Per vet Rx",
            quickLogRoute = "Oral",
            quickLogWithdrawalDays = 0,
            quickLogDiseaseName = "Pneumonia / Respiratory"
        ),

        // ── 2. BACTERIAL ───────────────────────────────────────────────────────
        PigDiseaseInfo(
            id = "erysipelas",
            name = "Swine Erysipelas",
            alias = "Diamond Skin Disease",
            category = DiseaseCategory.BACTERIAL,
            severity = DiseaseSeverity.HIGH,
            isZoonotic = true,
            affectedStages = "Growers, finishers, sows & boars (>8 weeks)",
            summary = "Bacterial disease famous for raised red/purple diamond-shaped skin patches, high fever, sudden death, or chronic swollen joints/heart valves.",
            signsAndSymptoms = listOf(
                "Classic raised, rectangular or diamond-shaped red-to-purple patches on back, flanks, and ears",
                "Sudden high fever (41–42 °C), stiff walk, and squealing when forced to move",
                "Sudden unexplained death in fast-growing finishers (acute septicemia)",
                "Chronic swollen painful joints (arthritis) and lameness",
                "Abortions or infertility in pregnant sows"
            ),
            detailedCause = "Caused by Erysipelothrix rhusiopathiae, a hardy bacterium carried silently in the tonsils of healthy pigs and capable of surviving in soil and manure for months.",
            transmission = "Shed in feces, urine, and saliva; enters through skin scratches or ingestion. Humans can contract painful skin infection ('erysipeloid') through cuts.",
            prevention = listOf(
                "Vaccinate growers at 8–10 weeks; booster breeding sows and boars every 6 months",
                "Clean and disinfect concrete floors and keep bedding dry",
                "Wear gloves when handling sick pigs or carcasses"
            ),
            medicationAndManagement = listOf(
                "Responds rapidly to vet-prescribed penicillin (first choice) given early in acute cases",
                "NSAID anti-inflammatory reduces fever and joint pain",
                "Chronic arthritis or heart-valve lesions respond poorly to antibiotics"
            ),
            typicalWithdrawalNote = "Penicillin meat withdrawal varies by formulation (commonly 7–28 days — check exact label!).",
            vetActionTrigger = "Call a vet urgently on raised diamond skin lesions, high fever, or sudden finisher deaths.",
            linkedProtocolId = "erysipelas",
            quickLogEventType = "Vaccination",
            quickLogProduct = "Swine Erysipelas Vaccine",
            quickLogDosage = "2 ml (check label)",
            quickLogRoute = "IM",
            quickLogWithdrawalDays = 0,
            quickLogDiseaseName = "Erysipelas / Diamond Skin"
        ),
        PigDiseaseInfo(
            id = "mycoplasma",
            name = "Enzootic Pneumonia (Mycoplasma)",
            alias = "Chronic Pig Pneumonia",
            category = DiseaseCategory.BACTERIAL,
            severity = DiseaseSeverity.HIGH,
            affectedStages = "Weaners, growers & finishers (3–24 weeks)",
            summary = "Chronic dry, non-productive cough that spreads slowly through grower pens, slashing daily weight gain and feed efficiency.",
            signsAndSymptoms = listOf(
                "Persistent dry, hacking cough — most obvious when pigs are roused in the morning",
                "Slow, uneven growth and poor Feed Conversion Ratio (FCR) despite normal appetite",
                "Mild fever (or normal temperature) in uncomplicated cases",
                "Severe labored breathing and rapid deaths when complicated by secondary bacteria (Pasteurella/APP)"
            ),
            detailedCause = "Caused by Mycoplasma hyopneumoniae, a small bacterium that damages the lung airways' hair-like cilia, crippling the pig's ability to clear dust and secondary germs.",
            transmission = "Nose-to-nose contact, airborne droplets inside poorly ventilated barns, and sow-to-piglet spread before weaning.",
            prevention = listOf(
                "Vaccinate piglets at Week 3 (Day 21); follow label if a 2-dose brand is used",
                "Ensure strong cross-ventilation (low ammonia), reduce dust in feed, and avoid overcrowding",
                "Use all-in/all-out batching and wash/disinfect pens completely between groups"
            ),
            medicationAndManagement = listOf(
                "Vet-prescribed antibiotics effective against Mycoplasma (e.g. tiamulin, tylosin, oxytetracycline, or florfenicol — follow local vet sensitivity guidance)",
                "Note: penicillins/amoxicillin do NOT kill Mycoplasma because it lacks a cell wall",
                "Separate heavily coughing pigs into a clean, well-ventilated recovery pen"
            ),
            typicalWithdrawalNote = "Check drug label carefully (commonly 7–28 days depending on antibiotic).",
            vetActionTrigger = "Consult a vet if morning coughing persists across a batch or pigs stop meeting weight targets.",
            linkedProtocolId = "mycoplasma",
            quickLogEventType = "Vaccination",
            quickLogProduct = "Mycoplasma hyopneumoniae",
            quickLogDosage = "2 ml (check label)",
            quickLogRoute = "IM",
            quickLogWithdrawalDays = 0,
            quickLogDiseaseName = "Pneumonia / Respiratory"
        ),
        PigDiseaseInfo(
            id = "app",
            name = "Actinobacillus Pleuropneumonia (APP)",
            alias = "Acute Hemorrhagic Pneumonia",
            category = DiseaseCategory.BACTERIAL,
            severity = DiseaseSeverity.CRITICAL,
            affectedStages = "Growers & finishers (8–24 weeks)",
            summary = "Sudden, severe killer pneumonia causing extreme breathing distress, open-mouth gasping, and blood-tinged froth at the nose/mouth.",
            signsAndSymptoms = listOf(
                "Sudden death of apparently healthy heavy growers/finishers",
                "Blood-stained frothy foam coming from nostrils and mouth",
                "Extreme breathing difficulty, open-mouth gasping, sitting like a dog",
                "High fever (41–42 °C), bluish ears/snout, and complete refusal to eat"
            ),
            detailedCause = "Caused by Actinobacillus pleuropneumoniae, which releases potent toxins that rapidly destroy lung tissue and cause bleeding into the chest cavity.",
            transmission = "Direct snout contact, short-distance aerosol spread, carrier pigs, and triggered by cold drafts, sudden weather shifts, or overcrowding.",
            prevention = listOf(
                "Maintain steady barn temperature without drafts and avoid overstocking finisher pens",
                "Use strict all-in/all-out management and buy growers from clean, reputable farms",
                "Targeted APP vaccination is available in herds with repeated laboratory-confirmed outbreaks"
            ),
            medicationAndManagement = listOf(
                "Medical emergency — prompt injectable antibiotic chosen by a vet (e.g. florfenicol, ceftiofur, or amoxicillin/oxytetracycline per vet sensitivity test)",
                "Treat clinically sick pigs immediately AND consider vet-advised water/feed medication for in-contact penmates",
                "Keep affected pen quiet to avoid stress-induced collapse"
            ),
            typicalWithdrawalNote = "Strictly observe exact label withdrawal period (often 7–28+ days).",
            vetActionTrigger = "Emergency vet call on ANY sudden grower/finisher death with bloody nose froth or gasping.",
            quickLogEventType = "Treatment",
            quickLogProduct = "Vet-Prescribed Injectable Antibiotic",
            quickLogDosage = "Per vet Rx",
            quickLogRoute = "IM",
            quickLogWithdrawalDays = 14,
            quickLogDiseaseName = "Pneumonia / Respiratory"
        ),
        PigDiseaseInfo(
            id = "ecoli_scours",
            name = "E. coli Scours (Colibacillosis)",
            alias = "White / Yellow Watery Diarrhea",
            category = DiseaseCategory.BACTERIAL,
            severity = DiseaseSeverity.HIGH,
            affectedStages = "Newborn piglets (1–7 days) & post-weaning (4–6 weeks)",
            summary = "Leading cause of watery diarrhea, rapid dehydration, and deaths in newborn and newly weaned piglets.",
            signsAndSymptoms = listOf(
                "Profuse watery yellowish or creamy-white diarrhea soaking the tail and rear",
                "Sunken eyes, wrinkled dehydrated skin, gaunt belly, and cold ears",
                "Shivering, piling under heat lamps, and rapid weakness/death within 24–48 hours",
                "Post-weaning form may include swollen eyelids/face (Edema Disease)"
            ),
            detailedCause = "Caused by enterotoxigenic Escherichia coli (ETEC) bacteria adhering to the piglet gut wall and secreting toxins that flush water and salts out of the body.",
            transmission = "Fecal contamination of farrowing pen floors, sow teats, wet creep mats, unclean feeding troughs, and chilled newborn piglets.",
            prevention = listOf(
                "Vaccinate pregnant sows 2–3 weeks before farrowing to boost protective colostrum antibodies",
                "Ensure EVERY newborn gets warm colostrum within the first 6 hours of life",
                "Wash and disinfect farrowing crates thoroughly; keep creep area warm (~32 °C at birth) and completely dry",
                "Transition feed gradually at weaning with fresh clean drinking water"
            ),
            medicationAndManagement = listOf(
                "PRIORITY #1: Rehydrate immediately with oral piglet electrolytes (small frequent amounts) + extra warmth",
                "Vet-prescribed targeted antibiotic (oral or injectable) guided by farm sensitivity when bacterial scour is severe",
                "Sanitize pens daily with lime/approved disinfectant and isolate scouring litters"
            ),
            typicalWithdrawalNote = "Check antibiotic label withdrawal (typically 7–28 days; electrolytes = 0 days).",
            vetActionTrigger = "Call a vet if >20% of a litter scours, dehydration worsens, or newborn deaths occur in the first 3 days.",
            linkedProtocolId = "ecoli_prefarrow",
            quickLogEventType = "Vaccination",
            quickLogProduct = "E. coli / Clostridial (Pre-Farrowing)",
            quickLogDosage = "2 ml (check label)",
            quickLogRoute = "IM",
            quickLogWithdrawalDays = 0,
            quickLogDiseaseName = "Diarrhea / Scours"
        ),
        PigDiseaseInfo(
            id = "clostridial",
            name = "Clostridial Diarrhea (Necrotic Enteritis)",
            alias = "Red Scours / Bloody Piglet Diarrhea",
            category = DiseaseCategory.BACTERIAL,
            severity = DiseaseSeverity.CRITICAL,
            affectedStages = "Newborn piglets (1–7 days old)",
            summary = "Acute toxin-mediated gut infection in newborn piglets causing dark red/bloody diarrhea and very rapid mortality.",
            signsAndSymptoms = listOf(
                "Dark red, bloody, or chocolate-colored foul-smelling diarrhea in Day 1–5 piglets",
                "Sudden weakness, pale cold skin, and death within 12–36 hours",
                "Sometimes sudden death before diarrhea is even noticed",
                "Slightly older piglets may show chronic grey-yellow watery scour with poor growth"
            ),
            detailedCause = "Caused by Clostridium perfringens type C (severe bloody form) or type A bacteria multiplying in the naive newborn gut and releasing lethal necrotizing toxins.",
            transmission = "Spores persist for months in manure on sow udders, farrowing slats, and damp crates; ingested during the first suckling.",
            prevention = listOf(
                "Vaccinate pregnant sows with combined E. coli / Clostridial vaccine 2–3 weeks before farrowing",
                "Wash and dry the sow's udder and belly before moving into a disinfected farrowing pen",
                "Keep newborn piglets warm and dry immediately after birth"
            ),
            medicationAndManagement = listOf(
                "Once severe gut bleeding starts, prognosis is poor — prevention via sow vaccination is essential",
                "Immediate vet-directed oral/injectable penicillin or antitoxin (if available) for exposed littermates",
                "Strict pen hygiene and warm electrolyte support for survivors"
            ),
            typicalWithdrawalNote = "Verify exact label withdrawal on any antimicrobials administered.",
            vetActionTrigger = "Urgent vet call on ANY bloody diarrhea or sudden deaths in piglets under 7 days old.",
            linkedProtocolId = "ecoli_prefarrow",
            quickLogEventType = "Vaccination",
            quickLogProduct = "E. coli / Clostridial (Pre-Farrowing)",
            quickLogDosage = "2 ml (check label)",
            quickLogRoute = "IM",
            quickLogWithdrawalDays = 0,
            quickLogDiseaseName = "Diarrhea / Scours"
        ),
        PigDiseaseInfo(
            id = "greasy_pig",
            name = "Greasy Pig Disease",
            alias = "Exudative Epidermitis",
            category = DiseaseCategory.BACTERIAL,
            severity = DiseaseSeverity.MODERATE,
            affectedStages = "Suckling & newly weaned piglets (1–8 weeks)",
            summary = "Bacterial skin infection causing sticky, greasy brown-black crusts around the face, ears, and body that lead to fatal dehydration if untreated.",
            signsAndSymptoms = listOf(
                "Dark brown, waxy/greasy exudate starting around eyes, snout, ears, and spreading over the body",
                "Cracked, wrinkly, smelly skin with thick dark crusts (NOT usually intensely itchy like mange)",
                "Rapid dehydration, depressed appetite, and shivering",
                "Can kill young piglets if large body area crusts over"
            ),
            detailedCause = "Caused by Staphylococcus hyicus bacteria entering tiny skin wounds from fighting (sharp needle teeth), rough concrete floors, or mange irritation.",
            transmission = "Direct skin contact, dirty pens, sharp metal/concrete edges, and fighting after mixing litters.",
            prevention = listOf(
                "Manage rough flooring, provide smooth bedding, and treat mange mites promptly",
                "Disinfect farrowing crates and minimize fighting when mixing newly weaned pigs",
                "Carefully sanitize any tail/castration/teeth equipment (avoid unnecessary clipping injury)"
            ),
            medicationAndManagement = listOf(
                "Gently bathe affected piglets in warm vet-recommended antiseptic wash (e.g. dilute chlorhexidine/iodine shampoo)",
                "Vet-prescribed injectable antibiotic (penicillin/amoxicillin or cephalosporin per sensitivity — resistance is common)",
                "Give oral electrolytes/clean water aggressively to prevent dehydration and keep warm"
            ),
            typicalWithdrawalNote = "Check injectable antibiotic label (commonly 7–21 days).",
            vetActionTrigger = "Call a vet if greasy brown skin spreads across >25% of body or multiple littermates turn dull.",
            quickLogEventType = "Treatment",
            quickLogProduct = "Antiseptic Wash + Vet Antibiotic",
            quickLogDosage = "Per vet Rx",
            quickLogRoute = "Topical",
            quickLogWithdrawalDays = 14,
            quickLogDiseaseName = "Mange / Skin Parasites"
        ),
        PigDiseaseInfo(
            id = "swine_dysentery",
            name = "Swine Dysentery (Bloody Scours)",
            alias = "Brachyspira Dysentery",
            category = DiseaseCategory.BACTERIAL,
            severity = DiseaseSeverity.HIGH,
            affectedStages = "Growers & finishers (6–26 weeks)",
            summary = "Contagious large-intestine infection causing jelly-like mucus and bright/dark blood in manure, severe wasting, and heavy economic loss.",
            signsAndSymptoms = listOf(
                "Soft, foul-smelling diarrhea streaked with shiny mucus and red/brown blood ('cement-like' to bloody)",
                "Flank hollowing, arched back, gaunt appearance, and sunken eyes",
                "Low-grade fever and depressed appetite with heavy thirst",
                "Sudden death in acute severe cases or stunted chronically sick pigs"
            ),
            detailedCause = "Caused by Brachyspira hyodysenteriae (spirochete bacterium) colonizing the colon wall and causing severe ulceration and mucus bleeding.",
            transmission = "Fecal-oral via dirty boots, shovels, wet pens, carrier pigs, and rodents (mice/rats carry it between pens!).",
            prevention = listOf(
                "Aggressive rodent control (mice and rats are a major reservoir!)",
                "Clean and dry pens completely between batches; enforce strict boot disinfection and quarantine new stock",
                "Prevent pig access to open manure drains or stagnant pooled water"
            ),
            medicationAndManagement = listOf(
                "Requires vet-prescribed water/feed/injectable medication (e.g. tiamulin or tylosin/valnemulin per local sensitivity)",
                "Isolate affected pens, clean manure twice daily, and provide clean electrolyte water",
                "Maintain rodent control and disinfect pens thoroughly to stop relapses"
            ),
            typicalWithdrawalNote = "Tiamulin/other antibiotics have strict withdrawal periods (commonly 5–21 days — check label).",
            vetActionTrigger = "Call a vet immediately whenever growers/finishers show bloody, mucus-filled diarrhea.",
            quickLogEventType = "Treatment",
            quickLogProduct = "Vet-Prescribed Dysentery Antibiotic",
            quickLogDosage = "Per vet Rx",
            quickLogRoute = "Oral",
            quickLogWithdrawalDays = 10,
            quickLogDiseaseName = "Diarrhea / Scours"
        ),
        PigDiseaseInfo(
            id = "leptospirosis",
            name = "Leptospirosis",
            alias = "Lepto (Abortion & Jaundice Disease)",
            category = DiseaseCategory.BACTERIAL,
            severity = DiseaseSeverity.MODERATE,
            isZoonotic = true,
            affectedStages = "Breeding sows, gilts & boars (young pigs can show jaundice)",
            summary = "Zoonotic bacterial disease causing sudden late-term abortions, stillbirths, and weak piglets — often spread by rat urine in feed/water.",
            signsAndSymptoms = listOf(
                "Abortion storms in late pregnancy (last 2–4 weeks) or full-term weak/stillborn litters",
                "Transient fever, reduced appetite, and yellowish skin/eyes (jaundice) in acute cases",
                "Reddish/brown urine occasionally noticed",
                "Healthy-looking carrier pigs can shed bacteria silently in urine for months"
            ),
            detailedCause = "Caused by Leptospira interrogans serovars (e.g. Pomona, Bratislava, Tarassovi). Bacteria thrive in warm, wet environments contaminated by urine.",
            transmission = "Drinking water/feed contaminated by rodent or carrier-pig urine, skin/eye splashes, and breeding contact.",
            prevention = listOf(
                "Strict rat/mouse control and sealed feed storage bins",
                "Drain stagnant puddles and ensure clean, uncontaminated drinking water",
                "Discuss Leptospira vaccination for breeding herds with a vet in endemic areas",
                "Wear gloves/eye protection when handling aborted fetuses or urine-soaked bedding (ZOONOTIC)"
            ),
            medicationAndManagement = listOf(
                "Vet-prescribed targeted antibiotic therapy (e.g. streptomycin/dihydrostreptomycin or oxytetracycline as permitted locally) to halt shedding and abortions",
                "Isolate aborting sows and safely bury/incinerate aborted materials with lime",
                "Thoroughly disinfect affected pens"
            ),
            typicalWithdrawalNote = "Verify exact withdrawal period (injectable antibiotics commonly 14–30+ days).",
            vetActionTrigger = "Call a vet on abortion storms or yellowing (jaundice); wash hands and seek medical advice if exposed staff develop fever.",
            quickLogEventType = "Treatment",
            quickLogProduct = "Vet-Prescribed Lepto Antibiotic",
            quickLogDosage = "Per vet Rx",
            quickLogRoute = "IM",
            quickLogWithdrawalDays = 21,
            quickLogDiseaseName = "Reproduction / Servicing"
        ),
        PigDiseaseInfo(
            id = "atrophic_rhinitis",
            name = "Atrophic Rhinitis",
            alias = "Twisted Snout Disease",
            category = DiseaseCategory.BACTERIAL,
            severity = DiseaseSeverity.MODERATE,
            affectedStages = "Young piglets through growers",
            summary = "Nasal infection eroding the delicate scroll bones inside the snout, causing sneezing, dark tear stains, and a visibly twisted/shortened nose.",
            signsAndSymptoms = listOf(
                "Frequent sneezing and snorting in 2–8 week old piglets",
                "Dark brown/black crescent tear stains directly beneath the inner eye corners",
                "Shortened, wrinkled, or sideways-twisted snout in progressive cases",
                "Occasional nosebleeds and noticeably slower growth rates"
            ),
            detailedCause = "Progressive form caused by toxin-producing Pasteurella multocida type D/A, often triggered after Bordetella bronchiseptica irritation, dusty feed, or high ammonia fumes.",
            transmission = "Direct snout-to-snout contact from carrier sows to piglets and airborne droplets inside crowded, poorly ventilated barns.",
            prevention = listOf(
                "Improve barn ventilation to keep ammonia levels low and cut dusty mash feed",
                "All-in/all-out farrowing rooms with thorough wash-down and disinfection",
                "Sow vaccination pre-farrowing is used in severely affected commercial herds"
            ),
            medicationAndManagement = listOf(
                "Once snout bones twist, deformity is PERMANENT — early control matters most",
                "Vet-advised antibiotic treatment in young sneezing pigs reduces nasal damage and secondary pneumonia",
                "Cull severely deformed slow-growing pigs if welfare/appetite is compromised"
            ),
            typicalWithdrawalNote = "Follow vet/label withdrawal on any antibiotics used (typically 7–21 days).",
            vetActionTrigger = "Consult a vet if widespread piglet sneezing, heavy tear stains, or twisted snouts appear.",
            quickLogEventType = "Treatment",
            quickLogProduct = "Vet-Prescribed Nasal/Resp Antibiotic",
            quickLogDosage = "Per vet Rx",
            quickLogRoute = "IM",
            quickLogWithdrawalDays = 14,
            quickLogDiseaseName = "Pneumonia / Respiratory"
        ),
        PigDiseaseInfo(
            id = "mma",
            name = "MMA / Mastitis (Post-Farrowing)",
            alias = "Mastitis-Metritis-Agalactia",
            category = DiseaseCategory.BACTERIAL,
            severity = DiseaseSeverity.HIGH,
            affectedStages = "Newly farrowed & lactating sows (1–5 days post-farrowing)",
            summary = "Painful udder inflammation, womb infection, and milk shutdown after farrowing — starves newborn piglets quickly if not treated fast.",
            signsAndSymptoms = listOf(
                "Hot, hard, swollen, red, and painful mammary glands (sow refuses to roll over to nurse)",
                "Fever (>39.5–41 °C), refusal to eat, constipation, and lying on her belly",
                "Thick foul-smelling white/yellow discharge from the vulva",
                "Hungry, squealing, restless piglets losing weight and piling up"
            ),
            detailedCause = "Caused by bacterial infection (often E. coli, Klebsiella, Streptococcus, Staphylococcus) aggravated by constipation, overfeeding/fat sows in late gestation, dirty farrowing pens, or prolonged labor.",
            transmission = "Ascending bacterial invasion from manure-soiled floors into teats or birth canal after farrowing.",
            prevention = listOf(
                "Do NOT overfeed sows during early/mid pregnancy; add fiber (pollard/lucerne) around farrowing to prevent constipation",
                "Clean and disinfect farrowing pens thoroughly and remove wet manure promptly",
                "Ensure unlimited clean drinking water (lactating sows drink 25–40 L/day!)"
            ),
            medicationAndManagement = listOf(
                "Vet-prescribed broad-spectrum antibiotic + NSAID anti-inflammatory/painkiller to restore milk flow",
                "Vet may administer oxytocin carefully (if no obstruction) to stimulate milk let-down",
                "Apply warm damp compresses to hard glands and supplement hungry piglets with milk replacer or foster sow"
            ),
            typicalWithdrawalNote = "Sows treated for MMA must complete full drug withdrawal before culling/slaughter (typically 7–28 days).",
            vetActionTrigger = "Urgent vet call if a farrowed sow refuses feed, runs fever, or stops letting piglets nurse within 24 hours.",
            quickLogEventType = "Treatment",
            quickLogProduct = "Vet-Prescribed Antibiotic + NSAID",
            quickLogDosage = "Per vet Rx",
            quickLogRoute = "IM",
            quickLogWithdrawalDays = 14,
            quickLogDiseaseName = "MMA / Mastitis"
        ),
        PigDiseaseInfo(
            id = "foot_rot",
            name = "Foot Rot & Infectious Lameness",
            alias = "Hoof Cracks / Claw Abscess",
            category = DiseaseCategory.BACTERIAL,
            severity = DiseaseSeverity.MODERATE,
            affectedStages = "Growers, finishers, sows & boars",
            summary = "Painful cracked hooves, sole ulcers, or swollen claws caused by wet rough concrete floors and bacterial invasion.",
            signsAndSymptoms = listOf(
                "Limping, favoring one leg, toe-tipping, or refusing to stand to eat",
                "Swollen red coronary band above the claw and visible cracks or dark pus holes",
                "Heat and pain when pressing the affected hoof",
                "Rapid loss of body condition and reduced boar mounting / sow heat expression"
            ),
            detailedCause = "Combination of rough/wet/slippery concrete, sharp slats, mineral imbalance (low biotin/zinc), and opportunistic bacteria (Fusobacterium, Trueperella, Streptococcus) entering cracks.",
            transmission = "Not directly contagious like FMD, though poor flooring and wet slurry affect many pigs in the same pen simultaneously.",
            prevention = listOf(
                "Repair rough, broken concrete and maintain dry, non-slip, sloped drainage floors",
                "Supply balanced pig premix with zinc, calcium/phosphorus, and biotin",
                "Keep boars and sows trim (avoid obesity that strains hooves)"
            ),
            medicationAndManagement = listOf(
                "Move lame pig immediately to a clean, dry pen with soft bedding",
                "Clean hoof gently and apply veterinary antiseptic spray (e.g. oxytetracycline/iodine spray)",
                "For swollen hot joints/deep abscesses, vet prescribes injectable antibiotic + NSAID pain relief; rule out FMD if blisters exist!"
            ),
            typicalWithdrawalNote = "Check antibiotic/NSAID label (commonly 7–21 days before slaughter).",
            vetActionTrigger = "Call a vet IMMEDIATELY if multiple pigs limp suddenly with snout/hoof blisters (rule out FMD) or fail to bear weight.",
            quickLogEventType = "Treatment",
            quickLogProduct = "Hoof Antiseptic + Vet Rx",
            quickLogDosage = "Per vet Rx",
            quickLogRoute = "Topical",
            quickLogWithdrawalDays = 14,
            quickLogDiseaseName = "Foot Rot / Lameness"
        ),

        // ── 3. PARASITIC ───────────────────────────────────────────────────────
        PigDiseaseInfo(
            id = "coccidiosis",
            name = "Coccidiosis (Yellow Scours)",
            alias = "Neonatal Piglet Coccidiosis",
            category = DiseaseCategory.PARASITIC,
            severity = DiseaseSeverity.HIGH,
            affectedStages = "Suckling piglets (5–21 days old)",
            summary = "Stubborn greasy yellow-to-cream pasty diarrhea between Day 5 and Day 21 that does NOT respond to antibiotics and stunts weaning weight.",
            signsAndSymptoms = listOf(
                "Pasty, greasy yellow, creamy, or greyish foul-smelling diarrhea (starts after Day 5)",
                "Affected piglets remain bright initially, then become hairy, dehydrated, and stunted",
                "Does NOT improve with standard antibiotics (key clue vs E. coli!)",
                "Low direct death rate alone, but causes large uneven weaning weights"
            ),
            detailedCause = "Caused by microscopic protozoan parasite Cystoisospora (Isospora) suis destroying the absorptive lining of the small intestine.",
            transmission = "Hardy oocysts shed in feces survive normal bleach/common disinfectants and stay inside farrowing crates from one litter to the next.",
            prevention = listOf(
                "Oral Toltrazuril 5% single preventive drench at Day 3–5 of life (vet-recommended dose)",
                "Deep clean farrowing pens using hot steam (>70 °C) or specific anti-coccidial disinfectants (cresol/chlorocresol-based)",
                "Keep farrowing floors warm and dry; scrape sow manure twice daily"
            ),
            medicationAndManagement = listOf(
                "Antibiotics do NOT kill coccidia",
                "Administer toltrazuril 5% orally as directed for prevention/early control (poor benefit once gut lining is severely eroded)",
                "Provide warm creep bedding and oral electrolytes to prevent dehydration"
            ),
            typicalWithdrawalNote = "Toltrazuril has a long meat withdrawal (often 70–77 days — verify brand label!).",
            vetActionTrigger = "Consult a vet if yellow pasty diarrhea persists past Day 7 despite clean pens and antibiotics.",
            linkedProtocolId = "coccidiosis_prev",
            quickLogEventType = "Treatment",
            quickLogProduct = "Toltrazuril 5% (Coccidiosis)",
            quickLogDosage = "0.4 ml/kg oral (check label)",
            quickLogRoute = "Oral",
            quickLogWithdrawalDays = 70,
            quickLogDiseaseName = "Diarrhea / Scours"
        ),
        PigDiseaseInfo(
            id = "worms",
            name = "Internal Worms (Roundworms / Whipworms)",
            alias = "Ascaris suum & Intestinal Helminths",
            category = DiseaseCategory.PARASITIC,
            severity = DiseaseSeverity.MODERATE,
            affectedStages = "Weaners, growers, finishers & breeding herd",
            summary = "Hidden profit killer causing pot-bellies, rough coats, dry coughing ('milk spot' liver damage), and poor feed conversion across the herd.",
            signsAndSymptoms = listOf(
                "Pot-bellied, thin pigs with dull rough hair and slow weight gain",
                "Dry intermittent cough (migrating roundworm larvae pass through lungs!)",
                "Pale gums/anemia or bloody mucus diarrhea in heavy whipworm burdens",
                "Spaghetti-like white worms sometimes visible in manure; white 'milk spots' on condemned livers at slaughter"
            ),
            detailedCause = "Primarily large roundworm (Ascaris suum), whipworm (Trichuris suis), nodular worm, and stomach worms. Worm eggs survive months to years in dirt/cracked concrete.",
            transmission = "Ingesting sticky microscopic worm eggs from manure-soiled floors, outdoor soil, dirty sow udders, or shared troughs.",
            prevention = listOf(
                "Deworm systematically from Week 6–8 and repeat every 90 days (quarterly) or per fecal egg count",
                "Deworm pregnant sows 2 weeks before moving to farrowing pens (wash udder clean)",
                "Clean manure daily, seal floor cracks, and rotate/scrape outdoor dirt runs"
            ),
            medicationAndManagement = listOf(
                "Vet-recommended broad-spectrum dewormer: Ivermectin SC (also treats mange/lice), Albendazole, Fenbendazole, or Levamisole oral",
                "Dose accurately by body weight — underdosing drives drug resistance",
                "Clean/disinfect pens 24–48 hours after deworming to prevent rapid re-infection"
            ),
            typicalWithdrawalNote = "Strictly enforce withdrawal: e.g. Albendazole ~14d, Levamisole ~7–14d, Ivermectin SC ~18–35d (check label!).",
            vetActionTrigger = "Consult a vet for fecal egg counts if pigs stay pot-bellied and cough despite routine deworming.",
            linkedProtocolId = "deworming",
            quickLogEventType = "Deworming",
            quickLogProduct = "Deworming (Ivermectin / Albendazole)",
            quickLogDosage = "1 ml / 33 kg SC (check label)",
            quickLogRoute = "SC",
            quickLogWithdrawalDays = 28,
            quickLogDiseaseName = "Internal / Skin Parasites"
        ),
        PigDiseaseInfo(
            id = "mange",
            name = "Sarcoptic Mange (Skin Mites)",
            alias = "Pig Scabies / Itchy Crusty Skin",
            category = DiseaseCategory.PARASITIC,
            severity = DiseaseSeverity.MODERATE,
            affectedStages = "All ages (common in growers, sows & boars)",
            summary = "Microscopic burrowing skin mites causing relentless scratching/rubbing against walls, thick grey ear crusts, bleeding sores, and poor growth.",
            signsAndSymptoms = listOf(
                "Intense constant itching — pigs rub flanks aggressively against walls, gates, and posts",
                "Frequent ear shaking and head flicking",
                "Thick, dry, greyish-white scaly crusts inside ears, on neck, elbows, and hocks",
                "Small red bumps, hair loss, thickened wrinkled skin, and poor weight gain"
            ),
            detailedCause = "Caused by Sarcoptes scabiei var. suis, microscopic mites that tunnel beneath the skin surface to lay eggs, triggering severe allergic itching.",
            transmission = "Direct body contact between pigs (especially sow-to-piglet and boar-to-sow during mating) or rubbing posts/bedding used within the last few days.",
            prevention = listOf(
                "Treat ALL new purchased pigs in quarantine before mixing into the main herd",
                "Include breeding sows (pre-farrowing) and boars in regular herd ectoparasite control",
                "Avoid overcrowded dirty pens where mites transmit rapidly"
            ),
            medicationAndManagement = listOf(
                "Injectable Ivermectin or Doramectin (per vet label) treats ALL pigs in the affected group simultaneously — treat twice 14 days apart to catch newly hatched eggs",
                "Approved acaricide wash/spray (e.g. amitraz/phoxim as licensed for swine) can aid heavy crust removal — follow exact dilution safety!",
                "Clean and spray/disinfect rubbing walls and bedding simultaneously"
            ),
            typicalWithdrawalNote = "Ivermectin SC typically 18–35 days withdrawal before slaughter (check exact brand label!).",
            vetActionTrigger = "Consult a vet if itching persists after two properly dosed treatments or skin develops pus infections.",
            linkedProtocolId = "deworming",
            quickLogEventType = "Deworming",
            quickLogProduct = "Ivermectin 1% (Mange / Worms)",
            quickLogDosage = "1 ml / 33 kg SC (repeat 14d)",
            quickLogRoute = "SC",
            quickLogWithdrawalDays = 28,
            quickLogDiseaseName = "Mange / Skin Parasites"
        ),
        PigDiseaseInfo(
            id = "lice",
            name = "Pig Lice & External Parasites",
            alias = "Haematopinus suis",
            category = DiseaseCategory.PARASITIC,
            severity = DiseaseSeverity.MODERATE,
            affectedStages = "All ages (most common in older growers, sows & boars)",
            summary = "Large visible blood-sucking lice clinging to ear folds and belly causing irritation, mild anemia, skin damage, and potential spread of blood diseases.",
            signsAndSymptoms = listOf(
                "Dark grey-brown flattened insects (4–6 mm) visibly crawling behind ears, neck folds, flanks, and inner thighs",
                "Tiny pale/white eggs (nits) glued firmly onto coarse bristles",
                "Restlessness, frequent rubbing, mild hair loss, and skin scratches",
                "Poor growth rate and slight paleness in heavily infested piglets"
            ),
            detailedCause = "Caused by the pig louse (Haematopinus suis), the largest louse infecting livestock — spends its entire life cycle on the pig.",
            transmission = "Direct pig-to-pig contact and contaminated sleeping mats/farrowing bedding.",
            prevention = listOf(
                "Inspect ears, neck folds, and flanks of every new arrival during quarantine",
                "Clean out dirty straw/sawdust bedding regularly and include sows/boars in routine deworming/ectoparasite checks"
            ),
            medicationAndManagement = listOf(
                "Injectable Ivermectin/Doramectin or swine-approved pour-on/spray kills adult lice (repeat in 10–14 days to kill hatching nits)",
                "Treat every pig in the same pen at the same time",
                "Replace infested bedding completely"
            ),
            typicalWithdrawalNote = "Check exact brand label withdrawal (e.g. Ivermectin 18–35 days).",
            vetActionTrigger = "Consult a vet if severe infestation causes anemia in young piglets or fails to clear after repeat treatment.",
            linkedProtocolId = "deworming",
            quickLogEventType = "Deworming",
            quickLogProduct = "Ivermectin 1% (External Parasites)",
            quickLogDosage = "1 ml / 33 kg SC",
            quickLogRoute = "SC",
            quickLogWithdrawalDays = 28,
            quickLogDiseaseName = "Mange / Skin Parasites"
        ),

        // ── 4. NUTRITIONAL & METABOLIC ─────────────────────────────────────────
        PigDiseaseInfo(
            id = "anemia",
            name = "Piglet Iron-Deficiency Anemia",
            alias = "Baby Pig Anemia / Thumps",
            category = DiseaseCategory.NUTRITIONAL,
            severity = DiseaseSeverity.HIGH,
            affectedStages = "Suckling piglets (1–4 weeks, indoor concrete floors)",
            summary = "Extremely common preventable deficiency in indoor piglets raised on concrete without access to soil, causing pale white ears, weakness, and 'thumps'.",
            signsAndSymptoms = listOf(
                "Noticeably pale, chalky-white skin, ears, snout, and inner eyelids/gums",
                "Labored jerky breathing ('thumps'), fast heartbeat, and rapid tiring",
                "Lethargy, wrinkled puffy neck/shoulders, and stunted slow growth",
                "Increased susceptibility to scours and sudden death in the fastest-growing piglets"
            ),
            detailedCause = "Piglets are born with tiny iron reserves and grow 4–5× birth weight in 3 weeks, yet sow milk provides only ~10% of the daily iron needed. Concrete floors cut off natural rooting in soil.",
            transmission = "NOT contagious — purely nutritional deficiency affecting entire litters on concrete/slatted floors unless supplemented.",
            prevention = listOf(
                "Inject Iron Dextran 20% (100–200 mg Fe = 1–2 ml IM in neck muscle) on Day 2–3 after birth",
                "Optional repeat dose at Day 10–14 for very fast-growing litters or delayed creep feeding",
                "Introduce iron-rich creep starter feed from Day 7"
            ),
            medicationAndManagement = listOf(
                "Give injectable Iron Dextran or Gleptoferron (check label dosage carefully — overdose can be toxic in newborn piglets!)",
                "Use a clean sharp needle into the neck muscle (never the ham — preserves meat quality)",
                "Avoid injecting vitamin E/selenium and iron carelessly without checking vet guidance"
            ),
            typicalWithdrawalNote = "0 days meat withdrawal for standard Iron Dextran injections (verify label).",
            vetActionTrigger = "Consult a vet if pale piglets fail to brighten within a week of iron injection (rule out blood loss/parasites).",
            linkedProtocolId = "iron_dextran",
            quickLogEventType = "Vitamin",
            quickLogProduct = "Iron Dextran 20%",
            quickLogDosage = "1–2 ml (200 mg Fe)",
            quickLogRoute = "IM",
            quickLogWithdrawalDays = 0,
            quickLogDiseaseName = "Iron Deficiency / Anemia"
        ),
        PigDiseaseInfo(
            id = "salt_poisoning",
            name = "Salt Poisoning (Water Deprivation)",
            alias = "Sodium Ion Toxicity",
            category = DiseaseCategory.NUTRITIONAL,
            severity = DiseaseSeverity.CRITICAL,
            affectedStages = "All ages (especially weaners & growers)",
            summary = "Sudden brain-swelling emergency caused by frozen/broken nipple drinkers, empty troughs, or >0.5% salt in feed — NOT just eating excess salt!",
            signsAndSymptoms = listOf(
                "Aimless wandering, pressing head into walls/corners, walking in circles",
                "Apparent blindness, dog-sitting posture, twitching snout and ears",
                "Repeated rhythmic seizures/convulsions every 5–10 minutes ('paddling' legs)",
                "Extreme thirst followed by rapid death if water is restored too suddenly in large gulps"
            ),
            detailedCause = "Usually triggered by 18–24+ hours of accidental water deprivation (blocked nipple, empty tank, broken pipe) OR excess salt (>0.5%) in home-mixed feed or salty hotel swill. Sodium builds up in the brain and draws fluid in rapidly when pigs finally drink freely.",
            transmission = "NOT contagious — affects multiple pigs in any pen sharing a broken drinker or overly salty feed batch.",
            prevention = listOf(
                "Check EVERY nipple drinker and water flow rate twice daily (ensure adequate flow for stage)",
                "Cap Stock/Animal Salt strictly at 0.25–0.5% (2.5–5 g/kg) in homemade feed mixes and weigh accurately!",
                "Never feed salty cured scraps, brine, or whey without unlimited fresh water"
            ),
            medicationAndManagement = listOf(
                "CRITICAL: Do NOT suddenly flood dehydrated convulsing pigs with unlimited water — rapid rehydration worsens brain swelling!",
                "Rehydrate GRADUALLY with small, measured drinks of fresh water every 30–60 minutes as directed by a vet",
                "Remove suspected salty feed immediately and call a vet for supportive/anti-edema care"
            ),
            typicalWithdrawalNote = "0 days if supportive water management only; confirm if vet injects medications.",
            vetActionTrigger = "EMERGENCY vet call on head-pressing, circling, blindness, or rhythmic seizures — immediately inspect drinkers!",
            quickLogEventType = "Treatment",
            quickLogProduct = "Gradual Water Rehydration / Vet Rx",
            quickLogDosage = "Small frequent drinks",
            quickLogRoute = "Oral",
            quickLogWithdrawalDays = 0,
            quickLogDiseaseName = "Routine Check / Treatment"
        ),
        PigDiseaseInfo(
            id = "mycotoxin",
            name = "Mycotoxicosis (Aflatoxin / Moldy Feed)",
            alias = "Feed Mold Poisoning",
            category = DiseaseCategory.NUTRITIONAL,
            severity = DiseaseSeverity.HIGH,
            affectedStages = "All ages (piglets, gilts & sows most sensitive)",
            summary = "Slow or acute liver, gut, and reproductive poisoning from damp, moldy maize, wheat, or groundnut/oilseed cakes containing aflatoxins or fusarium toxins.",
            signsAndSymptoms = listOf(
                "Sudden feed refusal, poor growth, and uneven unthrifty herd performance",
                "Yellowish skin/eyes (jaundice), pale liver, and dark urine (aflatoxin)",
                "Swollen reddened vulvas in young non-cycling gilts or abortions (zearalenone)",
                "Vomiting, mouth sores, reduced immunity, and poor vaccine response"
            ),
            detailedCause = "Toxins (aflatoxins, DON/vomitoxin, zearalenone, fumonisins) produced by Aspergillus/Fusarium molds growing on wet, damaged, or poorly stored maize, pollard, and oilcakes.",
            transmission = "NOT contagious — originates directly from contaminated feed bags or damp storage silos.",
            prevention = listOf(
                "Store grains dry (<13% moisture) on wooden pallets off the floor in leak-free, ventilated rooms",
                "Inspect maize & cakes before milling — discard visible green, black, or musty-smelling clumps",
                "Add a proven commercial Toxin Binder (0.1–0.3% = 1–3 g/kg) in formulated feed mixes, especially in rainy seasons"
            ),
            medicationAndManagement = listOf(
                "STOP feeding the suspected moldy batch IMMEDIATELY and switch to clean fresh feed",
                "NO specific antidote reverses liver damage once advanced",
                "Vet may advise liver-support vitamins (B-complex/ADE), clean electrolyte water, and adding toxin binder to future rations"
            ),
            typicalWithdrawalNote = "0 days for toxin binder/vitamins; avoid slaughtering visibly jaundiced pigs until vet inspects.",
            vetActionTrigger = "Consult a vet if whole pens suddenly refuse feed, develop swollen vulvas in young gilts, or show yellowing.",
            quickLogEventType = "Vitamin",
            quickLogProduct = "Multivitamin AD3E / Liver Support",
            quickLogDosage = "1–2 ml IM (per weight)",
            quickLogRoute = "IM",
            quickLogWithdrawalDays = 0,
            quickLogDiseaseName = "Routine Check / Treatment"
        )
    )

    fun filter(category: DiseaseCategory, notifiableOnly: Boolean, query: String): List<PigDiseaseInfo> {
        val q = query.trim().lowercase(Locale.ROOT)
        return diseases.filter { d ->
            val matchesCat = category == DiseaseCategory.ALL || d.category == category
            val matchesNotif = !notifiableOnly || d.isNotifiable
            val matchesQuery = q.isEmpty() ||
                d.name.lowercase(Locale.ROOT).contains(q) ||
                d.alias.lowercase(Locale.ROOT).contains(q) ||
                d.summary.lowercase(Locale.ROOT).contains(q) ||
                d.affectedStages.lowercase(Locale.ROOT).contains(q) ||
                d.detailedCause.lowercase(Locale.ROOT).contains(q) ||
                d.signsAndSymptoms.any { it.lowercase(Locale.ROOT).contains(q) } ||
                d.medicationAndManagement.any { it.lowercase(Locale.ROOT).contains(q) }
            matchesCat && matchesNotif && matchesQuery
        }
    }

    fun findById(id: String): PigDiseaseInfo? = diseases.find { it.id == id }
}
