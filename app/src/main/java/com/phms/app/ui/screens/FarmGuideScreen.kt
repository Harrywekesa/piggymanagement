package com.phms.app.ui.screens

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.phms.app.data.updater.GitHubUpdateChecker
import com.phms.app.ui.viewmodel.MainViewModel

data class FaqItem(
    val id: String,
    val category: String,
    val question: String,
    val answer: String,
    val actionRoute: String? = null,
    val actionLabel: String? = null
)

data class TourStep(
    val stepNumber: Int,
    val title: String,
    val description: String,
    val icon: ImageVector,
    val route: String
)

private data class GuideIngredientInfo(
    val name: String,
    val emoji: String,
    val role: String,
    val typicalPct: String,
    val isMicroAdditive: Boolean,
    val whyItMatters: String,
    val tip: String,
    val accentColor: Color
)

private data class GuideFeedStage(
    val stage: String,
    val emoji: String,
    val ageWeight: String,
    val targetCP: String,
    val energyMj: String,
    val keyIngredients: List<Pair<String, String>>,
    val substitutions: List<String>,
    val accentColor: Color,
    val bgColor: Color
)

private enum class FarmGuideTab(val index: Int, val label: String) {
    GUIDE(0, "App Guide"),
    FEEDING_KEY(1, "Feeding Key"),
    INGREDIENTS(2, "Ingredients"),
    FORMULAS(3, "Mix Guide")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FarmGuideScreen(
    viewModel: MainViewModel,
    navController: NavController,
    autoStartTour: Boolean = false,
    initialTab: Int = 0
) {
    val activePigs by viewModel.activePigs.collectAsState()
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 3)) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var expandedFaqId by remember { mutableStateOf<String?>(null) }
    var expandedIngredientName by remember { mutableStateOf<String?>(null) }
    var showGuidedTour by remember { mutableStateOf(autoStartTour) }

    val faqList = remember {
        listOf(
            FaqItem(
                id = "feed_1",
                category = "Feed & Nutrition",
                question = "How do Feed Formulator, Mixed Batches & Additives work?",
                answer = "Open Feed -> Formulator, pick a preset (Starter, Grower, Finisher, Sow) or custom percentages, and mix a batch. Raw ingredients are deducted into a cost-tracked Mixed Batch. Forgot an additive like Toxin Binder or Premix? Tap '+ Additive' on the batch card later to add its weight and cost.",
                actionRoute = "feed",
                actionLabel = "Open Feed & Formulator"
            ),
            FaqItem(
                id = "feed_2",
                category = "Feed & Nutrition",
                question = "How does Auto Daily Feeding & Backlog Sync deduct stock?",
                answer = "When Auto-Feeding is enabled, PHMS checks each category's daily kg ration once per day and deducts sequentially from available Mixed Batches (or complete shop bags, never micro-additives like Lime or Premix). It skips days where a Full Herd feeding was already logged, and 'Log a Past Day' catches up missed days accurately.",
                actionRoute = "feed",
                actionLabel = "View Feeding Logs"
            ),
            FaqItem(
                id = "feed_3",
                category = "Feed & Nutrition",
                question = "My physical remaining feed differs from the batch kg - how do I fix it?",
                answer = "Open Feed -> Inventory -> Mixed Batches, tap your batch card to inspect ingredients, then tap 'Adjust kg' to reconcile the physical scoop/bucket balance (and update unit price if needed). Use 'Add Feed Stock / Bag' to restock raw grains or complete commercial feeds.",
                actionRoute = "feed",
                actionLabel = "Manage Mixed Batches"
            ),
            FaqItem(
                id = "alerts_1",
                category = "Alerts & Breeding",
                question = "When do critical popup notifications appear on my notification bar?",
                answer = "PHMS sends high-priority status-bar alerts when: (1) a sow is due to farrow today or within 2 days, (2) a mixed batch has <= 2 days of feed left or hits 0 kg depleted, or (3) active Mortality Spike or drug Withdrawal critical alerts trigger. Enable alerts in Farm Settings -> Alerts & Automation.",
                actionRoute = "breeding",
                actionLabel = "Breeding & Farrowing"
            ),
            FaqItem(
                id = "pigs_1",
                category = "Pigs & Herd",
                question = "How do I add a new pig with a photo and pedigree?",
                answer = "Go to the Pigs tab and tap the '+' button. Tap the avatar to capture a photo or choose from gallery, then fill in tag number, breed, sex, pen, and Mother Sow / Father Boar under 'Parentage & Pedigree Lineage'.",
                actionRoute = "add_edit_pig/-1",
                actionLabel = "Add Pig Now"
            ),
            FaqItem(
                id = "pigs_2",
                category = "Pigs & Herd",
                question = "How does automatic weight-based stage promotion work?",
                answer = "Stage promotions evaluate weight milestones: Piglet (<15 kg), Weaner (15-30 kg), Grower (30-60 kg), and Finisher (60 kg+). Whenever you record a new weight, PHMS computes ADG and automatically promotes the pig when ready.",
                actionRoute = "pigs",
                actionLabel = "View Herd"
            ),
            FaqItem(
                id = "health_1",
                category = "Health & Vet",
                question = "How do drug withdrawal blocks work on treatments & sales?",
                answer = "When logging a treatment with withdrawal days (for a single pig or herd/category), the animal enters an active withdrawal monitor. PHMS blocks market sales for that pig until the withdrawal countdown clears cleanly.",
                actionRoute = "health",
                actionLabel = "Open Health Module"
            ),
            FaqItem(
                id = "sales_1",
                category = "Sales & Reports",
                question = "How are P&L profit, buyer details & PDF reports calculated?",
                answer = "Market sales save buyer name, phone, type, and location alongside exact logged pig weights. Feed costs use each feeding log's snapshotted batch/ingredient cost/kg. Go to More -> Reports & Analytics to view P&L breakdowns and export PDF reports.",
                actionRoute = "reports",
                actionLabel = "Financial Reports"
            )
        )
    }

    val ingredientGuides = remember {
        listOf(
            GuideIngredientInfo(
                name = "Whole Ground Maize",
                emoji = "🌽",
                role = "Primary Energy Base",
                typicalPct = "60-71% of diet",
                isMicroAdditive = false,
                whyItMatters = "High starch drives daily growth energy and carcass weight gain. Grind medium-fine for growers and finishers, finer for starters.",
                tip = "Do not exceed 75% - too much maize dilutes protein and deposits back fat.",
                accentColor = Color(0xFFFFB74D)
            ),
            GuideIngredientInfo(
                name = "Wheat / Pollard",
                emoji = "🌾",
                role = "Secondary Energy + Fibre",
                typicalPct = "10-15% of diet",
                isMicroAdditive = false,
                whyItMatters = "Adds gut-friendly fibre and improves stool consistency alongside moderate energy for sows and growers.",
                tip = "Avoid feeding pollard excessively to young piglets (<15 kg) - high fibre lowers digestibility.",
                accentColor = Color(0xFFD4A373)
            ),
            GuideIngredientInfo(
                name = "Soybean Meal",
                emoji = "🫘",
                role = "Primary Plant Protein",
                typicalPct = "8-18% of diet",
                isMicroAdditive = false,
                whyItMatters = "44-48% crude protein rich in lysine and methionine. Heat processing removes anti-nutritional trypsin inhibitors present in raw beans.",
                tip = "Always use roasted/processed soybean meal, never raw whole beans.",
                accentColor = Color(0xFF8BC34A)
            ),
            GuideIngredientInfo(
                name = "Sunflower Cake",
                emoji = "🌻",
                role = "Economical Protein",
                typicalPct = "4-7% of diet",
                isMicroAdditive = false,
                whyItMatters = "28-32% crude protein from oil extraction, cutting formulation cost cleanly in grower and finisher batches.",
                tip = "Use de-oiled cake rather than raw seed oil excess, which softens finisher carcass fat.",
                accentColor = Color(0xFFFFCC02)
            ),
            GuideIngredientInfo(
                name = "Cotton Seedcake",
                emoji = "🌾",
                role = "Oilseed Protein",
                typicalPct = "2% Starter · 5% Grower · 6% Finisher",
                isMicroAdditive = false,
                whyItMatters = "38-42% crude protein locally available oilcake that reduces soybean meal costs in growing and finishing diets.",
                tip = "Contains gossypol - keep <= 2-3% for young weaners (<25 kg) and <= 6-8% max in growers/finishers.",
                accentColor = Color(0xFFA5D6A7)
            ),
            GuideIngredientInfo(
                name = "Fishmeal / Omena",
                emoji = "🐟",
                role = "Animal Protein + Lysine",
                typicalPct = "1-3% of diet",
                isMicroAdditive = false,
                whyItMatters = "60-65% protein with bioavailable lysine and vitamin B12 for strong piglet immunity and lactating sow milk yield.",
                tip = "Keep <= 1% in late finisher diets to prevent fishy pork flavour.",
                accentColor = Color(0xFF4DD0E1)
            ),
            GuideIngredientInfo(
                name = "Vegetable Oil",
                emoji = "🛢️",
                role = "Energy Density Booster",
                typicalPct = "0.2-1.5% of diet",
                isMicroAdditive = true,
                whyItMatters = "Supplies 2.25x carbohydrate energy, cuts dustiness, and helps fat-soluble vitamin absorption in starter and lactation rations.",
                tip = "Keep added fat < 5% total diet to avoid scouring and loose droppings.",
                accentColor = Color(0xFFFFD54F)
            ),
            GuideIngredientInfo(
                name = "2% Pig Feed Premix",
                emoji = "💊",
                role = "Vitamins & Trace Minerals",
                typicalPct = "2% of diet",
                isMicroAdditive = true,
                whyItMatters = "Provides vitamins A, D3, E, K, B-complex, Zn, Fe, Cu, Se, and I required for immunity, fertility, and FCR.",
                tip = "Micro-additive only - always mix thoroughly through a complete ration, never feed straight.",
                accentColor = Color(0xFFCE93D8)
            ),
            GuideIngredientInfo(
                name = "Feed Lime (Limestone)",
                emoji = "🪨",
                role = "Calcium Supplement",
                typicalPct = "0.3-1.2% of diet",
                isMicroAdditive = true,
                whyItMatters = "Cheap ~38% calcium source for skeletal growth and lactating sow milk output.",
                tip = "Never exceed 1.2% (except high-yield lactation) - excess calcium blocks zinc & phosphorus.",
                accentColor = Color(0xFFB0BEC5)
            ),
            GuideIngredientInfo(
                name = "DCP / Bone Meal",
                emoji = "🦴",
                role = "Phosphorus + Calcium",
                typicalPct = "0.2-0.7% of diet",
                isMicroAdditive = true,
                whyItMatters = "Delivers bioavailable phosphorus for bone strength and ATP metabolism alongside calcium (target ~1.2:1 Ca:P).",
                tip = "Balance with Feed Lime; never feed straight as a daily ration.",
                accentColor = Color(0xFF90A4AE)
            ),
            GuideIngredientInfo(
                name = "Toxin Binder",
                emoji = "🛡️",
                role = "Mycotoxin Protection",
                typicalPct = "0.1-0.3% (1-3 g/kg)",
                isMicroAdditive = true,
                whyItMatters = "Binds aflatoxins and mould toxins in stored grains so liver damage, gut inflammation, and poor appetite are prevented.",
                tip = "Can be blended post-mix using '+ Additive' on your Mixed Batch card if omitted during mixing.",
                accentColor = Color(0xFF4CAF50)
            ),
            GuideIngredientInfo(
                name = "Stock / Animal Salt",
                emoji = "🧂",
                role = "Electrolytes & Palatability",
                typicalPct = "0.2-0.5% of diet",
                isMicroAdditive = true,
                whyItMatters = "Provides sodium and chloride for digestion, acid-base balance, and consistent water intake.",
                tip = "Never exceed 0.5% and always ensure free clean drinking water to prevent salt poisoning.",
                accentColor = Color(0xFF80DEEA)
            )
        )
    }

    val mixStages = remember {
        listOf(
            GuideFeedStage(
                stage = "Starter / Weaner",
                emoji = "🐷",
                ageWeight = "4-10 weeks · 7-25 kg",
                targetCP = ">18% Crude Protein",
                energyMj = "13-14 MJ/kg ME",
                keyIngredients = listOf(
                    "Maize 590 kg" to "59% - primary energy base",
                    "Soybean Meal 170 kg" to "17% - high CP for rapid lean growth",
                    "Wheat / Pollard 100 kg" to "10% - digestible fibre + energy",
                    "Sunflower Cake 45 kg" to "4.5% - complementary protein",
                    "Cotton Seedcake 20 kg" to "2% - strict gossypol starter cap",
                    "Fishmeal / Omena 30 kg" to "3% - rich lysine & immunity support",
                    "Veg Oil 10 kg" to "1% - concentrated energy",
                    "Premix 2% + Lime + DCP + Salt" to "micronutrient foundation"
                ),
                substitutions = listOf(
                    "Fishmeal -> blood meal at equal rate if omena is costly",
                    "Soybean Meal -> roasted field peas (max 15%) if soy unavailable",
                    "Wheat -> dehulled sorghum (max 10%)"
                ),
                accentColor = Color(0xFF81C784),
                bgColor = Color(0xFF122316)
            ),
            GuideFeedStage(
                stage = "Grower",
                emoji = "🐖",
                ageWeight = "10-18 weeks · 25-60 kg",
                targetCP = "16-18% Crude Protein",
                energyMj = "12.5-13.5 MJ/kg ME",
                keyIngredients = listOf(
                    "Maize 650 kg" to "65% - higher energy for frame growth",
                    "Wheat 100 kg" to "10% - gut health constant",
                    "Soybean Meal 110 kg" to "11% - balanced amino acids",
                    "Sunflower Cake 50 kg" to "5% - economical local protein",
                    "Cotton Seedcake 50 kg" to "5% - safe grower oilcake protein",
                    "Fishmeal 10 kg" to "1% - cost-effective lysine boost",
                    "Oil 2 kg" to "0.2% - dust suppression",
                    "Premix 2% + Lime + DCP + Salt" to "unchanged from starter"
                ),
                substitutions = listOf(
                    "Sunflower Cake can offset part of Soybean Meal in growers",
                    "Canola meal -> up to 10% if soybean meal is scarce",
                    "Dry cassava flour -> up to 15% maize replacement"
                ),
                accentColor = Color(0xFF64B5F6),
                bgColor = Color(0xFF0D1E2E)
            ),
            GuideFeedStage(
                stage = "Finisher",
                emoji = "🏆",
                ageWeight = "18-24 weeks · 60-100 kg",
                targetCP = "14-16% Crude Protein",
                energyMj = "12-13 MJ/kg ME",
                keyIngredients = listOf(
                    "Maize 690 kg" to "69% - maximize market finishing gain",
                    "Wheat 100 kg" to "10% - digestive regularity",
                    "Soybean Meal 70 kg" to "7% - lower CP requirement",
                    "Cotton Seedcake 60 kg" to "6% - economical finisher protein",
                    "Sunflower Cake 40 kg" to "4% - secondary protein",
                    "Fishmeal 10 kg" to "1% - cap at <= 1% to keep pork clean",
                    "Oil 2 kg" to "0.2% - minimal",
                    "Premix 2% + Lime + DCP + Salt" to "unchanged"
                ),
                substitutions = listOf(
                    "Keep Fishmeal <= 1% to avoid off-flavours",
                    "Molasses -> up to 5% maize replacement for palatability",
                    "Palm kernel cake -> up to 10% (trim sunflower cake equally)"
                ),
                accentColor = Color(0xFFFFB74D),
                bgColor = Color(0xFF1E180A)
            ),
            GuideFeedStage(
                stage = "Lactating Sow",
                emoji = "🐷💕",
                ageWeight = "Farrowing to weaning · 150-250 kg",
                targetCP = ">17% Crude Protein",
                energyMj = "13-14 MJ/kg ME",
                keyIngredients = listOf(
                    "Maize 620 kg" to "62% - high energy for heavy milk flow",
                    "Soybean Meal 180 kg" to "18% - protein for milk synthesis",
                    "Wheat 100 kg" to "10% - prevents farrowing constipation",
                    "Fishmeal 30 kg" to "3% - extra lysine for litter colostrum",
                    "Feed Lime 12 kg" to "1.2% - extra calcium for milk",
                    "Veg Oil 20 kg" to "2% - energy without gut fill overload"
                ),
                substitutions = listOf(
                    "Add 5% lucerne (alfalfa) meal for soft stool during lactation",
                    "Increase oil to 3% if sow drops body condition while nursing",
                    "Synthetic lysine (500 g/t) if omena is out of stock"
                ),
                accentColor = Color(0xFFF06292),
                bgColor = Color(0xFF2A0D1A)
            )
        )
    }

    val categories = remember {
        listOf("All", "Feed & Nutrition", "Alerts & Breeding", "Pigs & Herd", "Health & Vet", "Sales & Reports")
    }

    val filteredFaqs = remember(faqList, selectedCategory, searchQuery) {
        faqList.filter { faq ->
            (selectedCategory == "All" || faq.category == selectedCategory) &&
                (searchQuery.isBlank() ||
                    faq.question.contains(searchQuery, ignoreCase = true) ||
                    faq.answer.contains(searchQuery, ignoreCase = true) ||
                    faq.category.contains(searchQuery, ignoreCase = true))
        }
    }

    val filteredIngredients = remember(ingredientGuides, searchQuery) {
        if (searchQuery.isBlank()) ingredientGuides
        else ingredientGuides.filter {
            it.name.contains(searchQuery, ignoreCase = true) ||
                it.role.contains(searchQuery, ignoreCase = true) ||
                it.whyItMatters.contains(searchQuery, ignoreCase = true) ||
                it.tip.contains(searchQuery, ignoreCase = true)
        }
    }

    val filteredStages = remember(mixStages, searchQuery) {
        if (searchQuery.isBlank()) mixStages
        else mixStages.filter { s ->
            s.stage.contains(searchQuery, ignoreCase = true) ||
                s.targetCP.contains(searchQuery, ignoreCase = true) ||
                s.keyIngredients.any { it.first.contains(searchQuery, ignoreCase = true) || it.second.contains(searchQuery, ignoreCase = true) } ||
                s.substitutions.any { it.contains(searchQuery, ignoreCase = true) }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0D1117))) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Unified Header
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(Color(0xFF1B3A1B)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.School, contentDescription = null, tint = Color(0xFF81C784), modifier = Modifier.size(19.dp))
                        }
                        Column {
                            Text(
                                "Farm Guide & Academy",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "How-tos, feeding key, ingredients & tour",
                                color = Color(0xFF8B949E),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                },
                actions = {
                    OutlinedButton(
                        onClick = { showGuidedTour = true },
                        border = BorderStroke(1.dp, Color(0xFF2E7D32)),
                        shape = RoundedCornerShape(18.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Icon(Icons.Default.Explore, contentDescription = "Guided Tour", tint = Color(0xFF4CAF50), modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Tour", color = Color(0xFF4CAF50), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )

            // Global Search Bar + Tab Strip
            Surface(
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (selectedTab != FarmGuideTab.FEEDING_KEY.index) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = {
                                Text(
                                    "Search guides, ingredients, formulas (e.g. lime, farrowing, finisher)...",
                                    color = Color(0xFF8B949E),
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = { Icon(Icons.Default.Search, null, tint = Color(0xFF8B949E), modifier = Modifier.size(18.dp)) },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Default.Close, null, tint = Color(0xFF8B949E), modifier = Modifier.size(18.dp))
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF4CAF50),
                                unfocusedBorderColor = Color(0xFF30363D),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedContainerColor = Color(0xFF0D1117),
                                unfocusedContainerColor = Color(0xFF0D1117)
                            )
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FarmGuideTab.entries.forEach { tab ->
                            val isSelected = selectedTab == tab.index
                            val badgeCount = when {
                                searchQuery.isBlank() -> null
                                tab == FarmGuideTab.GUIDE -> filteredFaqs.size
                                tab == FarmGuideTab.INGREDIENTS -> filteredIngredients.size
                                tab == FarmGuideTab.FORMULAS -> filteredStages.size
                                else -> null
                            }
                            val tabText = if (badgeCount != null) "${tab.label} ($badgeCount)" else tab.label
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) Color(0xFF1B3A1B) else Color(0xFF21262D),
                                border = BorderStroke(1.dp, if (isSelected) Color(0xFF4CAF50) else Color(0xFF30363D)),
                                modifier = Modifier.clickable { selectedTab = tab.index }
                            ) {
                                Text(
                                    text = tabText,
                                    color = if (isSelected) Color(0xFF81C784) else Color(0xFFC9D1D9),
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = Color(0xFF21262D))

            // Active Tab Content
            Box(modifier = Modifier.fillMaxSize()) {
                when (selectedTab) {
                    FarmGuideTab.GUIDE.index -> AppGuideTabContent(
                        viewModel = viewModel,
                        navController = navController,
                        categories = categories,
                        selectedCategory = selectedCategory,
                        onSelectCategory = { selectedCategory = it },
                        filteredFaqs = filteredFaqs,
                        expandedFaqId = expandedFaqId,
                        onToggleFaq = { id -> expandedFaqId = if (expandedFaqId == id) null else id },
                        onLaunchTour = { showGuidedTour = true },
                        onSwitchTab = { targetTab -> selectedTab = targetTab.index }
                    )

                    FarmGuideTab.FEEDING_KEY.index -> Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        SwineFeedingKeyTab(pigs = activePigs)
                    }

                    FarmGuideTab.INGREDIENTS.index -> GuideIngredientsTabContent(
                        ingredients = filteredIngredients,
                        expandedName = expandedIngredientName,
                        onToggleExpand = { name ->
                            expandedIngredientName = if (expandedIngredientName == name) null else name
                        }
                    )

                    FarmGuideTab.FORMULAS.index -> GuideMixFormulasTabContent(
                        stages = filteredStages,
                        onOpenFormulator = { navController.navigate("feed") }
                    )
                }
            }
        }

        if (showGuidedTour) {
            GuidedTourOverlay(onDismiss = { showGuidedTour = false }, navController = navController)
        }
    }
}

@Composable
private fun AppGuideTabContent(
    viewModel: MainViewModel,
    navController: NavController,
    categories: List<String>,
    selectedCategory: String,
    onSelectCategory: (String) -> Unit,
    filteredFaqs: List<FaqItem>,
    expandedFaqId: String?,
    onToggleFaq: (String) -> Unit,
    onLaunchTour: () -> Unit,
    onSwitchTab: (FarmGuideTab) -> Unit
) {
    val updateInfo by viewModel.appUpdateInfo.collectAsState()
    val context = LocalContext.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Guided Tour + Nutrition Academy Quick Jump Cards
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onLaunchTour() },
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF152417)),
                border = BorderStroke(1.dp, Color(0xFF4CAF50))
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF4CAF50).copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Explore, null, tint = Color(0xFF4CAF50), modifier = Modifier.size(24.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text("Take Interactive Guided Tour", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                        Text("9-step walkthrough covering feeding batches, alerts & sales", color = Color(0xFF81C784), fontSize = 11.5.sp)
                    }
                    Icon(Icons.Default.ChevronRight, null, tint = Color(0xFF4CAF50))
                }
            }
        }

        // Fast shortcuts into Nutrition Education sections
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    Triple(FarmGuideTab.FEEDING_KEY, "Feeding Key", "Kg/day calculator"),
                    Triple(FarmGuideTab.INGREDIENTS, "Ingredients", "Safety & % caps"),
                    Triple(FarmGuideTab.FORMULAS, "Mix Guide", "1,000 kg recipes")
                ).forEach { (tab, title, sub) ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF161B22),
                        border = BorderStroke(1.dp, Color(0xFF30363D)),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onSwitchTab(tab) }
                    ) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(title, color = Color(0xFF81C784), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text(sub, color = Color(0xFF8B949E), fontSize = 10.sp)
                        }
                    }
                }
            }
        }

        // Category Filter Chips
        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                categories.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { onSelectCategory(cat) },
                        label = { Text(cat, fontSize = 11.5.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF1B5E20),
                            selectedLabelColor = Color(0xFF81C784),
                            containerColor = Color(0xFF161B22),
                            labelColor = Color(0xFF8B949E)
                        )
                    )
                }
            }
        }

        item {
            Text(
                "Frequently Asked Questions (${filteredFaqs.size})",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
        }

        if (filteredFaqs.isEmpty()) {
            item {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No FAQ topics match your search.", color = Color(0xFF8B949E), fontSize = 13.sp)
                }
            }
        } else {
            items(filteredFaqs, key = { it.id }) { faq ->
                val isExpanded = expandedFaqId == faq.id
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleFaq(faq.id) },
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, if (isExpanded) Color(0xFF4CAF50) else Color(0xFF30363D))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    if (isExpanded) Icons.AutoMirrored.Filled.Help else Icons.AutoMirrored.Filled.HelpOutline,
                                    null,
                                    tint = Color(0xFF4CAF50),
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
                                    Text(faq.category, color = Color(0xFF81C784), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                    Text(faq.question, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
                                }
                            }
                            Icon(
                                if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                null,
                                tint = Color(0xFF8B949E)
                            )
                        }
                        AnimatedVisibility(visible = isExpanded) {
                            Column(modifier = Modifier.padding(top = 10.dp)) {
                                HorizontalDivider(color = Color(0xFF30363D))
                                Spacer(Modifier.height(10.dp))
                                Text(faq.answer, color = Color(0xFFC9D1D9), fontSize = 12.5.sp, lineHeight = 19.sp)
                                if (faq.actionRoute != null && faq.actionLabel != null) {
                                    Spacer(Modifier.height(12.dp))
                                    Button(
                                        onClick = { navController.navigate(faq.actionRoute) },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1B5E20)),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(faq.actionLabel, color = Color(0xFF81C784), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // App Version & GitHub Auto-Update Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, if (updateInfo.isUpdateAvailable) Color(0xFF00B4D8) else Color(0xFF30363D))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Default.SystemUpdate, null, tint = if (updateInfo.isUpdateAvailable) Color(0xFF00B4D8) else Color(0xFF4CAF50), modifier = Modifier.size(22.dp))
                            Column {
                                Text("App Version & GitHub Releases", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                                Text("Installed Version: ${updateInfo.currentVersion}", color = Color(0xFF8B949E), fontSize = 11.5.sp)
                            }
                        }
                        if (updateInfo.isChecking) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color(0xFF4CAF50), strokeWidth = 2.dp)
                        } else {
                            OutlinedButton(
                                onClick = { viewModel.checkForAppUpdates() },
                                border = BorderStroke(1.dp, Color(0xFF4CAF50)),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("Check Updates", fontSize = 11.sp, color = Color(0xFF4CAF50))
                            }
                        }
                    }

                    if (updateInfo.isUpdateAvailable) {
                        HorizontalDivider(color = Color(0xFF30363D))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("New Update: ${updateInfo.latestVersion}", color = Color(0xFF90E0EF), fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                                Text(updateInfo.releaseNotes.take(80), color = Color(0xFF8B949E), fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = { GitHubUpdateChecker.openUpdateLink(context, updateInfo) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0077B6)),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("Update", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    } else if (!updateInfo.isChecking) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.CheckCircle, null, tint = Color(0xFF4CAF50), modifier = Modifier.size(14.dp))
                            Text("Up to date with the latest GitHub release.", color = Color(0xFF4CAF50), fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideIngredientsTabContent(
    ingredients: List<GuideIngredientInfo>,
    expandedName: String?,
    onToggleExpand: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(vertical = 12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFF132215),
                border = BorderStroke(1.dp, Color(0xFF2E7D32)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = Color(0xFF81C784), modifier = Modifier.size(16.dp))
                    Text(
                        "Tap any ingredient to expand nutrition role, safe %, and toxicity limits. Micro-additives (Premix, Lime, DCP, Salt, Toxin Binder) must always be mixed into a batch and never fed solo.",
                        color = Color(0xFFC9D1D9),
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                }
            }
        }

        if (ingredients.isEmpty()) {
            item {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text("No ingredients match your search.", color = Color(0xFF8B949E), fontSize = 13.sp)
                }
            }
        } else {
            items(ingredients, key = { it.name }) { ing ->
                val isExpanded = expandedName == ing.name
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleExpand(ing.name) },
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isExpanded) Color(0xFF1A2410) else Color(0xFF161B22)
                    ),
                    border = BorderStroke(1.dp, if (isExpanded) ing.accentColor.copy(alpha = 0.55f) else Color(0xFF30363D))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(ing.emoji, fontSize = 24.sp)
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(ing.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        if (ing.isMicroAdditive) {
                                            Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFF2B2214)) {
                                                Text("Additive", color = Color(0xFFFFB74D), fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
                                            }
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Surface(shape = RoundedCornerShape(4.dp), color = ing.accentColor.copy(alpha = 0.15f)) {
                                            Text(ing.role, color = ing.accentColor, fontSize = 10.sp, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                        }
                                        Text(ing.typicalPct, color = Color(0xFF8B949E), fontSize = 10.sp)
                                    }
                                }
                            }
                            Icon(
                                if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = null,
                                tint = Color(0xFF8B949E),
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        AnimatedVisibility(
                            visible = isExpanded,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Column(
                                modifier = Modifier.padding(top = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                HorizontalDivider(color = Color(0xFF30363D))
                                Text(ing.whyItMatters, color = Color(0xFFE6EDF3), fontSize = 12.sp, lineHeight = 17.sp)
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFF132215),
                                    border = BorderStroke(1.dp, ing.accentColor.copy(alpha = 0.3f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text("💡", fontSize = 14.sp)
                                        Text(ing.tip, color = Color(0xFF81C784), fontSize = 11.sp, lineHeight = 15.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideMixFormulasTabContent(
    stages: List<GuideFeedStage>,
    onOpenFormulator: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF101D2E),
                border = BorderStroke(1.dp, Color(0xFF1F4D7A)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("📋", fontSize = 16.sp)
                            Text("How Stage Rations Work", color = Color(0xFF90CAF9), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                        TextButton(
                            onClick = onOpenFormulator,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text("Mix in Formulator ->", color = Color(0xFF4CAF50), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Text(
                        "Protein percentage drops as pigs mature while maize energy rises. Gradual 5-7 day transitions protect gut flora and boost FCR.",
                        color = Color(0xFFC9D1D9),
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                }
            }
        }

        if (stages.isEmpty()) {
            item {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text("No stage recipes match your search.", color = Color(0xFF8B949E), fontSize = 13.sp)
                }
            }
        } else {
            items(stages, key = { it.stage }) { stage ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22)),
                    border = BorderStroke(1.dp, stage.accentColor.copy(alpha = 0.4f))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(stage.emoji, fontSize = 26.sp)
                                Column {
                                    Text(stage.stage, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    Text(stage.ageWeight, color = Color(0xFF8B949E), fontSize = 11.sp)
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Surface(shape = RoundedCornerShape(6.dp), color = stage.bgColor) {
                                    Text(
                                        stage.targetCP,
                                        color = stage.accentColor,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(stage.energyMj, color = Color(0xFF8B949E), fontSize = 10.sp)
                            }
                        }

                        HorizontalDivider(color = Color(0xFF30363D))

                        Text("Per 1,000 kg batch:", color = Color(0xFF8B949E), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        stage.keyIngredients.forEach { (name, note) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    "- $name",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.weight(0.45f)
                                )
                                Text(
                                    note,
                                    color = Color(0xFF8B949E),
                                    fontSize = 11.sp,
                                    modifier = Modifier.weight(0.55f)
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = stage.bgColor,
                            border = BorderStroke(1.dp, stage.accentColor.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = stage.accentColor, modifier = Modifier.size(14.dp))
                                    Text("Possible Substitutions", color = stage.accentColor, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                                stage.substitutions.forEach { sub ->
                                    Text("- $sub", color = Color(0xFFE6EDF3), fontSize = 11.sp, lineHeight = 15.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF211B11),
                border = BorderStroke(1.dp, Color(0xFFFF8A65).copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("⚠️", fontSize = 16.sp)
                        Text("Golden Rules for Feed Efficiency", color = Color(0xFFFFB74D), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    listOf(
                        "Target FCR of 2.5-3.0 kg feed per kg live weight gain",
                        "Provide clean water daily - pigs drink 2-3 L water per 1 kg feed",
                        "Weigh micro-ingredients (Premix, Lime, DCP, Salt, Binder) accurately",
                        "Use mixed batches within ~2 weeks to preserve vitamins",
                        "Transition across stages over 5-7 days to avoid scouring"
                    ).forEach { rule ->
                        Text("- $rule", color = Color(0xFFE6EDF3), fontSize = 11.sp, lineHeight = 15.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun GuidedTourOverlay(onDismiss: () -> Unit, navController: NavController) {
    val tourSteps = remember {
        listOf(
            TourStep(1, "Farm Setup & Pens", "Configure farm name, pens (Farrowing, Weaner, Grower, Finisher), and critical notification alerts in Settings.", Icons.Default.Home, "settings"),
            TourStep(2, "Pig Profiles & Pedigree", "Register pigs with photos, ear tags, breed, sex, and Sow/Boar lineage.", Icons.Default.Pets, "pigs"),
            TourStep(3, "Weight Gain & Auto Promotion", "Log periodic weights so PHMS computes Average Daily Gain (ADG) and promotes growth stages automatically.", Icons.Default.FitnessCenter, "pigs"),
            TourStep(4, "Breeding & Farrowing Countdown", "Log servicing and heats; PHMS tracks 114-day gestation and pops up critical status-bar alerts <= 2 days before farrowing.", Icons.Default.Favorite, "breeding"),
            TourStep(5, "Health & Drug Withdrawals", "Record vaccinations, treatments, and withdrawal days for single pigs or herd groups with automatic sale blocking.", Icons.Default.LocalHospital, "health"),
            TourStep(6, "Mixed Batches & Auto-Feeding", "Formulate custom batches, add post-mix additives ('+ Additive'), adjust kg balances, and let Auto-Feeding deduct daily rations accurately.", Icons.Default.Grass, "feed"),
            TourStep(7, "Market Sales & Buyer Directory", "Record pig sales with buyer contact details and logged weights to track exact revenue.", Icons.Default.ShoppingCart, "market"),
            TourStep(8, "Financial P&L & Analytics", "Inspect per-pig FCR/ADG performance and 30-day revenue vs. real deducted feed/health costs.", Icons.Default.BarChart, "reports"),
            TourStep(9, "Alerts, Notifications & Academy", "Stay ahead of farrowings, low feed batches (<= 2 days left), and revisit Farm Guide & Academy anytime.", Icons.Default.Notifications, "alerts")
        )
    }

    var currentStepIndex by remember { mutableIntStateOf(0) }
    val step = tourSteps[currentStepIndex]

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier.size(40.dp).clip(CircleShape).background(Color(0xFF1B5E20)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(step.icon, contentDescription = null, tint = Color(0xFF4CAF50), modifier = Modifier.size(22.dp))
                }
                Column {
                    Text("Step ${step.stepNumber} of ${tourSteps.size}", color = Color(0xFF4CAF50), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(step.title, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 15.5.sp)
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(step.description, color = Color(0xFFC9D1D9), fontSize = 13.5.sp, lineHeight = 20.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    tourSteps.indices.forEach { i ->
                        Box(
                            modifier = Modifier
                                .height(6.dp)
                                .weight(1f)
                                .clip(CircleShape)
                                .background(if (i == currentStepIndex) Color(0xFF4CAF50) else Color(0xFF30363D))
                        )
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (currentStepIndex < tourSteps.size - 1) {
                    Button(
                        onClick = { currentStepIndex++ },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4CAF50))
                    ) {
                        Text("Next Step >", fontSize = 12.sp)
                    }
                } else {
                    Button(
                        onClick = {
                            onDismiss()
                            navController.navigate("dashboard") { launchSingleTop = true }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4CAF50))
                    ) {
                        Text("Finish Tour", fontSize = 12.sp)
                    }
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    navController.navigate(step.route)
                }
            ) {
                Text("Open Module", color = Color(0xFF81C784), fontSize = 12.sp)
            }
        }
    )
}
