package com.phms.app.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.phms.app.data.local.entity.*
import com.phms.app.data.repository.FarmSettings
import com.phms.app.ui.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

// ─────────────────────────────────────────────────────────────────────────────
// 1. DASHBOARD SCREEN
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun DashboardScreen(viewModel: MainViewModel, navController: NavController) {
    val pigs by viewModel.activePigs.collectAsState()
    val stages by viewModel.stages.collectAsState()
    val allPigs by viewModel.allPigs.collectAsState()
    val healthEvents by viewModel.allHealthEvents.collectAsState()
    val alerts by viewModel.activeAlerts.collectAsState()
    val pnl by viewModel.pnlSummary.collectAsState()
    val pnlWindowDays by viewModel.pnlWindowDays.collectAsState()
    val updateInfo by viewModel.appUpdateInfo.collectAsState()
    val feedIngredients by viewModel.feedIngredients.collectAsState()
    val availableMixedBatches by viewModel.availableMixedBatches.collectAsState()
    val activePregnancies by viewModel.activePregnancies.collectAsState()
    val todayFeedingStatus by viewModel.todayFeedingStatus.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    val marketReadyCount = remember(pigs) { pigs.count { it.current_stage_id == 5L } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (updateInfo.isUpdateAvailable) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth().clickable {
                        com.phms.app.data.updater.GitHubUpdateChecker.openUpdateLink(context, updateInfo)
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    border = BorderStroke(1.dp, Color(0xFF00B4D8))
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = Color(0xFF90E0EF), modifier = Modifier.size(24.dp))
                            Column {
                                Text("New Update Available (${updateInfo.latestVersion})", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text("Tap to download & install the latest GitHub release.", color = Color(0xFF90E0EF), fontSize = 11.sp)
                            }
                        }
                        Button(
                            onClick = { com.phms.app.data.updater.GitHubUpdateChecker.openUpdateLink(context, updateInfo) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0077B6)),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("Update", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        // ── TODAY AT A GLANCE ─────────────────────────────────────────────
        item {
            val hour = remember { java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY) }
            val greeting = when {
                hour < 12 -> "Good morning 🌅"
                hour < 17 -> "Good afternoon ☀️"
                else -> "Good evening 🌙"
            }
            val lowStockCount = remember(feedIngredients, availableMixedBatches) {
                if (availableMixedBatches.any { it.remaining_kg > 0.01 }) 0
                else feedIngredients.count { it.stock_kg <= it.reorder_level }
            }
            val criticalAlertCount = alerts.count { it.priority == "Critical" }
            val todayMidnight = com.phms.app.domain.engine.AutoFeedingEngine.dayStartMs(System.currentTimeMillis())
            val soonestFarrow = activePregnancies
                .minByOrNull { it.expected_farrowing_date }
                ?.let { preg ->
                    val expectedMidnight = com.phms.app.domain.engine.AutoFeedingEngine.dayStartMs(preg.expected_farrowing_date)
                    ((expectedMidnight - todayMidnight) / (1000L * 60 * 60 * 24)).coerceAtLeast(0L)
                }
            val fedToday = todayFeedingStatus?.isLoggedToday == true
            val monthStart = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000L
            val deathsThisMonth = healthEvents.count { it.type == "Mortality / Death" && it.date >= monthStart }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                border = BorderStroke(1.dp, Color(0xFF2E7D32))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("🐖", fontSize = 20.sp)
                        Column {
                            Text(greeting, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text("Here's what needs your attention today", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Action items row
                    Row(
                        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Feeding status
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (fedToday) Color(0xFF122316) else Color(0xFF1B2A0A),
                            border = BorderStroke(1.dp, if (fedToday) Color(0xFF2E7D32) else Color(0xFF558B2F)),
                            modifier = Modifier.weight(1f).fillMaxHeight().clickable { navController.navigate("feed") }
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(if (fedToday) "✅" else "🌾", fontSize = 18.sp)
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    if (fedToday) "Fed Today" else "Feed Due",
                                    color = if (fedToday) Color(0xFF81C784) else Color(0xFFCCFF90),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    maxLines = 2,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                        // Alerts
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (criticalAlertCount > 0) Color(0xFF2A0D0D) else Color(0xFF161B22),
                            border = BorderStroke(1.dp, if (criticalAlertCount > 0) Color(0xFFE53935) else Color(0xFF30363D)),
                            modifier = Modifier.weight(1f).fillMaxHeight().clickable { navController.navigate("alerts") }
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(if (criticalAlertCount > 0) "🚨" else "✅", fontSize = 18.sp)
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    if (criticalAlertCount > 0) "$criticalAlertCount Alerts" else "No Alerts",
                                    color = if (criticalAlertCount > 0) Color(0xFFFF5252) else Color(0xFF81C784),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    maxLines = 2,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                        // Low stock
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (lowStockCount > 0) Color(0xFF1E1500) else Color(0xFF161B22),
                            border = BorderStroke(1.dp, if (lowStockCount > 0) Color(0xFFFFB74D) else Color(0xFF30363D)),
                            modifier = Modifier.weight(1f).fillMaxHeight().clickable { navController.navigate("feed") }
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(if (lowStockCount > 0) "⚠️" else "✅", fontSize = 18.sp)
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    if (lowStockCount > 0) "$lowStockCount Low Stock" else "Stock OK",
                                    color = if (lowStockCount > 0) Color(0xFFFFB74D) else Color(0xFF81C784),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    maxLines = 2,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                        // Farrowing
                        if (soonestFarrow != null) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (soonestFarrow <= 5) Color(0xFF1A0A1A) else Color(0xFF161B22),
                                border = BorderStroke(1.dp, if (soonestFarrow <= 5) Color(0xFFE91E8C) else Color(0xFF30363D)),
                                modifier = Modifier.weight(1f).fillMaxHeight().clickable { navController.navigate("breeding") }
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(if (soonestFarrow == 0L) "🐣" else "🤰", fontSize = 18.sp)
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        if (soonestFarrow == 0L) "DUE NOW!" else "Farrow ${soonestFarrow}d",
                                        color = if (soonestFarrow <= 5) Color(0xFFE91E8C) else Color(0xFF8B949E),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        maxLines = 2,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                        // Mortality tile
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (deathsThisMonth > 0) Color(0xFF1E0A0A) else Color(0xFF161B22),
                            border = BorderStroke(1.dp, if (deathsThisMonth > 0) Color(0xFFE53935) else Color(0xFF30363D)),
                            modifier = Modifier.weight(1f).fillMaxHeight().clickable { navController.navigate("pigs") }
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(if (deathsThisMonth > 0) "💀" else "💚", fontSize = 18.sp)
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    if (deathsThisMonth > 0) "$deathsThisMonth Losses" else "0 Losses",
                                    color = if (deathsThisMonth > 0) Color(0xFFE57373) else Color(0xFF81C784),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    maxLines = 2,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    if (marketReadyCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            border = BorderStroke(1.dp, Color(0xFFFFB74D)),
                            modifier = Modifier.fillMaxWidth().clickable { navController.navigate("market") }
                        ) {
                            Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("💰", fontSize = 16.sp)
                                    Text("$marketReadyCount pig(s) ready for market (90kg+)", color = Color(0xFFFFD54F), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFFFFB74D), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }

        // ── DAILY CHORE CHECKLIST ──────────────────────────────────────────
        item {
            var completedChoreIds by rememberSaveable { mutableStateOf(setOf<String>()) }
            val nowTime = System.currentTimeMillis()
            val withdrawalCount = healthEvents.count { it.withdrawal_days > 0 && nowTime < (it.date + it.withdrawal_days * 86400000L) }
            val hasPiglets = pigs.any { p -> stages.find { it.id == p.current_stage_id }?.name?.contains("Piglet", ignoreCase = true) == true || p.current_stage_id == 1L }
            val fedToday = todayFeedingStatus?.isLoggedToday == true
            val lowStockCount = remember(feedIngredients, availableMixedBatches) {
                if (availableMixedBatches.any { it.remaining_kg > 0.01 }) 0
                else feedIngredients.count { it.stock_kg <= it.reorder_level }
            }
            val todayMidnight = com.phms.app.domain.engine.AutoFeedingEngine.dayStartMs(System.currentTimeMillis())
            val soonestFarrow = activePregnancies
                .minByOrNull { it.expected_farrowing_date }
                ?.let { preg ->
                    val expectedMidnight = com.phms.app.domain.engine.AutoFeedingEngine.dayStartMs(preg.expected_farrowing_date)
                    ((expectedMidnight - todayMidnight) / (1000L * 60 * 60 * 24)).coerceAtLeast(0L)
                }

            val vaccReport = remember(pigs, activePregnancies, healthEvents) {
                com.phms.app.domain.engine.VaccinationEngine.evaluateHerd(pigs, activePregnancies, healthEvents)
            }
            val vaccDueCount = vaccReport.overdueDoseCount + vaccReport.dueNowDoseCount

            val chores = remember(fedToday, lowStockCount, soonestFarrow, withdrawalCount, hasPiglets, vaccDueCount, vaccReport.overdueDoseCount) {
                val list = mutableListOf<FarmChoreItem>()
                if (!fedToday) {
                    list.add(FarmChoreItem("feed_daily", "Feed Herd Daily Ration", "Morning feeding not logged yet", "Nutrition", isUrgent = true, route = "feed"))
                }
                if (lowStockCount > 0) {
                    list.add(FarmChoreItem("restock_feed", "Restock Feed Ingredients", "$lowStockCount ingredient(s) low or depleted", "Nutrition", isUrgent = lowStockCount > 1, route = "feed"))
                }
                if (soonestFarrow != null && soonestFarrow <= 7) {
                    list.add(FarmChoreItem("prep_farrow", "Prepare Farrowing Pen", "Sow farrowing expected in $soonestFarrow days", "Breeding", isUrgent = soonestFarrow <= 3, route = "breeding"))
                }
                if (vaccDueCount > 0) {
                    val subtitle = if (vaccReport.overdueDoseCount > 0) {
                        "${vaccReport.overdueDoseCount} overdue, ${vaccReport.dueNowDoseCount} due now"
                    } else {
                        "${vaccReport.dueNowDoseCount} dose(s) due now"
                    }
                    list.add(FarmChoreItem("vacc_due", "Review Vaccinations", subtitle, "Health", isUrgent = vaccReport.overdueDoseCount > 0, route = "health?tab=1"))
                }
                if (withdrawalCount > 0) {
                    list.add(FarmChoreItem("check_withdrawal", "Withdrawal Safety Watch", "$withdrawalCount pig(s) under slaughter withdrawal", "Health", isUrgent = false, route = "health"))
                }
                if (hasPiglets) {
                    list.add(FarmChoreItem("piglet_vitality", "Piglet & Creep Care", "Check creep heat & verify litter vigor", "Health", isUrgent = false, route = "pigs"))
                }
                list.add(FarmChoreItem("water_bedding", "Inspect Waterers & Pen Bedding", "Verify clean flow & refresh damp bedding", "Routine", isUrgent = false, route = null))
                list
            }

            val completedCount = chores.count { it.id in completedChoreIds }
            val progressFrac = if (chores.isNotEmpty()) (completedCount.toFloat() / chores.size.toFloat()).coerceIn(0f, 1f) else 1f

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, if (completedCount == chores.size && chores.isNotEmpty()) Color(0xFF2E7D32) else MaterialTheme.colorScheme.outline)
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.Checklist, null, tint = Color(0xFF4CAF50), modifier = Modifier.size(18.dp))
                            Text("Daily Farm Chores & Routine", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (completedCount == chores.size && chores.isNotEmpty()) Color(0xFF1B5E20) else Color(0xFF21262D)
                        ) {
                            Text(
                                "$completedCount/${chores.size} Done",
                                color = if (completedCount == chores.size && chores.isNotEmpty()) Color(0xFF81C784) else Color(0xFF90E0EF),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }

                    LinearProgressIndicator(
                        progress = { progressFrac },
                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                        color = Color(0xFF4CAF50),
                        trackColor = Color(0xFF21262D)
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        chores.forEach { chore ->
                            val isDone = chore.id in completedChoreIds
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isDone) Color(0xFF121915) else Color(0xFF161B22),
                                border = BorderStroke(1.dp, if (isDone) Color(0xFF1E3A24) else Color(0xFF30363D)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (chore.route != null) navController.navigate(chore.route)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Checkbox(
                                        checked = isDone,
                                        onCheckedChange = { checked ->
                                            completedChoreIds = if (checked) completedChoreIds + chore.id else completedChoreIds - chore.id
                                        },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = Color(0xFF4CAF50),
                                            uncheckedColor = if (chore.isUrgent) Color(0xFFFF5252) else Color(0xFF6E7681)
                                        ),
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            chore.title,
                                            color = if (isDone) Color(0xFF8B949E) else Color.White,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.5.sp,
                                            style = if (isDone) androidx.compose.ui.text.TextStyle(textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough) else androidx.compose.ui.text.TextStyle()
                                        )
                                        Text(
                                            chore.subtitle,
                                            color = if (chore.isUrgent && !isDone) Color(0xFFFFB74D) else Color(0xFF6E7681),
                                            fontSize = 10.5.sp
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = when (chore.category) {
                                            "Nutrition" -> Color(0xFF2E2415)
                                            "Breeding" -> Color(0xFF2E1A2E)
                                            "Health" -> Color(0xFF1A263E)
                                            else -> Color(0xFF1B2E1B)
                                        }
                                    ) {
                                        Text(
                                            chore.category,
                                            color = when (chore.category) {
                                                "Nutrition" -> Color(0xFFFFB74D)
                                                "Breeding" -> Color(0xFFCE93D8)
                                                "Health" -> Color(0xFF90CAF9)
                                                else -> Color(0xFF81C784)
                                            },
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                                        )
                                    }
                                    if (chore.route != null) {
                                        Icon(Icons.Default.ChevronRight, null, tint = Color(0xFF6E7681), modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // ── HERO SECTION HEADER ───────────────────────────────────────────
        item {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Farm Overview", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                OutlinedButton(
                    onClick = { navController.navigate("help_center?autoTour=true") },
                    border = BorderStroke(1.dp, Color(0xFF4CAF50)),
                    shape = RoundedCornerShape(20.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Help, contentDescription = null, tint = Color(0xFF4CAF50), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Help & Tour", color = Color(0xFF4CAF50), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // ── 1. DOMINANT HERO CARD (Herd Overview & Key Metrics) ───────────────
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.5.dp, Color(0xFF2E7D32))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Top Hero Row: Icon Badge, Big Number, and Quick Add Action
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Pets,
                                    contentDescription = null,
                                    tint = Color(0xFF4CAF50),
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Column {
                                Text("Total Active Herd", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("${pigs.size}", fontSize = 38.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                    Text("pigs", fontSize = 15.sp, color = Color(0xFF4CAF50), fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 6.dp))
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = { navController.navigate("add_edit_pig/-1") },
                            border = BorderStroke(1.dp, Color(0xFF4CAF50)),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = Color(0xFF4CAF50), modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add Pig", color = Color(0xFF4CAF50), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Embedded Sub-Metrics Row with clear card outlines
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HeroSubMetricCard(
                            label = "Market Ready",
                            value = "$marketReadyCount",
                            subtitle = "90kg+ Target",
                            icon = Icons.Default.ShoppingCart,
                            iconTint = Color(0xFFFFB74D),
                            iconBg = Color(0xFF3E2D1A),
                            modifier = Modifier.weight(1f),
                            onClick = { navController.navigate("market") }
                        )

                        HeroSubMetricCard(
                            label = "Active Alerts",
                            value = "${alerts.size}",
                            subtitle = if (alerts.isNotEmpty()) "Action needed" else "All clear",
                            icon = Icons.Default.Notifications,
                            iconTint = if (alerts.isNotEmpty()) Color(0xFFFF5252) else Color(0xFF81C784),
                            iconBg = if (alerts.isNotEmpty()) Color(0xFF3E1A1A) else Color(0xFF1A3E22),
                            modifier = Modifier.weight(1f),
                            onClick = { navController.navigate("alerts") }
                        )

                        HeroSubMetricCard(
                            label = if (pnlWindowDays == null) "All-Time Net" else "${pnlWindowDays}d Net",
                            value = "KSh ${(pnl?.netProfit ?: 0.0).toInt()}",
                            subtitle = if ((pnl?.netProfit ?: 0.0) >= 0) "Profitable" else "Deficit",
                            icon = Icons.AutoMirrored.Filled.TrendingUp,
                            iconTint = if ((pnl?.netProfit ?: 0.0) >= 0) Color(0xFF81C784) else Color(0xFFE57373),
                            iconBg = Color(0xFF1A2B3E),
                            modifier = Modifier.weight(1f),
                            onClick = { navController.navigate("reports") }
                        )
                    }
                }
            }
        }

        // ── 2. FINANCIAL P&L CARD (Clear Outline) ──────────────────────────────
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.AutoMirrored.Filled.TrendingUp, contentDescription = null, tint = Color(0xFF81C784), modifier = Modifier.size(18.dp))
                            }
                            Column {
                                Text(
                                    if (pnlWindowDays == null) "All-Time Financial P&L" else "${pnlWindowDays}-Day Financial P&L",
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 14.sp
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 2.dp)) {
                                    listOf(null to "All Time", 30 to "30D").forEach { (days, label) ->
                                        val selected = pnlWindowDays == days
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = if (selected) Color(0xFF1B5E20) else MaterialTheme.colorScheme.surfaceVariant,
                                            modifier = Modifier.clickable { viewModel.setDashboardPnLWindow(days) }
                                        ) {
                                            Text(
                                                label,
                                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if ((pnl?.netProfit ?: 0.0) >= 0) Color(0xFF1B3E22) else Color(0xFF3E1A1A),
                            border = BorderStroke(1.dp, if ((pnl?.netProfit ?: 0.0) >= 0) Color(0xFF2E7D32) else Color(0xFF8C1D1D))
                        ) {
                            Text(
                                "Net: KSh ${pnl?.netProfit?.toInt() ?: 0}",
                                fontWeight = FontWeight.Bold,
                                color = if ((pnl?.netProfit ?: 0.0) >= 0) Color(0xFF81C784) else Color(0xFFE57373),
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Revenue: KSh ${pnl?.totalRevenue?.toInt() ?: 0}", color = Color(0xFF81C784), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Text("Pig Purchases: KSh ${pnl?.pigPurchasesCost?.toInt() ?: 0}", color = Color(0xFFE57373), fontSize = 11.sp)
                            Text("Feed: KSh ${pnl?.feedCost?.toInt() ?: 0}", color = Color(0xFFE57373), fontSize = 11.sp)
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Health & Meds: KSh ${pnl?.healthCost?.toInt() ?: 0}", color = Color(0xFFE57373), fontSize = 11.sp)
                            Text("Building & Inputs: KSh ${((pnl?.buildingMaterialsCost ?: 0.0) + (pnl?.inputMaterialsCost ?: 0.0)).toInt()}", color = Color(0xFFFFB74D), fontSize = 11.sp)
                            Text("Labor & Ops: KSh ${(pnl?.operationalOverheadsCost ?: 0.0).toInt()}", color = Color(0xFFE57373), fontSize = 11.sp)
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFF1A3E22).copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, Color(0xFF4CAF50).copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth().clickable { navController.navigate("expenses") }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, tint = Color(0xFF81C784), modifier = Modifier.size(15.dp))
                                Text(
                                    "Log Building Materials, Nipple Drinkers & Expenses",
                                    color = Color(0xFF81C784),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFF81C784), modifier = Modifier.size(15.dp))
                        }
                    }
                }
            }
        }

        // ── 3. QUICK ACTIONS (Module Card Design with Outlines) ────────────────
        item {
            Text("Quick Actions", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DashQuickAction("Pigs", Icons.Default.Pets, Color(0xFF81C784), Color(0xFF1A3E22), { navController.navigate("pigs") }, Modifier.weight(1f))
                    DashQuickAction("Feed", Icons.Default.Grass, Color(0xFFFFD54F), Color(0xFF3E3A1A), { navController.navigate("feed") }, Modifier.weight(1f))
                    DashQuickAction("Health", Icons.Default.LocalHospital, Color(0xFFE57373), Color(0xFF3E1A1A), { navController.navigate("health") }, Modifier.weight(1f))
                    DashQuickAction("Market", Icons.Default.ShoppingCart, Color(0xFFFFB74D), Color(0xFF3E2D1A), { navController.navigate("market") }, Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DashQuickAction("Expenses", Icons.Default.AccountBalanceWallet, Color(0xFF4DD0E1), Color(0xFF132D33), { navController.navigate("expenses") }, Modifier.weight(1f))
                    DashQuickAction("Breeding", Icons.Default.Favorite, Color(0xFFF06292), Color(0xFF3E1A2B), { navController.navigate("breeding") }, Modifier.weight(1f))
                    DashQuickAction("Reports", Icons.Default.BarChart, Color(0xFF64B5F6), Color(0xFF1A2B3E), { navController.navigate("reports") }, Modifier.weight(1f))
                    DashQuickAction("Guide", Icons.Default.School, Color(0xFF81C784), Color(0xFF1B3A1B), { navController.navigate("help_center") }, Modifier.weight(1f))
                }
            }
        }

        // ── 4. ALERTS PREVIEW ──────────────────────────────────────────────────
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Recent Alerts (${alerts.size})", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                TextButton(onClick = { navController.navigate("alerts") }) {
                    Text("View All", color = Color(0xFF4CAF50), fontWeight = FontWeight.Bold)
                }
            }
        }
        if (alerts.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Default.CheckCircle, null, tint = Color(0xFF4CAF50))
                        Text("All caught up! No active alerts.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        } else {
            items(alerts.take(4)) { alert ->
                AlertItemCard(
                    alert = alert,
                    onDone = { viewModel.markAlertDone(alert.id) },
                    onNavigateToPig = { pigId -> navController.navigate("pig_detail/$pigId") }
                )
            }
        }

        // ── 5. RECENT PIGS PREVIEW ─────────────────────────────────────────────
        item { Text("Recent Pigs", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) }
        items(pigs.take(3)) { pig ->
            CompactPigRow(pig = pig, onClick = { navController.navigate("pig_detail/${pig.id}") })
        }
        if (pigs.isNotEmpty()) {
            item {
                TextButton(onClick = { navController.navigate("pigs") }, modifier = Modifier.fillMaxWidth()) {
                    Text("View All ${pigs.size} Pigs >", color = Color(0xFF4CAF50), fontWeight = FontWeight.SemiBold)
                }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
fun HeroSubMetricCard(
    label: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {}
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.background),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(16.dp))
            }
            Text(value, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
            Column {
                Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium, maxLines = 1)
                Text(subtitle, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

@Composable
fun DashQuickAction(
    label: String,
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(10.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
            }
            Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
        }
    }
}

data class FarmChoreItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: String,
    val isUrgent: Boolean = false,
    val route: String? = null
)

@Composable
fun CompactPigRow(pig: PigEntity, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (pig.photo_path != null) {
                    AsyncImage(model = pig.photo_path, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else {
                    Text(pig.tag_number.take(3), color = Color(0xFF4CAF50), fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                }
            }
            Column(Modifier.weight(1f)) {
                Text("#${pig.tag_number}", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text("${pig.breed} • ${if (pig.sex == "M") "Boar" else "Sow"}", color = Color(0xFF8B949E), fontSize = 11.sp)
            }
            Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
fun DashKpiCard(title: String, value: String, subtitle: String, icon: ImageVector, color: Color, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(color.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.height(8.dp))
            Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = color)
            Text(title, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
            Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

