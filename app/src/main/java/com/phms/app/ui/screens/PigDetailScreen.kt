package com.phms.app.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import com.phms.app.domain.calculator.FeedCalculator
import com.phms.app.domain.engine.SwineFeedingKey
import com.phms.app.domain.engine.VaccinationEngine
import com.phms.app.domain.engine.VaccineStatus
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.foundation.Canvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.phms.app.data.local.entity.*
import com.phms.app.ui.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PigDetailScreen(pigId: Long, viewModel: MainViewModel, navController: NavController) {
    LaunchedEffect(pigId) { viewModel.selectPig(pigId) }

    val pig by viewModel.selectedPig.collectAsState()
    val weights by viewModel.selectedPigWeights.collectAsState()
    val healthEvents by viewModel.selectedPigHealth.collectAsState()
    val stageHistory by viewModel.selectedPigStageHistory.collectAsState()
    val stages by viewModel.stages.collectAsState()
    val pens by viewModel.pens.collectAsState()
    val allPigs by viewModel.activePigs.collectAsState()
    val allHealthEvents by viewModel.allHealthEvents.collectAsState()
    val activePregnancies by viewModel.activePregnancies.collectAsState()
    val feedingLogs by viewModel.feedingLogs.collectAsState()
    val mixedBatches by viewModel.mixedBatches.collectAsState()
    val feedIngredients by viewModel.feedIngredients.collectAsState()
    val isWithdrawalActive by viewModel.isWithdrawalActive.collectAsState()
    var selectedTab by remember { mutableIntStateOf(0) }
    var showFullScreenPhoto by remember { mutableStateOf(false) }
    var quickVaccinePrefill by remember { mutableStateOf<HealthEventPrefill?>(null) }
    val tabs = listOf("Overview", "Health", "Stage History", "Weights")

    if (pig == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Color(0xFF4CAF50))
        }
        return
    }
    val p = pig!!
    val ageMs = System.currentTimeMillis() - p.birth_date
    val ageDays = TimeUnit.MILLISECONDS.toDays(ageMs).coerceAtLeast(0)
    val ageWeeks = (ageDays / 7).coerceAtLeast(0)
    val ageDisplay = when {
        ageDays < 14 -> "${ageDays}d old"
        ageWeeks < 16 -> "${ageWeeks}wk old"
        else -> "${String.format("%.1f", ageWeeks / 4.33)}mo old"
    }
    val latestWeight = weights.firstOrNull()?.weight_kg
    val exactAgeDays = (ageMs / 86_400_000.0).coerceAtLeast(1.0)
    val pigAdg = remember(weights, exactAgeDays) {
        if (weights.size >= 2) {
            val latest = weights.first().weight_kg
            val earliest = weights.last().weight_kg
            val days = ((weights.first().date - weights.last().date) / 86_400_000.0).coerceAtLeast(1.0)
            (latest - earliest).coerceAtLeast(0.0) / days
        } else if (weights.isNotEmpty()) {
            (weights.first().weight_kg - 1.5).coerceAtLeast(0.0) / exactAgeDays
        } else 0.0
    }
    val pigFcr = remember(weights, feedingLogs, stages, p.id, p.pen_id, p.current_stage_id, p.birth_date) {
        val gainKg = when {
            weights.size >= 2 -> (weights.first().weight_kg - weights.last().weight_kg).coerceAtLeast(0.0)
            weights.isNotEmpty() -> (weights.first().weight_kg - 1.5).coerceAtLeast(0.0)
            else -> 0.0
        }
        val feedConsumedKg = feedingLogs.sumOf { log ->
            FeedCalculator.attributeFeedKgToPig(p, log, stages, lifetimeStages = true)
        }
        if (gainKg > 0.0 && feedConsumedKg > 0.0) feedConsumedKg / gainKg else 0.0
    }
    val currentStage = stages.find { it.id == p.current_stage_id }
    val currentPen = pens.find { it.id == p.pen_id }
    val dateFormat = remember { SimpleDateFormat("d MMM yyyy", Locale.getDefault()) }
    val pigPreg = remember(activePregnancies, p.id) {
        activePregnancies.filter { it.sow_id == p.id && it.status == "Active" }.minByOrNull { it.expected_farrowing_date }
    }
    val herdLegacyEvents = remember(allHealthEvents) {
        allHealthEvents.filter { it.pig_id == null && it.target_scope == "Herd" }
    }
    val pigVaccineEvals = remember(p, pigPreg, healthEvents, herdLegacyEvents) {
        VaccinationEngine.evaluatePig(p, pigPreg, healthEvents + herdLegacyEvents)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Pig #${p.tag_number}", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Default.ArrowBack, null, tint = Color.White)
                    }
                },
                actions = {
                    IconButton(onClick = { navController.navigate("add_edit_pig/${p.id}") }) {
                        Icon(Icons.Default.Edit, null, tint = Color(0xFF4CAF50))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            // ---- HERO CARD ----
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color(0xFF1B5E20), Color(0xFF0D1117))
                            )
                        )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Photo or tag avatar
                        Box(
                            modifier = Modifier
                                .size(90.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .border(2.dp, Color(0xFF4CAF50), CircleShape)
                                .clickable { if (!p.photo_path.isNullOrBlank()) showFullScreenPhoto = true },
                            contentAlignment = Alignment.Center
                        ) {
                            if (!p.photo_path.isNullOrBlank()) {
                                val imgModel = remember(p.photo_path) {
                                    if (p.photo_path!!.startsWith("content:") || p.photo_path!!.startsWith("file:"))
                                        Uri.parse(p.photo_path)
                                    else
                                        java.io.File(p.photo_path!!)
                                }
                                AsyncImage(
                                    model = imgModel,
                                    contentDescription = "Pig photo",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Default.Pets, contentDescription = null, tint = Color(0xFF4CAF50), modifier = Modifier.size(36.dp))
                                    Text(
                                        p.tag_number,
                                        color = Color(0xFF4CAF50),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusBadge(p.status)
                            if (isWithdrawalActive) WithdrawalBadge()
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(p.breed, color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text("${if (p.sex == "M") "Boar" else "Sow"} • $ageDisplay", color = Color(0xFF8B949E), fontSize = 13.sp)
                    }
                }
            }

            // ---- QUICK STATS (Weight, ADG, FCR, Pen) ----
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StatCard("Weight", if (latestWeight != null) "${latestWeight}kg" else "–", Icons.Default.Scale, Modifier.weight(1f))
                    StatCard("Indiv. ADG", if (pigAdg > 0.0) "${String.format("%.2f", pigAdg)}kg/d" else "–", Icons.Default.Speed, Modifier.weight(1f))
                    StatCard("Indiv. FCR", if (pigFcr > 0.0) String.format("%.2f", pigFcr) else "–", Icons.Default.Grass, Modifier.weight(1f))
                    StatCard("Pen", currentPen?.name ?: "–", Icons.Default.Home, Modifier.weight(1f))
                }
            }

            // ---- TABS ----
            item {
                ScrollableTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = Color(0xFF4CAF50),
                    edgePadding = 8.dp,
                    indicator = { tabPositions ->
                        if (selectedTab < tabPositions.size) {
                            TabRowDefaults.SecondaryIndicator(
                                Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                                color = Color(0xFF4CAF50)
                            )
                        }
                    }
                ) {
                    tabs.forEachIndexed { index, title ->
                        Tab(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            text = {
                                Text(
                                    title,
                                    fontSize = 13.sp,
                                    color = if (selectedTab == index) Color(0xFF4CAF50) else Color(0xFF8B949E)
                                )
                            }
                        )
                    }
                }
            }

            // ---- TAB CONTENT ----
            when (selectedTab) {
        0 -> { // Overview
            if (isWithdrawalActive) {
                item {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF3E1A1A),
                        border = BorderStroke(1.dp, Color(0xFFE53935)),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Warning, null, tint = Color(0xFFFF5252), modifier = Modifier.size(20.dp))
                            Column {
                                Text("Active Medication Withdrawal", color = Color(0xFFFF8A80), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text("This pig is undergoing medication withdrawal. Do NOT slaughter or sell for meat until cleared.", color = Color(0xFFFFCDD2), fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
            item {
                OverviewTab(
                    pig = p,
                    allPigs = allPigs,
                    currentStage = currentStage,
                    currentPen = currentPen,
                    dateFormat = dateFormat,
                    latestWeight = latestWeight,
                    ageWeeks = ageWeeks
                )
            }
        }
                1 -> { // Health
                    if (isWithdrawalActive) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFF3E1A1A),
                                border = BorderStroke(1.dp, Color(0xFFE53935)),
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                            ) {
                                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Default.Warning, null, tint = Color(0xFFFF5252), modifier = Modifier.size(20.dp))
                                    Column {
                                        Text("Active Medication Withdrawal", color = Color(0xFFFF8A80), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        Text("Strict withdrawal period in effect. Meat is NOT certified safe for slaughter.", color = Color(0xFFFFCDD2), fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }

                    if (pigVaccineEvals.isNotEmpty()) {
                        item {
                            val doneCount = pigVaccineEvals.count { it.status == VaccineStatus.COMPLETED }
                            Card(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, Color(0xFF2E7D32))
                            ) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Icon(Icons.Default.Vaccines, null, tint = Color(0xFF4CAF50), modifier = Modifier.size(18.dp))
                                            Text("Recommended Vaccines", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        }
                                        Text(
                                            "$doneCount/${pigVaccineEvals.size} up to date",
                                            color = Color(0xFF4CAF50),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    pigVaccineEvals.forEach { ev ->
                                        val sColor = vaccineStatusColor(ev.status)
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = sColor.copy(alpha = 0.08f),
                                            border = BorderStroke(1.dp, sColor.copy(alpha = 0.4f)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(Modifier.weight(1f)) {
                                                    Text(ev.protocol.shortName, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                                    Text(ev.statusDetail, color = sColor, fontSize = 10.5.sp)
                                                    ev.lastEvent?.let { le ->
                                                        Text("Last: ${dateFormat.format(Date(le.date))}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                                                    }
                                                }
                                                if (ev.status != VaccineStatus.COMPLETED) {
                                                    TextButton(
                                                        onClick = {
                                                            quickVaccinePrefill = HealthEventPrefill(
                                                                targetScope = "Single Pig",
                                                                targetPigId = p.id,
                                                                targetPigIds = listOf(p.id),
                                                                eventType = ev.protocol.eventType,
                                                                diseaseName = ev.protocol.diseaseName,
                                                                product = ev.protocol.name,
                                                                dosage = ev.protocol.standardDosage,
                                                                route = ev.protocol.route,
                                                                withdrawalDays = ev.protocol.defaultWithdrawalDays,
                                                                repeatIntervalDays = ev.protocol.repeatIntervalDays,
                                                                notes = ev.protocol.timingDescription
                                                            )
                                                        },
                                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                                    ) {
                                                        Text("Log", color = Color(0xFF4CAF50), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                                    }
                                                } else {
                                                    Icon(Icons.Default.CheckCircle, null, tint = Color(0xFF4CAF50), modifier = Modifier.size(18.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (healthEvents.isEmpty()) {
                        item { EmptyTab("No health events recorded") }
                    } else {
                        items(healthEvents) { event ->
                            HealthEventRow(event, dateFormat)
                        }
                    }
                }
                2 -> { // Stage History
                    val stageMap = stages.associateBy { it.id }
                    if (stageHistory.isEmpty()) {
                        item { EmptyTab("No stage promotions yet") }
                    } else {
                        items(stageHistory) { history ->
                            StageHistoryRow(history, stageMap, dateFormat)
                        }
                    }
                }
                3 -> { // Weights
                    if (weights.isEmpty()) {
                        item { EmptyTab("No weight records yet") }
                    } else {
                        // ── GROWTH CHART ────────────────────────────────────
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, Color(0xFF2E7D32))
                            ) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("Growth Chart", color = Color(0xFF81C784), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Box(Modifier.size(10.dp, 3.dp).background(Color(0xFF4CAF50)))
                                                Text("Actual", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 9.sp)
                                            }
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Box(Modifier.size(10.dp, 3.dp).background(Color(0xFFFFB74D)))
                                                Text("Target", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 9.sp)
                                            }
                                        }
                                    }
                                    val sorted = weights.sortedBy { it.date }
                                    val tgtMap = mapOf(0 to 1.4, 2 to 3.0, 4 to 6.0, 8 to 15.0, 12 to 30.0, 16 to 50.0, 20 to 70.0, 24 to 90.0, 28 to 110.0)
                                    fun expKg(aw: Double): Double {
                                        val ks = tgtMap.keys.sorted(); val lo = ks.lastOrNull { it <= aw } ?: return tgtMap.values.first()
                                        val hi = ks.firstOrNull { it > aw } ?: return tgtMap[lo]!!
                                        return tgtMap[lo]!! + ((aw - lo) / (hi - lo)) * (tgtMap[hi]!! - tgtMap[lo]!!)
                                    }
                                    val minW = sorted.minOf { it.weight_kg }.toFloat().coerceAtMost(1.4f)
                                    val maxW = sorted.maxOf { it.weight_kg }.toFloat().coerceAtLeast(10f)
                                    val range = (maxW - minW).coerceAtLeast(1f)
                                    Canvas(modifier = Modifier.fillMaxWidth().height(160.dp).padding(bottom = 4.dp)) {
                                        val w = size.width; val h = size.height
                                        val padL = 40f; val padR = 16f; val padT = 8f; val padB = 24f
                                        val chartW = w - padL - padR; val chartH = h - padT - padB
                                        listOf(0f, 0.25f, 0.5f, 0.75f, 1f).forEach { frac ->
                                            drawLine(Color(0xFF21262D), androidx.compose.ui.geometry.Offset(padL, padT + chartH * (1f - frac)), androidx.compose.ui.geometry.Offset(w - padR, padT + chartH * (1f - frac)), 1f)
                                        }
                                        if (sorted.size >= 2) {
                                            val tPath = Path()
                                            sorted.forEachIndexed { i, rec ->
                                                val ageW = (rec.date - p.birth_date) / (7.0 * 24 * 60 * 60 * 1000)
                                                val tgt = expKg(ageW).toFloat().coerceIn(minW, maxW + range)
                                                val x = padL + (i.toFloat() / (sorted.size - 1).toFloat()) * chartW
                                                val y = padT + chartH * (1f - ((tgt - minW) / range))
                                                if (i == 0) tPath.moveTo(x, y) else tPath.lineTo(x, y)
                                            }
                                            drawPath(tPath, Color(0xFFFFB74D), style = Stroke(2f, cap = StrokeCap.Round,
                                                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(12f, 8f))))
                                            val path = Path()
                                            sorted.forEachIndexed { i, rec ->
                                                val x = padL + (i.toFloat() / (sorted.size - 1).toFloat()) * chartW
                                                val y = padT + chartH * (1f - ((rec.weight_kg.toFloat() - minW) / range))
                                                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                            }
                                            drawPath(path, Color(0xFF4CAF50), style = Stroke(3f, cap = StrokeCap.Round))
                                        }
                                        sorted.forEachIndexed { i, rec ->
                                            val x = padL + (if (sorted.size > 1) i.toFloat() / (sorted.size - 1).toFloat() else 0.5f) * chartW
                                            val y = padT + chartH * (1f - ((rec.weight_kg.toFloat() - minW) / range))
                                            drawCircle(Color(0xFF81C784), 6f, androidx.compose.ui.geometry.Offset(x, y))
                                            drawCircle(Color(0xFF0D1117), 3f, androidx.compose.ui.geometry.Offset(x, y))
                                        }
                                    }
                                    val latestAgeW = (sorted.last().date - p.birth_date) / (7.0 * 24 * 60 * 60 * 1000)
                                    val vsTarget = sorted.last().weight_kg - expKg(latestAgeW)
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text("${String.format("%.1f", sorted.first().weight_kg)} kg", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            Text("Start", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                                        }
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            val gainKg = sorted.last().weight_kg - sorted.first().weight_kg
                                            Text("${if (gainKg >= 0) "+" else ""}${String.format("%.1f", gainKg)} kg", color = if (gainKg >= 0) Color(0xFF81C784) else Color(0xFFE57373), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            Text("Total Gain", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                                        }
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text("${String.format("%.1f", sorted.last().weight_kg)} kg", color = Color(0xFF4CAF50), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            Text("Latest", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                                        }
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text("${if (vsTarget >= 0) "+" else ""}${String.format("%.1f", vsTarget)} kg", color = if (vsTarget >= 0) Color(0xFF4CAF50) else Color(0xFFFFB74D), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            Text("vs Target", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                                        }
                                    }

                                    val targetWeight = 90.0
                                    val curWeight = latestWeight ?: 0.0
                                    val remKg = (targetWeight - curWeight).coerceAtLeast(0.0)
                                    val effectiveAdg = if (pigAdg > 0.05) pigAdg else 0.50
                                    val daysToMarket = (remKg / effectiveAdg).toInt()
                                    val estMarketDate = System.currentTimeMillis() + daysToMarket * 86400000L
                                    val projFcr = if (pigFcr > 0.0) pigFcr else 2.8
                                    val estFeedRemainingKg = remKg * projFcr
                                    val feedUnitCost = availableUnitCostEstimate(mixedBatches, feedIngredients)
                                    val estFinishingCost = estFeedRemainingKg * feedUnitCost

                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xFF131D24),
                                        border = BorderStroke(1.dp, Color(0xFF1B3A4B)),
                                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
                                    ) {
                                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Icon(Icons.Default.TrendingUp, null, tint = Color(0xFF90E0EF), modifier = Modifier.size(14.dp))
                                                Text("Slaughter Target & Finishing Predictor", color = Color(0xFF90E0EF), fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                                            }
                                            if (curWeight >= targetWeight) {
                                                Text("Market Ready! Weight is at or above 90 kg target.", color = Color(0xFF81C784), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                            } else {
                                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                    Text("Target Slaughter Weight:", color = Color(0xFF8B949E), fontSize = 11.sp)
                                                    Text("90.0 kg (${String.format(java.util.Locale.US, "%.1f", remKg)} kg to go)", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
                                                }
                                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                    Text("Projected Market Date:", color = Color(0xFF8B949E), fontSize = 11.sp)
                                                    Text("~${daysToMarket} days (${dateFormat.format(java.util.Date(estMarketDate))})", color = Color(0xFFFFB74D), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                                }
                                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                    Text("Est. Feed Needed (FCR ${String.format(java.util.Locale.US, "%.2f", projFcr)}${if (pigFcr <= 0.0) " est." else ""}):", color = Color(0xFF8B949E), fontSize = 11.sp)
                                                    Text("${String.format(java.util.Locale.US, "%.1f", estFeedRemainingKg)} kg (~KSh ${estFinishingCost.toInt()})", color = Color(0xFF81C784), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        // ── WEIGHT LOG LIST ──────────────────────────────────
                        item {
                            Column(Modifier.padding(horizontal = 16.dp).padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Weight History", color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                weights.forEachIndexed { i, w ->
                                    WeightRow(w, prev = weights.getOrNull(i + 1), dateFormat = dateFormat)
                                }
                            }
                        }
                    }
                }
            }

            // ---- ACTION BUTTONS ----
            item {
                Spacer(Modifier.height(16.dp))
                ActionButtonsRow(
                    pig = p,
                    viewModel = viewModel,
                    navController = navController,
                    stages = stages,
                    pens = pens,
                    allPigs = allPigs,
                    onTabSelected = { selectedTab = it }
                )
            }
        }

        if (showFullScreenPhoto && !p.photo_path.isNullOrBlank()) {
            val imgModel = remember(p.photo_path) {
                if (p.photo_path!!.startsWith("content:") || p.photo_path!!.startsWith("file:"))
                    Uri.parse(p.photo_path)
                else
                    java.io.File(p.photo_path!!)
            }
            androidx.compose.ui.window.Dialog(
                onDismissRequest = { showFullScreenPhoto = false },
                properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.95f))
                        .clickable { showFullScreenPhoto = false }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 24.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Tag #${p.tag_number} • Full Photo",
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(onClick = { showFullScreenPhoto = false }) {
                                Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            AsyncImage(
                                model = imgModel,
                                contentDescription = "Full Screen Pig Photo",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .wrapContentHeight()
                                    .clip(RoundedCornerShape(12.dp)),
                                contentScale = ContentScale.Fit
                            )
                        }

                        Text(
                            "Tap anywhere to close",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(bottom = 16.dp)
                        )
                    }
                }
            }
        }
    }

    quickVaccinePrefill?.let { prefill ->
        val context = LocalContext.current
        LogHealthEventDialog(
            activePigs = allPigs,
            prefill = prefill,
            title = "Log Vaccine — Pig #${p.tag_number}",
            onDismiss = { quickVaccinePrefill = null },
            onSubmit = { submission ->
                viewModel.logGroupHealthEvent(
                    targetScope = submission.targetScope,
                    targetPigId = submission.effectivePigId,
                    targetCategory = submission.targetCategory,
                    type = submission.eventType,
                    product = submission.product,
                    dosage = submission.dosage,
                    cost = submission.cost,
                    vetName = submission.vetName,
                    notes = submission.notes,
                    withdrawalDays = submission.withdrawalDays,
                    diseaseName = submission.diseaseName,
                    ageWeeks = submission.ageWeeks ?: ageWeeks.toInt().coerceAtLeast(1),
                    weightKg = submission.weightKg,
                    repeatIntervalDays = submission.repeatIntervalDays,
                    route = submission.route,
                    targetPigIds = submission.targetPigIds
                )
                quickVaccinePrefill = null
                Toast.makeText(context, "Vaccination logged for Pig #${p.tag_number}", Toast.LENGTH_SHORT).show()
            }
        )
    }
}

@Composable
fun OverviewTab(
    pig: PigEntity,
    allPigs: List<PigEntity>,
    currentStage: GrowthStageEntity?,
    currentPen: PenEntity?,
    dateFormat: SimpleDateFormat,
    latestWeight: Double?,
    ageWeeks: Long
) {
    val feedRec = remember(latestWeight, ageWeeks, pig.current_stage_id, pig.sex) {
        val stageHint = currentStage?.name ?: if (pig.sex == "M") "Boar" else "Sow"
        SwineFeedingKey.getRecommendation(
            weightKg = latestWeight,
            ageWeeks = ageWeeks.toInt(),
            categoryName = stageHint
        )
    }
    var showFeedingKeyDialog by remember { mutableStateOf(false) }

    val damPig = allPigs.find { it.id == pig.dam_id }
    val sirePig = allPigs.find { it.id == pig.sire_id }
    val offsprings = allPigs.filter { it.dam_id == pig.id || it.sire_id == pig.id }

    Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Daily Feed Recommendation Card with Feeding Key
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, Color(0xFF2E7D32))
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF2E7D32).copy(alpha = 0.3f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Grass, contentDescription = null, tint = Color(0xFF81C784), modifier = Modifier.size(26.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Daily Feed Ration (${feedRec.stageName})", color = Color(0xFF81C784), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text("${feedRec.dailyFeedRationKg} kg/day", color = Color(0xFF4CAF50), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(feedRec.feedType, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text(feedRec.dailyFeedRange, color = Color(0xFFA5D6A7), fontSize = 11.sp)
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Protein Required:", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                            Text(feedRec.crudeProtein, color = MaterialTheme.colorScheme.onSurface, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Feeding Schedule:", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                            Text(feedRec.dailyMeals, color = MaterialTheme.colorScheme.onSurface, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Water Required:", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                            Text(feedRec.waterReqLiters, color = Color(0xFF81C784), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }

                OutlinedButton(
                    onClick = { showFeedingKeyDialog = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, Color(0xFF4CAF50))
                ) {
                    Icon(Icons.Default.MenuBook, contentDescription = null, tint = Color(0xFF4CAF50), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("View Full Swine Feeding Key Table", color = Color(0xFF4CAF50), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        InfoSection("Farm Details") {
            InfoRow("Tag Number", pig.tag_number)
            InfoRow("Breed", pig.breed)
            InfoRow("Sex", if (pig.sex == "M") "Boar (Male)" else "Sow (Female)")
            InfoRow("Source", pig.source)
            InfoRow("Status", pig.status)
        }

        InfoSection("Parentage & Lineage") {
            InfoRow("Mother Sow (Dam)", if (damPig != null) "Sow #${damPig.tag_number} (${damPig.breed})" else "Unknown / Unlinked")
            InfoRow("Father Boar (Sire)", if (sirePig != null) "Boar #${sirePig.tag_number} (${sirePig.breed})" else "Unknown / Unlinked")
        }

        if (offsprings.isNotEmpty()) {
            InfoSection("Recorded Offspring (${offsprings.size})") {
                offsprings.forEach { off ->
                    InfoRow("Offspring #${off.tag_number}", "${off.breed} • ${if (off.sex == "M") "Boar" else "Sow"}")
                }
            }
        }

        if (pig.source.equals("Purchased", true)) {
            InfoSection("Purchase & Origin Details") {
                InfoRow("Origin Farm", pig.origin_farm ?: "Unknown Farm")
                InfoRow("Seller Contact", pig.seller_contact ?: "Not specified")
                InfoRow("Purchase Price", if (pig.purchase_price != null) "KSh ${pig.purchase_price.toInt()}" else "Not specified")
                InfoRow("Transport Cost", if (pig.transport_cost != null) "KSh ${pig.transport_cost.toInt()}" else "KSh 0")
            }
        }

        InfoSection("Growth & Stage") {
            InfoRow("Birth Date", dateFormat.format(Date(pig.birth_date)))
            val ageDaysLocal = ageWeeks * 7
            val ageDisplayLocal = when {
                ageDaysLocal < 14 -> "${ageDaysLocal}d old"
                ageWeeks < 16 -> "${ageWeeks}wk old"
                else -> "${String.format("%.1f", ageWeeks / 4.33)}mo old"
            }
            InfoRow("Age", ageDisplayLocal)
            InfoRow("Current Stage", currentStage?.name ?: "–")
            InfoRow("Latest Weight", if (latestWeight != null) "${latestWeight} kg" else "Not recorded")
        }
        InfoSection("Location") {
            InfoRow("Current Pen", currentPen?.name ?: "Not assigned")
        }
        if (!pig.notes.isNullOrBlank()) {
            InfoSection("Notes") {
                Text(pig.notes, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp, modifier = Modifier.padding(8.dp))
            }
        }
    }

    if (showFeedingKeyDialog) {
        AlertDialog(
            onDismissRequest = { showFeedingKeyDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.MenuBook, contentDescription = null, tint = Color(0xFF4CAF50))
                    Text("Swine Feeding Key & Guide", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Veterinary daily feed allowances by weight, age, and breeding category:",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp
                    )
                    SwineFeedingKey.table.forEach { item ->
                        val isCurrentMatch = item.stageName.equals(currentStage?.name, true) ||
                            (pig.sex == "M" && item.category.contains("Boar")) ||
                            (pig.sex == "F" && (item.category.contains("Sow") || item.category.contains("Gilt")))
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isCurrentMatch) Color(0xFF1B3A1B) else Color(0xFF0D1117)
                            ),
                            border = BorderStroke(1.dp, if (isCurrentMatch) Color(0xFF4CAF50) else Color(0xFF30363D))
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(item.category, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFF2E7D32)) {
                                        Text("${item.dailyFeedRationKg} kg/day", color = MaterialTheme.colorScheme.onSurface, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                    }
                                }
                                Text("Weight: ${item.weightRange} • Age: ${item.ageRange}", color = Color(0xFF81C784), fontSize = 11.sp)
                                Text("Feed: ${item.feedType} (${item.crudeProtein})", color = MaterialTheme.colorScheme.onSurface, fontSize = 11.sp)
                                Text("Schedule: ${item.dailyMeals} • Water: ${item.waterReqLiters}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                                Text(item.managementGuide, color = Color(0xFFA5D6A7), fontSize = 10.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showFeedingKeyDialog = false }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4CAF50))) {
                    Text("Close")
                }
            }
        )
    }
}


@Composable
fun InfoSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, color = Color(0xFF4CAF50), fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        Text(value, color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun HealthEventRow(
    event: HealthEventEntity,
    dateFormat: SimpleDateFormat,
    modifier: Modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 4.dp),
    pigTagLabel: String? = null
) {
    var expanded by remember { mutableStateOf(false) }
    val hasExpandableNotes = !event.notes.isNullOrBlank() || event.vet_name.isNotBlank() || !event.disease_name.isNullOrBlank()
    val summaryProduct = buildString {
        append(event.product)
        if (event.dosage.isNotBlank()) append(" (${event.dosage})")
    }
    val metaLine = buildList {
        if (event.age_weeks != null) add("${event.age_weeks}w")
        if (event.weight_kg != null) add("${event.weight_kg} kg")
        val d = event.disease_name?.trim()
        if (!d.isNullOrBlank()) add(d)
    }.joinToString(" • ")

    Card(
        modifier = modifier.then(
            if (hasExpandableNotes) Modifier.clickable { expanded = !expanded } else Modifier
        ),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF1B5E20)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    when (event.type) {
                        "Vaccination" -> Icons.Default.HealthAndSafety
                        "Deworming" -> Icons.Default.Science
                        else -> Icons.Default.MedicalServices
                    },
                    contentDescription = null,
                    tint = Color(0xFF4CAF50),
                    modifier = Modifier.size(18.dp)
                )
            }

            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                // Row 1: Type + Pig tag | Date
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            event.type,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                        if (!pigTagLabel.isNullOrBlank()) {
                            Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFF1A2B3E)) {
                                Text(
                                    pigTagLabel,
                                    color = Color(0xFF90CAF9),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                    Text(
                        dateFormat.format(Date(event.date)),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.5.sp
                    )
                }

                // Row 2: Product (dosage) | Cost
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        summaryProduct,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        maxLines = if (expanded) 3 else 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (event.cost > 0) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "KSh ${event.cost.toInt()}",
                            color = Color(0xFF81C784),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // Row 3: Compact metadata | Status pills (WD / Repeat)
                if (metaLine.isNotBlank() || event.withdrawal_days > 0 || event.repeat_interval_days > 0) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            metaLine,
                            color = Color(0xFF8B949E),
                            fontSize = 10.5.sp,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (event.withdrawal_days > 0 || event.repeat_interval_days > 0) {
                            Spacer(Modifier.width(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (event.withdrawal_days > 0) {
                                    Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFF7B1F1F)) {
                                        Text(
                                            "${event.withdrawal_days}d WD",
                                            color = Color(0xFFFF5252),
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                                if (event.repeat_interval_days > 0) {
                                    Surface(shape = RoundedCornerShape(4.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                                        Text(
                                            "\uD83D\uDD01 ${event.repeat_interval_days}d",
                                            color = Color(0xFF4CAF50),
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (expanded) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(top = 4.dp))
                    val routeVet = listOfNotNull(
                        event.route.takeIf { it.isNotBlank() }?.let { "Route: $it" },
                        event.vet_name.takeIf { it.isNotBlank() }?.let { "By: $it" }
                    ).joinToString(" • ")
                    if (routeVet.isNotBlank()) {
                        Text(routeVet, color = Color(0xFF90CAF9), fontSize = 11.sp)
                    }
                    if (!event.notes.isNullOrBlank()) {
                        Text("Notes: ${event.notes}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun StageHistoryRow(history: PigStageHistoryEntity, stageMap: Map<Long, GrowthStageEntity>, dateFormat: SimpleDateFormat) {
    val from = stageMap[history.old_stage_id]?.name ?: "?"
    val to = stageMap[history.new_stage_id]?.name ?: "?"
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.TrendingUp, null, tint = Color(0xFF4CAF50), modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("$from > $to", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text("${history.weight_at_promotion}kg • ${history.age_at_promotion_weeks}w old", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                Text(dateFormat.format(Date(history.promotion_date)), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
            }
        }
    }
}

@Composable
fun WeightRow(record: WeightRecordEntity, prev: WeightRecordEntity?, dateFormat: SimpleDateFormat) {
    val gain = prev?.let { record.weight_kg - it.weight_kg }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(dateFormat.format(Date(record.date)), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("${record.weight_kg} kg", color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            if (gain != null) {
                val gainColor = if (gain >= 0) Color(0xFF4CAF50) else Color(0xFFFF5252)
                val sign = if (gain >= 0) "+" else ""
                Text("${sign}${String.format("%.1f", gain)}kg", color = gainColor, fontSize = 11.sp)
            }
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
fun StatCard(label: String, value: String, icon: ImageVector, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, null, tint = Color(0xFF4CAF50), modifier = Modifier.size(20.dp))
            Text(value, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 14.sp, textAlign = TextAlign.Center)
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun StatusBadge(status: String) {
    val (bg, fg) = when (status) {
        "Active" -> Pair(Color(0xFF1B5E20), Color(0xFF4CAF50))
        "Sold" -> Pair(Color(0xFF0D47A1), Color(0xFF42A5F5))
        "Dead" -> Pair(Color(0xFF4A0000), Color(0xFFFF5252))
        else -> Pair(Color(0xFF21262D), Color(0xFF8B949E))
    }
    Surface(shape = RoundedCornerShape(20.dp), color = bg) {
        Text(status, color = fg, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
    }
}

@Composable
fun WithdrawalBadge() {
    Surface(shape = RoundedCornerShape(20.dp), color = Color(0xFF7B1F1F)) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(Icons.Default.Block, null, tint = Color(0xFFFF5252), modifier = Modifier.size(12.dp))
            Text("Withdrawal Active", color = Color(0xFFFF5252), fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun EmptyTab(message: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(40.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp, textAlign = TextAlign.Center)
    }
}

@Composable
fun ActionButtonsRow(
    pig: PigEntity,
    viewModel: MainViewModel,
    navController: NavController,
    stages: List<GrowthStageEntity>,
    pens: List<PenEntity>,
    allPigs: List<PigEntity>,
    onTabSelected: (Int) -> Unit = {}
) {
    val context = LocalContext.current
    var showLogWeightDialog by remember { mutableStateOf(false) }
    var showLogHealthDialog by remember { mutableStateOf(false) }
    var showStatusDialog by remember { mutableStateOf(false) }
    var showPromoteDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { showLogWeightDialog = true },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1B5E20))
            ) {
                Icon(Icons.Default.Scale, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Log Weight", fontSize = 13.sp)
            }
            Button(
                onClick = { showLogHealthDialog = true },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7B1F1F))
            ) {
                Icon(Icons.Default.MedicalServices, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Log Health", fontSize = 13.sp)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { showPromoteDialog = true },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0D47A1))
            ) {
                Icon(Icons.Default.TrendingUp, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Promote", fontSize = 13.sp)
            }
            OutlinedButton(
                onClick = { navController.navigate("add_edit_pig/${pig.id}") },
                modifier = Modifier.weight(1f),
                border = BorderStroke(1.dp, Color(0xFF4CAF50))
            ) {
                Icon(Icons.Default.Edit, null, tint = Color(0xFF4CAF50), modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Edit Info", color = Color(0xFF4CAF50), fontSize = 13.sp)
            }
            OutlinedButton(
                onClick = { showStatusDialog = true },
                modifier = Modifier.weight(1f),
                border = BorderStroke(1.dp, Color(0xFF6E7681))
            ) {
                Icon(Icons.Default.MoreVert, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Status", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            }
        }
    }

    if (showLogHealthDialog) {
        val pigAgeWeeks = remember(pig.birth_date) {
            maxOf(1L, TimeUnit.MILLISECONDS.toHours(System.currentTimeMillis() - pig.birth_date) / (24 * 7)).toInt()
        }
        LogHealthEventDialog(
            activePigs = allPigs,
            prefill = HealthEventPrefill(
                targetScope = "Single Pig",
                targetPigId = pig.id,
                eventType = "Vaccination"
            ),
            title = "Log Health / Vet Event — Pig #${pig.tag_number}",
            onDismiss = { showLogHealthDialog = false },
            onSubmit = { submission ->
                if (submission.eventType == "Gilt/Sow Serviced" && submission.effectivePigId != null) {
                    viewModel.logGiltServiceFromHealth(
                        sowId = submission.effectivePigId,
                        boarId = submission.boarId,
                        notes = submission.notes
                    )
                } else if (submission.eventType == "Mortality / Death" && submission.effectivePigId != null) {
                    viewModel.logMortalityEvent(
                        pigId = submission.effectivePigId,
                        diseaseName = submission.diseaseName,
                        ageWeeks = submission.ageWeeks ?: pigAgeWeeks,
                        weightKg = submission.weightKg,
                        notes = submission.notes,
                        cost = submission.cost
                    )
                } else {
                    viewModel.logGroupHealthEvent(
                        targetScope = submission.targetScope,
                        targetPigId = submission.effectivePigId,
                        targetCategory = submission.targetCategory,
                        type = submission.eventType,
                        product = submission.product,
                        dosage = submission.dosage,
                        cost = submission.cost,
                        vetName = submission.vetName,
                        notes = submission.notes,
                        withdrawalDays = submission.withdrawalDays,
                        diseaseName = submission.diseaseName,
                        ageWeeks = submission.ageWeeks ?: pigAgeWeeks,
                        weightKg = submission.weightKg,
                        repeatIntervalDays = submission.repeatIntervalDays,
                        route = submission.route,
                        targetPigIds = submission.targetPigIds
                    )
                }
                showLogHealthDialog = false
                onTabSelected(1)
                Toast.makeText(context, "Health event recorded for Pig #${pig.tag_number}", Toast.LENGTH_SHORT).show()
            }
        )
    }

    if (showLogWeightDialog) {
        var weightInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showLogWeightDialog = false },
            title = { Text("Log Weight", color = MaterialTheme.colorScheme.onSurface) },
            containerColor = MaterialTheme.colorScheme.surface,
            text = {
                OutlinedTextField(
                    value = weightInput,
                    onValueChange = { weightInput = it },
                    label = { Text("Weight (kg)") },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF4CAF50),
                        focusedLabelColor = MaterialTheme.colorScheme.primary
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val w = weightInput.toDoubleOrNull()
                        if (w != null) {
                            viewModel.logWeight(pig.id, w)
                            showLogWeightDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4CAF50))
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showLogWeightDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showStatusDialog) {
        val statuses = listOf("Active", "Dead", "Culled")
        AlertDialog(
            onDismissRequest = { showStatusDialog = false },
            title = { Text("Change Status", color = MaterialTheme.colorScheme.onSurface) },
            containerColor = MaterialTheme.colorScheme.surface,
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    statuses.filter { it != pig.status }.forEach { status ->
                        Button(
                            onClick = {
                                viewModel.markPigStatus(pig.id, status)
                                showStatusDialog = false
                                navController.popBackStack()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = when (status) {
                                    "Dead" -> Color(0xFF7B1F1F)
                                    else -> Color(0xFF21262D)
                                }
                            )
                        ) { Text("Mark as $status") }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showStatusDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showPromoteDialog) {
        var selectedStageId by remember { mutableLongStateOf(pig.current_stage_id) }
        var selectedPenId by remember { mutableStateOf(pig.pen_id) }
        AlertDialog(
            onDismissRequest = { showPromoteDialog = false },
            title = { Text("Promote Pig", color = MaterialTheme.colorScheme.onSurface) },
            containerColor = MaterialTheme.colorScheme.surface,
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Select new stage:", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    stages.forEach { stage ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { selectedStageId = stage.id }
                        ) {
                            RadioButton(selected = selectedStageId == stage.id, onClick = { selectedStageId = stage.id })
                            Text(stage.name, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                    Text("Select pen:", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    pens.forEach { pen ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { selectedPenId = pen.id }
                        ) {
                            RadioButton(selected = selectedPenId == pen.id, onClick = { selectedPenId = pen.id })
                            Text(pen.name, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.promotePig(pig.id, selectedStageId, selectedPenId)
                        showPromoteDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4CAF50))
                ) { Text("Promote") }
            },
            dismissButton = { TextButton(onClick = { showPromoteDialog = false }) { Text("Cancel") } }
        )
    }
}
