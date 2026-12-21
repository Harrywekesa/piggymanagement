package com.phms.app.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phms.app.data.local.entity.AlertEntity
import com.phms.app.data.local.entity.HealthEventEntity
import com.phms.app.data.local.entity.PigEntity
import com.phms.app.domain.engine.*
import com.phms.app.ui.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.*

data class HealthEventPrefill(
    val targetScope: String = "Single Pig",
    val targetPigId: Long? = null,
    val targetPigIds: List<Long> = emptyList(),
    val targetCategory: String = "Piglets",
    val eventType: String = "Vaccination",
    val diseaseName: String = "Routine Check / Treatment",
    val product: String = "",
    val dosage: String = "",
    val route: String = "IM",
    val withdrawalDays: Int = 0,
    val repeatIntervalDays: Int = 0,
    val notes: String = ""
)

private val HEALTH_ROUTE_OPTIONS = listOf("IM", "SC", "Oral", "Topical", "Intranasal")

private val HEALTH_DISEASE_OPTIONS = listOf(
    "Routine Check / Treatment",
    "Iron Deficiency / Anemia",
    "Diarrhea / Scours",
    "Pneumonia / Respiratory",
    "Internal / Skin Parasites",
    "Classical Swine Fever",
    "African Swine Fever",
    "Erysipelas / Diamond Skin",
    "Foot & Mouth Disease",
    "Mange / Skin Parasites",
    "MMA / Mastitis",
    "Foot Rot / Lameness",
    "Reproduction / Servicing",
    "Other / Custom"
)

@Composable
fun HealthScreen(viewModel: MainViewModel, initialTab: Int = 0) {
    val context = LocalContext.current
    val healthEvents: List<HealthEventEntity> by viewModel.allHealthEvents.collectAsState()
    val pigs by viewModel.activePigs.collectAsState()
    val allPigs by viewModel.allPigs.collectAsState()
    val allAlerts: List<AlertEntity> by viewModel.allAlerts.collectAsState()
    val activePregnancies by viewModel.activePregnancies.collectAsState()

    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 3)) }
    var selectedLogFilter by remember { mutableStateOf("All") }
    var selectedVaccineFilter by remember { mutableStateOf("All") }
    var focusedProtocolId by remember { mutableStateOf<String?>(null) }
    var showLogDialog by remember { mutableStateOf(false) }
    var pendingPrefill by remember { mutableStateOf<HealthEventPrefill?>(null) }

    val dateFormat = remember { SimpleDateFormat("d MMM yyyy", Locale.getDefault()) }
    val now = System.currentTimeMillis()
    val pigById = remember(allPigs) { allPigs.associateBy { it.id } }

    // Evaluate vaccination tracker & recommendations across the active herd
    val vaccineReport = remember(pigs, activePregnancies, healthEvents, now) {
        VaccinationEngine.evaluateHerd(
            activePigs = pigs,
            activePregnancies = activePregnancies,
            allHealthEvents = healthEvents,
            nowMs = now
        )
    }

    // Build deduplicated schedule (fixes uppercase alert mismatch + groups herd/category recurring doses)
    val scheduleItems = remember(healthEvents, allAlerts, allPigs, now) {
        VaccinationEngine.buildDeduplicatedSchedule(
            healthEvents = healthEvents,
            allAlerts = allAlerts,
            allPigs = allPigs,
            nowMs = now
        )
    }

    val dueBadgeCount = vaccineReport.overdueProtocolCount + vaccineReport.dueNowProtocolCount

    val filteredEvents = remember(healthEvents, selectedLogFilter) {
        when (selectedLogFilter) {
            "All" -> healthEvents
            "Serviced" -> healthEvents.filter { it.type.contains("Serviced", true) || it.type.contains("Mating", true) }
            "Mortality" -> healthEvents.filter { it.type.contains("Mortality", true) || it.type.contains("Death", true) }
            else -> healthEvents.filter { it.type.equals(selectedLogFilter, ignoreCase = true) }
        }
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Health & Veterinary",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    "Vaccines, medications & withdrawal logs",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = {
                    pendingPrefill = HealthEventPrefill(
                        targetScope = if (pigs.isNotEmpty()) "Single Pig" else "Herd",
                        targetPigId = pigs.firstOrNull()?.id,
                        eventType = if (selectedTab == 1) "Vaccination" else "Treatment"
                    )
                    showLogDialog = true
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4CAF50)),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Default.MedicalServices, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Log Event", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(10.dp))

        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFFF5252).copy(alpha = 0.08f)),
            border = BorderStroke(1.dp, Color(0xFFFF5252))
        ) {
            Row(
                Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Default.Block, null, tint = Color(0xFFFF5252), modifier = Modifier.size(22.dp))
                Column {
                    Text("Withdrawal Period Monitor", color = Color(0xFFFF5252), fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                    Text("Pigs under drug withdrawal are auto-blocked from sales.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                }
            }
        }
        Spacer(Modifier.height(10.dp))

        // Tab bar: Logs | Vaccines | Diseases | Schedule
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = Color(0xFF4CAF50),
            indicator = { tabPositions ->
                if (selectedTab < tabPositions.size) {
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                        color = Color(0xFF4CAF50)
                    )
                }
            }
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Logs (${healthEvents.size})", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                selectedContentColor = Color(0xFF4CAF50),
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = {
                    val label = if (dueBadgeCount > 0) "Vaccines ($dueBadgeCount)" else "Vaccines"
                    Text(label, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                selectedContentColor = Color(0xFF4CAF50),
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("Diseases", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                selectedContentColor = Color(0xFF4CAF50),
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Tab(
                selected = selectedTab == 3,
                onClick = { selectedTab = 3 },
                text = { Text("Schedule (${scheduleItems.size})", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                selectedContentColor = Color(0xFF4CAF50),
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(10.dp))

        when (selectedTab) {
            0 -> {
                // --- EVENT LOG TAB ---
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("All", "Vaccination", "Deworming", "Treatment", "Vitamin", "Checkup", "Serviced", "Mortality").forEach { filter ->
                        FilterChip(
                            selected = selectedLogFilter == filter,
                            onClick = { selectedLogFilter = filter },
                            label = { Text(filter, fontSize = 11.5.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFF1B5E20),
                                selectedLabelColor = Color.White,
                                containerColor = MaterialTheme.colorScheme.surface,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))

                if (filteredEvents.isEmpty()) {
                    Box(Modifier.fillMaxWidth().padding(top = 32.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Default.MedicalServices, null, tint = Color(0xFF4CAF50), modifier = Modifier.size(48.dp))
                            Text(
                                if (healthEvents.isEmpty()) "No Health Events Logged" else "No $selectedLogFilter Events Found",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                            Text(
                                if (healthEvents.isEmpty()) "Tap 'Log Event' above or check the Vaccines tab for recommended protocols."
                                else "Try a different filter chip above.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(filteredEvents, key = { "he_${it.id}" }) { event ->
                            val pigLabel = event.pig_id?.let { id ->
                                pigById[id]?.tag_number?.let { "#$it" }
                            } ?: event.target_category ?: event.target_scope
                            HealthEventRow(
                                event = event,
                                dateFormat = dateFormat,
                                modifier = Modifier.fillMaxWidth(),
                                pigTagLabel = pigLabel
                            )
                        }
                    }
                }
            }

            1 -> {
                // --- VACCINES & RECOMMENDATIONS TAB ---
                VaccinesTabContent(
                    report = vaccineReport,
                    activePigCount = pigs.size,
                    selectedFilter = selectedVaccineFilter,
                    onFilterChange = { selectedVaccineFilter = it },
                    initialExpandedProtocolId = focusedProtocolId,
                    dateFormat = dateFormat,
                    onLogProtocol = { summary ->
                        val p = summary.protocol
                        val targetIds = summary.suggestedPigIds
                        pendingPrefill = HealthEventPrefill(
                            targetScope = summary.suggestedScope,
                            targetPigId = if (targetIds.size == 1) targetIds.first() else pigs.firstOrNull()?.id,
                            targetPigIds = targetIds,
                            targetCategory = summary.suggestedCategory ?: "Piglets",
                            eventType = p.eventType,
                            diseaseName = p.diseaseName,
                            product = p.name,
                            dosage = p.standardDosage,
                            route = p.route,
                            withdrawalDays = p.defaultWithdrawalDays,
                            repeatIntervalDays = p.repeatIntervalDays,
                            notes = p.timingDescription
                        )
                        showLogDialog = true
                    },
                    onLogSinglePig = { protocol, pigId ->
                        pendingPrefill = HealthEventPrefill(
                            targetScope = "Single Pig",
                            targetPigId = pigId,
                            targetPigIds = listOf(pigId),
                            eventType = protocol.eventType,
                            diseaseName = protocol.diseaseName,
                            product = protocol.name,
                            dosage = protocol.standardDosage,
                            route = protocol.route,
                            withdrawalDays = protocol.defaultWithdrawalDays,
                            repeatIntervalDays = protocol.repeatIntervalDays,
                            notes = protocol.timingDescription
                        )
                        showLogDialog = true
                    }
                )
            }

            2 -> {
                // --- DISEASES ENCYCLOPEDIA TAB ---
                DiseasesTabContent(
                    onLogFromDisease = { disease ->
                        pendingPrefill = HealthEventPrefill(
                            targetScope = if (pigs.isNotEmpty()) "Single Pig" else "Herd",
                            targetPigId = pigs.firstOrNull()?.id,
                            eventType = disease.quickLogEventType,
                            diseaseName = disease.quickLogDiseaseName.ifBlank { disease.name },
                            product = disease.quickLogProduct,
                            dosage = disease.quickLogDosage,
                            route = disease.quickLogRoute,
                            withdrawalDays = disease.quickLogWithdrawalDays
                        )
                        showLogDialog = true
                    },
                    onOpenVaccineProtocol = { protocolId ->
                        selectedVaccineFilter = "All"
                        focusedProtocolId = protocolId
                        selectedTab = 1
                    }
                )
            }

            3 -> {
                // --- SCHEDULE TAB ---
                if (scheduleItems.isEmpty()) {
                    Box(Modifier.fillMaxWidth().padding(top = 32.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Default.CalendarMonth, null, tint = Color(0xFF4CAF50), modifier = Modifier.size(48.dp))
                            Text("No Upcoming Schedule", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text(
                                "Log a recurring vaccination or deworming event (or use the Vaccines tab) to see upcoming reminders here.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(scheduleItems) { item ->
                            ScheduleItemCard(
                                item = item,
                                dateFormat = dateFormat,
                                now = now,
                                onLogBooster = if (item.source == "recurring") {
                                    {
                                        val ids = item.targetPigIds.filter { pigById[it]?.status == "Active" }
                                        val scope = when {
                                            ids.size == 1 -> "Single Pig"
                                            ids.size > 1 -> "Selected Pigs"
                                            else -> "Herd"
                                        }
                                        pendingPrefill = HealthEventPrefill(
                                            targetScope = scope,
                                            targetPigId = ids.firstOrNull() ?: pigs.firstOrNull()?.id,
                                            targetPigIds = ids,
                                            eventType = item.type.takeIf { it in listOf("Vaccination", "Deworming", "Vitamin", "Treatment") } ?: "Vaccination",
                                            diseaseName = item.diseaseName.ifBlank { "Routine Check / Treatment" },
                                            product = item.productName,
                                            dosage = item.dosage,
                                            route = item.route.takeIf { it in HEALTH_ROUTE_OPTIONS } ?: "IM",
                                            withdrawalDays = item.withdrawalDays,
                                            repeatIntervalDays = item.intervalDays
                                        )
                                        showLogDialog = true
                                    }
                                } else null
                            )
                        }
                    }
                }
            }
        }
    }

    if (showLogDialog) {
        LogHealthEventDialog(
            activePigs = pigs,
            prefill = pendingPrefill,
            onDismiss = { showLogDialog = false },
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
                        ageWeeks = submission.ageWeeks,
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
                        ageWeeks = submission.ageWeeks,
                        weightKg = submission.weightKg,
                        repeatIntervalDays = submission.repeatIntervalDays,
                        route = submission.route,
                        targetPigIds = submission.targetPigIds
                    )
                }
                Toast.makeText(context, "Health event recorded successfully", Toast.LENGTH_SHORT).show()
                showLogDialog = false
            }
        )
    }
}

@Composable
private fun VaccinesTabContent(
    report: HerdVaccinationReport,
    activePigCount: Int,
    selectedFilter: String,
    onFilterChange: (String) -> Unit,
    initialExpandedProtocolId: String? = null,
    dateFormat: SimpleDateFormat,
    onLogProtocol: (ProtocolSummary) -> Unit,
    onLogSinglePig: (VaccinationProtocol, Long) -> Unit
) {
    var showGuide by remember { mutableStateOf(activePigCount == 0 || report.protocols.isEmpty()) }
    var expandedProtocolId by remember(initialExpandedProtocolId) { mutableStateOf(initialExpandedProtocolId) }

    val filtered = remember(report, selectedFilter) {
        when (selectedFilter) {
            "Overdue" -> report.protocols.filter { it.overallStatus == VaccineStatus.OVERDUE }
            "Due Now" -> report.protocols.filter { it.overallStatus == VaccineStatus.DUE_NOW }
            "Upcoming" -> report.protocols.filter { it.overallStatus == VaccineStatus.UPCOMING }
            "Done" -> report.protocols.filter { it.overallStatus == VaccineStatus.COMPLETED }
            else -> report.protocols
        }
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        // Herd Vaccination Summary Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, Color(0xFF2E7D32))
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Vaccines, null, tint = Color(0xFF4CAF50), modifier = Modifier.size(20.dp))
                            Text(
                                "Vaccination Coverage",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF4CAF50).copy(alpha = 0.16f)
                        ) {
                            Text(
                                if (report.totalEligibleDoses == 0) "No doses due" else "${report.overallCoveragePct}% (${report.totalCompletedDoses}/${report.totalEligibleDoses})",
                                color = Color(0xFF4CAF50),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    LinearProgressIndicator(
                        progress = { if (report.totalEligibleDoses == 0) 0f else report.overallCoveragePct / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = Color(0xFF4CAF50),
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )

                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VaccineStatTile("Overdue", report.overdueDoseCount, Color(0xFFFF5252), Modifier.weight(1f))
                        VaccineStatTile("Due Now", report.dueNowDoseCount, Color(0xFFFF9800), Modifier.weight(1f))
                        VaccineStatTile("Upcoming", report.protocols.sumOf { it.upcomingItems.size }, Color(0xFF42A5F5), Modifier.weight(1f))
                        VaccineStatTile("Up to Date", report.totalCompletedDoses, Color(0xFF4CAF50), Modifier.weight(1f))
                    }

                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Info, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(13.dp).padding(top = 1.dp))
                        Text(
                            SwineVaccinationProtocols.VET_DISCLAIMER,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 10.sp,
                            lineHeight = 13.sp
                        )
                    }
                }
            }
        }

        // Filter chips
        if (report.protocols.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val chips = listOf(
                        "All" to report.protocols.size,
                        "Overdue" to report.overdueProtocolCount,
                        "Due Now" to report.dueNowProtocolCount,
                        "Upcoming" to report.upcomingProtocolCount,
                        "Done" to report.completedProtocolCount
                    )
                    chips.forEach { (label, count) ->
                        FilterChip(
                            selected = selectedFilter == label,
                            onClick = { onFilterChange(label) },
                            label = { Text("$label ($count)", fontSize = 11.5.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = when (label) {
                                    "Overdue" -> Color(0xFFB71C1C)
                                    "Due Now" -> Color(0xFFE65100)
                                    "Upcoming" -> Color(0xFF1565C0)
                                    else -> Color(0xFF1B5E20)
                                },
                                selectedLabelColor = Color.White,
                                containerColor = MaterialTheme.colorScheme.surface,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                }
            }
        }

        if (activePigCount == 0) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Pets, null, tint = Color(0xFF4CAF50), modifier = Modifier.size(34.dp))
                        Text("No Active Pigs Yet", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                        Text(
                            "Add pigs with their birth date or stage to get personalized vaccine due dates. Browse the standard swine calendar below.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.5.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else if (filtered.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.CheckCircle, null, tint = Color(0xFF4CAF50), modifier = Modifier.size(32.dp))
                        Text("Nothing in '$selectedFilter'", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 13.5.sp)
                    }
                }
            }
        } else {
            items(filtered, key = { "prot_${it.protocol.id}" }) { summary ->
                ProtocolSummaryCard(
                    summary = summary,
                    isExpanded = expandedProtocolId == summary.protocol.id,
                    dateFormat = dateFormat,
                    onToggleExpand = {
                        expandedProtocolId = if (expandedProtocolId == summary.protocol.id) null else summary.protocol.id
                    },
                    onLogProtocol = { onLogProtocol(summary) },
                    onLogSinglePig = { pigId -> onLogSinglePig(summary.protocol, pigId) }
                )
            }
        }

        // Complete Lifecycle Vaccination Reference Guide
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showGuide = !showGuide }
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.MenuBook, null, tint = Color(0xFF4CAF50), modifier = Modifier.size(20.dp))
                            Column {
                                Text("Swine Vaccination Calendar Guide", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                                Text("Piglet to Sow & Boar reference protocols", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                            }
                        }
                        Icon(
                            if (showGuide) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    AnimatedVisibility(visible = showGuide) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            // ASF biosecurity notice
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFFFF9800).copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, Color(0xFFFF9800).copy(alpha = 0.6f))
                            ) {
                                Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                                    Icon(Icons.Default.Warning, null, tint = Color(0xFFFF9800), modifier = Modifier.size(16.dp).padding(top = 1.dp))
                                    Text(
                                        SwineVaccinationProtocols.ASF_BIOSECURITY_NOTE,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 10.5.sp,
                                        lineHeight = 14.sp
                                    )
                                }
                            }

                            SwineVaccinationProtocols.protocols.forEach { p ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(p.name, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                            PriorityBadge(p.priority)
                                        }
                                        Text(p.timingDescription, color = Color(0xFF4CAF50), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                        Text(
                                            buildString {
                                                append("Dose: ${p.standardDosage} • ${p.route}")
                                                if (p.defaultWithdrawalDays > 0) append(" • ${p.defaultWithdrawalDays}d WD*")
                                                if (p.repeatIntervalDays > 0) append(" • Repeat ${p.repeatIntervalDays}d")
                                            },
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 10.5.sp
                                        )
                                        Text(p.whyItMatters, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.5.sp, lineHeight = 13.5.sp)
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
private fun VaccineStatTile(label: String, count: Int, accent: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Column(
            Modifier.padding(vertical = 7.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(count.toString(), color = accent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 9.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun PriorityBadge(priority: VaccinePriority) {
    val color = when (priority) {
        VaccinePriority.CORE -> Color(0xFF4CAF50)
        VaccinePriority.BREEDING -> Color(0xFFE91E63)
        VaccinePriority.PREVENTIVE -> Color(0xFF42A5F5)
        VaccinePriority.REGIONAL -> Color(0xFFFF9800)
    }
    Surface(shape = RoundedCornerShape(5.dp), color = color.copy(alpha = 0.16f)) {
        Text(
            priority.label.uppercase(Locale.ROOT),
            color = color,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
        )
    }
}

@Composable
fun vaccineStatusColor(status: VaccineStatus): Color = when (status) {
    VaccineStatus.OVERDUE -> Color(0xFFFF5252)
    VaccineStatus.DUE_NOW -> Color(0xFFFF9800)
    VaccineStatus.UPCOMING -> Color(0xFF42A5F5)
    VaccineStatus.COMPLETED -> Color(0xFF4CAF50)
}

@Composable
private fun ProtocolSummaryCard(
    summary: ProtocolSummary,
    isExpanded: Boolean,
    dateFormat: SimpleDateFormat,
    onToggleExpand: () -> Unit,
    onLogProtocol: () -> Unit,
    onLogSinglePig: (Long) -> Unit
) {
    val p = summary.protocol
    val statusColor = vaccineStatusColor(summary.overallStatus)
    val focusItems = if (summary.actionNeededItems.isNotEmpty()) summary.actionNeededItems else summary.upcomingItems
    val tagPreview = remember(focusItems) {
        if (focusItems.isEmpty()) ""
        else {
            val shown = focusItems.take(3).joinToString(", ") { "#${it.pig.tag_number}" }
            if (focusItems.size > 3) "$shown +${focusItems.size - 3} more" else shown
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.7f))
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Top badges + coverage ratio
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(shape = RoundedCornerShape(6.dp), color = statusColor.copy(alpha = 0.16f)) {
                        Text(
                            summary.overallStatus.label.uppercase(Locale.ROOT),
                            color = statusColor,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    PriorityBadge(p.priority)
                }
                Text(
                    "${summary.upToDateCount}/${summary.eligibleCount} covered",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            // Title & timing
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(p.name, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(p.timingDescription, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.5.sp)
            }

            // Dosage / route / withdrawal / repeat pills
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                InfoMiniPill("${p.standardDosage} • ${p.route}", MaterialTheme.colorScheme.onSurfaceVariant)
                if (p.defaultWithdrawalDays > 0) {
                    InfoMiniPill("${p.defaultWithdrawalDays}d Withdrawal*", Color(0xFFFF5252))
                }
                if (p.repeatIntervalDays > 0) {
                    InfoMiniPill("Every ${p.repeatIntervalDays}d", Color(0xFF4CAF50))
                }
            }

            // Affected pigs line
            val summaryText = when {
                summary.actionNeededCount > 0 -> {
                    val verb = buildList {
                        if (summary.overdueItems.isNotEmpty()) add("${summary.overdueItems.size} overdue")
                        if (summary.dueNowItems.isNotEmpty()) add("${summary.dueNowItems.size} due")
                    }.joinToString(", ")
                    "$verb: $tagPreview"
                }
                summary.upcomingItems.isNotEmpty() -> {
                    val earliest = summary.upcomingItems.minByOrNull { it.dueDateMs }
                    val dueStr = earliest?.let { dateFormat.format(Date(it.dueDateMs)) } ?: ""
                    "${summary.upcomingItems.size} upcoming (next $dueStr): $tagPreview"
                }
                else -> "All ${summary.eligibleCount} eligible pig(s) up to date"
            }
            Text(summaryText, color = statusColor, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)

            // Action row
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onToggleExpand,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Text(if (isExpanded) "Hide Details" else "View Pigs & Why", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Icon(
                        if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }

                if (summary.actionNeededCount > 0) {
                    Button(
                        onClick = onLogProtocol,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (summary.overallStatus == VaccineStatus.OVERDUE) Color(0xFFD32F2F) else Color(0xFF2E7D32)
                        ),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.Vaccines, null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            if (summary.actionNeededCount == 1) "Log Dose" else "Log ${summary.actionNeededCount} Due",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    OutlinedButton(
                        onClick = onLogProtocol,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, Color(0xFF4CAF50)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            if (summary.upcomingItems.isNotEmpty()) "Log Early" else "Log Booster",
                            fontSize = 11.5.sp,
                            color = Color(0xFF4CAF50),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Expanded details: why it matters + per-pig checklist
            AnimatedVisibility(visible = isExpanded) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        p.whyItMatters,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        lineHeight = 14.5.sp
                    )
                    val orderedAll = summary.overdueItems + summary.dueNowItems + summary.upcomingItems + summary.completedItems
                    orderedAll.take(12).forEach { eval ->
                        val itemColor = vaccineStatusColor(eval.status)
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "Tag #${eval.pig.tag_number}",
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp
                                    )
                                    Text(
                                        eval.statusDetail,
                                        color = itemColor,
                                        fontSize = 10.5.sp
                                    )
                                    eval.lastEvent?.let { ev ->
                                        Text(
                                            "Last given: ${dateFormat.format(Date(ev.date))}",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 10.sp
                                        )
                                    }
                                }
                                if (eval.status != VaccineStatus.COMPLETED) {
                                    TextButton(
                                        onClick = { onLogSinglePig(eval.pig.id) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text("Log", color = Color(0xFF4CAF50), fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                                    }
                                } else {
                                    Icon(Icons.Default.CheckCircle, null, tint = Color(0xFF4CAF50), modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    if (orderedAll.size > 12) {
                        Text(
                            "+ ${orderedAll.size - 12} more pig(s) eligible",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 10.5.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoMiniPill(text: String, tint: Color) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = tint.copy(alpha = 0.12f)
    ) {
        Text(
            text,
            color = tint,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

data class HealthEventSubmission(
    val targetScope: String,
    val effectivePigId: Long?,
    val targetPigIds: List<Long>?,
    val targetCategory: String?,
    val eventType: String,
    val diseaseName: String,
    val product: String,
    val dosage: String,
    val route: String,
    val withdrawalDays: Int,
    val repeatIntervalDays: Int,
    val cost: Double,
    val vetName: String,
    val notes: String,
    val ageWeeks: Int?,
    val weightKg: Double?,
    val boarId: Long?
)

@Composable
fun LogHealthEventDialog(
    activePigs: List<PigEntity>,
    prefill: HealthEventPrefill? = null,
    title: String = "Log Health / Vet Event",
    onDismiss: () -> Unit,
    onSubmit: (HealthEventSubmission) -> Unit
) {
    val context = LocalContext.current
    val initial = prefill ?: HealthEventPrefill(targetPigId = activePigs.firstOrNull()?.id)

    var targetScope by remember { mutableStateOf(initial.targetScope) }
    var selectedPigId by remember { mutableStateOf<Long?>(initial.targetPigId ?: activePigs.firstOrNull()?.id) }
    var selectedPigIds by remember { mutableStateOf(initial.targetPigIds) }
    var targetCategory by remember { mutableStateOf(initial.targetCategory) }
    var eventType by remember { mutableStateOf(initial.eventType) }
    var product by remember { mutableStateOf(initial.product) }
    var dosage by remember { mutableStateOf(initial.dosage) }
    var route by remember { mutableStateOf(initial.route.ifBlank { "IM" }) }
    var withdrawalDaysStr by remember { mutableStateOf(initial.withdrawalDays.toString()) }
    var costStr by remember { mutableStateOf("") }
    var vetName by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf(initial.notes) }
    var repeatIntervalDaysStr by remember { mutableStateOf(if (initial.repeatIntervalDays > 0) initial.repeatIntervalDays.toString() else "") }
    var diseaseName by remember {
        mutableStateOf(if (initial.diseaseName in HEALTH_DISEASE_OPTIONS) initial.diseaseName else "Other / Custom")
    }
    var isCustomDisease by remember { mutableStateOf(initial.diseaseName !in HEALTH_DISEASE_OPTIONS && initial.diseaseName.isNotBlank()) }
    var customDiseaseText by remember { mutableStateOf(if (initial.diseaseName !in HEALTH_DISEASE_OPTIONS) initial.diseaseName else "") }
    var ageWeeksStr by remember { mutableStateOf("") }
    var weightKgStr by remember { mutableStateOf("") }
    var selectedBoarId by remember { mutableStateOf<Long?>(null) }

    val boars = remember(activePigs) { activePigs.filter { it.sex.equals("M", true) } }
    val eligiblePigs = remember(eventType, activePigs) {
        if (eventType == "Gilt/Sow Serviced") activePigs.filter { it.sex.equals("F", true) } else activePigs
    }
    val pigById = remember(activePigs) { activePigs.associateBy { it.id } }

    val scopeOptions = remember(selectedPigIds) {
        if (selectedPigIds.size > 1) listOf("Selected Pigs", "Single Pig", "Category", "Herd")
        else listOf("Single Pig", "Category", "Herd")
    }

    // Pre-fill age if single pig selected
    LaunchedEffect(selectedPigId) {
        val selectedPig = activePigs.find { it.id == selectedPigId }
        if (selectedPig != null) {
            val ageMs = System.currentTimeMillis() - selectedPig.birth_date
            val weeks = (ageMs / (1000L * 60 * 60 * 24 * 7)).toInt()
            if (ageWeeksStr.isBlank()) ageWeeksStr = maxOf(1, weeks).toString()
        }
    }

    val presetOptions = remember(eventType) {
        if (eventType in listOf("Vaccination", "Deworming", "Vitamin", "Treatment")) {
            SwineVaccinationProtocols.presetsForEventType(eventType)
        } else emptyList()
    }
    var selectedPresetLabel by remember { mutableStateOf("Choose preset (optional)") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(title, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Target Scope Dropdown
                StringDropdownSelector(
                    label = "Target Scope *",
                    options = scopeOptions,
                    selectedOption = targetScope,
                    onSelect = { targetScope = it }
                )

                if (targetScope == "Selected Pigs") {
                    val tagsPreview = selectedPigIds.take(6).mapNotNull { pigById[it]?.tag_number?.let { t -> "#$t" } }.joinToString(", ")
                    val more = if (selectedPigIds.size > 6) " +${selectedPigIds.size - 6} more" else ""
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFF4CAF50).copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, Color(0xFF4CAF50).copy(alpha = 0.5f))
                    ) {
                        Column(Modifier.fillMaxWidth().padding(10.dp)) {
                            Text(
                                "Applying to ${selectedPigIds.size} selected pig(s)",
                                color = Color(0xFF4CAF50),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(tagsPreview + more, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                        }
                    }
                }

                if (targetScope == "Single Pig" && eligiblePigs.isNotEmpty()) {
                    Text(
                        if (eventType == "Gilt/Sow Serviced") "Select Female Sow/Gilt *" else "Select Animal *",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                    DropdownSelector(
                        label = "Select Pig",
                        options = eligiblePigs.map {
                            it.id to "Tag #${it.tag_number} (${it.breed} • ${if (it.sex.equals("F", true)) "Sow/Gilt" else "Boar"})"
                        },
                        selectedId = if (eligiblePigs.any { it.id == selectedPigId }) selectedPigId!! else eligiblePigs.first().id,
                        onSelect = { selectedPigId = it }
                    )
                } else if (targetScope == "Single Pig" && eventType == "Gilt/Sow Serviced" && eligiblePigs.isEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Warning, null, tint = Color(0xFFFF9800), modifier = Modifier.size(16.dp))
                        Text("No female pigs (Sows / Gilts) in active herd to service.", color = Color(0xFFFF9800), fontSize = 12.sp)
                    }
                }

                if (targetScope == "Category") {
                    StringDropdownSelector(
                        label = "Select Pig Category *",
                        options = listOf("Piglets", "Weaners", "Growers", "Finishers", "Sows", "Gilts", "Boars"),
                        selectedOption = targetCategory,
                        onSelect = { targetCategory = it }
                    )
                }

                // Event Type Dropdown
                StringDropdownSelector(
                    label = "Event Type / Purpose *",
                    options = listOf("Treatment", "Vaccination", "Deworming", "Checkup", "Vitamin", "Gilt/Sow Serviced", "Mortality / Death"),
                    selectedOption = eventType,
                    onSelect = { presetType ->
                        eventType = presetType
                        selectedPresetLabel = "Choose preset (optional)"
                        if (presetType == "Gilt/Sow Serviced") {
                            product = "Breeding / Insemination"
                            diseaseName = "Reproduction / Servicing"
                            isCustomDisease = false
                        } else if (presetType == "Mortality / Death") {
                            product = "Death / Culling Record"
                            diseaseName = "African Swine Fever"
                            isCustomDisease = false
                        }
                    }
                )

                // Quick Vaccine / Protocol Preset Picker
                if (presetOptions.isNotEmpty()) {
                    StringDropdownSelector(
                        label = "Quick Vaccine / Protocol Preset",
                        options = presetOptions.map { it.label },
                        selectedOption = selectedPresetLabel,
                        onSelect = { chosenLabel ->
                            val preset = presetOptions.find { it.label == chosenLabel } ?: return@StringDropdownSelector
                            selectedPresetLabel = chosenLabel
                            product = preset.productName
                            dosage = preset.dosage
                            route = preset.route
                            withdrawalDaysStr = preset.withdrawalDays.toString()
                            repeatIntervalDaysStr = if (preset.repeatIntervalDays > 0) preset.repeatIntervalDays.toString() else ""
                            if (preset.diseaseName in HEALTH_DISEASE_OPTIONS) {
                                isCustomDisease = false
                                diseaseName = preset.diseaseName
                            } else {
                                isCustomDisease = true
                                customDiseaseText = preset.diseaseName
                            }
                            if (notes.isBlank() && preset.noteHint.isNotBlank()) {
                                notes = preset.noteHint
                            }
                        }
                    )
                }

                // Disease / Diagnosis Dropdown
                StringDropdownSelector(
                    label = "Disease / Condition / Diagnosis *",
                    options = HEALTH_DISEASE_OPTIONS,
                    selectedOption = if (isCustomDisease) "Other / Custom" else diseaseName,
                    onSelect = { selected ->
                        if (selected == "Other / Custom") {
                            isCustomDisease = true
                        } else {
                            isCustomDisease = false
                            diseaseName = selected
                        }
                    }
                )

                if (isCustomDisease) {
                    FormField("Custom Disease Name", customDiseaseText, { customDiseaseText = it }, placeholder = "Type disease diagnosis...")
                }

                FormField("Product / Medication Description *", product, { product = it }, placeholder = "e.g. Parvovirus Vaccine, Oxytetracycline 20%")

                if (eventType == "Gilt/Sow Serviced" && boars.isNotEmpty()) {
                    Text("Servicing Boar (Optional for AI)", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                    DropdownSelector(
                        label = "Select Boar",
                        options = listOf(-1L to "Artificial Insemination (AI)") + boars.map { it.id to "Boar Tag #${it.tag_number}" },
                        selectedId = selectedBoarId ?: -1L,
                        onSelect = { selectedBoarId = if (it == -1L) null else it }
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) { FormField("Dosage", dosage, { dosage = it }, placeholder = "e.g. 2ml/pig") }
                    Box(Modifier.weight(1f)) {
                        StringDropdownSelector(
                            label = "Route",
                            options = HEALTH_ROUTE_OPTIONS,
                            selectedOption = route,
                            onSelect = { route = it }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) { FormField("Age (Weeks)", ageWeeksStr, { ageWeeksStr = it }, keyboardType = KeyboardType.Number) }
                    Box(Modifier.weight(1f)) { FormField("Weight (kg)", weightKgStr, { weightKgStr = it }, keyboardType = KeyboardType.Number) }
                }

                FormField("Withdrawal Period (Days)", withdrawalDaysStr, { withdrawalDaysStr = it.filter { c -> c.isDigit() } }, keyboardType = KeyboardType.Number)

                // Repeat interval — shown for Deworming, Vaccination, Vitamin
                if (eventType in listOf("Deworming", "Vaccination", "Vitamin")) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFF4CAF50).copy(alpha = 0.1f),
                        border = BorderStroke(1.dp, Color(0xFF4CAF50).copy(alpha = 0.35f))
                    ) {
                        Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Default.Refresh, null, tint = Color(0xFF4CAF50), modifier = Modifier.size(14.dp))
                                Text("Repeat Schedule (optional)", color = Color(0xFF4CAF50), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            FormField(
                                label = "Repeat Every (Days)",
                                value = repeatIntervalDaysStr,
                                onValueChange = { repeatIntervalDaysStr = it.filter { c -> c.isDigit() } },
                                placeholder = "e.g. 90 for quarterly, 180 for 6-mo",
                                keyboardType = KeyboardType.Number
                            )
                            val repeatInt = repeatIntervalDaysStr.toIntOrNull() ?: 0
                            if (repeatInt > 0) {
                                Text(
                                    "A reminder alert will be scheduled in $repeatInt days for the next ${eventType.lowercase(Locale.ROOT)} booster.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) { FormField("Total Cost (KSh)", costStr, { costStr = it }, keyboardType = KeyboardType.Number) }
                    Box(Modifier.weight(1f)) { FormField("Vet / Operator", vetName, { vetName = it }, placeholder = "Dr. John / Self") }
                }

                FormField("Notes / Clinical Symptoms", notes, { notes = it }, placeholder = "Batch no., vaccine brand, or notes...")
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val finalDisease = if (isCustomDisease) customDiseaseText.ifBlank { "Routine Check / Treatment" } else diseaseName
                    val finalProduct = product.ifBlank { "$eventType - $finalDisease" }
                    val effectivePigId = if (targetScope == "Single Pig") {
                        if (eligiblePigs.any { it.id == selectedPigId }) selectedPigId else eligiblePigs.firstOrNull()?.id
                    } else null

                    if (targetScope == "Single Pig" && eligiblePigs.isEmpty()) {
                        Toast.makeText(context, "No pigs available in herd for this event", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    if (targetScope == "Selected Pigs" && selectedPigIds.isEmpty()) {
                        Toast.makeText(context, "No target pigs selected", Toast.LENGTH_SHORT).show()
                        return@Button
                    }

                    onSubmit(
                        HealthEventSubmission(
                            targetScope = targetScope,
                            effectivePigId = effectivePigId,
                            targetPigIds = if (targetScope == "Selected Pigs") selectedPigIds else null,
                            targetCategory = if (targetScope == "Category") targetCategory else null,
                            eventType = eventType,
                            diseaseName = finalDisease,
                            product = finalProduct,
                            dosage = dosage.ifBlank { "Standard Dose" },
                            route = route,
                            withdrawalDays = withdrawalDaysStr.toIntOrNull() ?: 0,
                            repeatIntervalDays = repeatIntervalDaysStr.toIntOrNull() ?: 0,
                            cost = costStr.toDoubleOrNull() ?: 0.0,
                            vetName = vetName.ifBlank { "Farm Operator" },
                            notes = notes,
                            ageWeeks = ageWeeksStr.toIntOrNull(),
                            weightKg = weightKgStr.toDoubleOrNull(),
                            boarId = selectedBoarId
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4CAF50))
            ) { Text("Save Event") }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    )
}

@Composable
fun ScheduleItemCard(
    item: SmartScheduleItem,
    dateFormat: SimpleDateFormat,
    now: Long,
    onLogBooster: (() -> Unit)? = null
) {
    val todayStart = AutoFeedingEngine.dayStartMs(now)
    val dueStart = AutoFeedingEngine.dayStartMs(item.dueDateMs)
    val daysUntil = ((dueStart - todayStart) / 86_400_000L).toInt()
    val isPast = daysUntil < 0
    val isUrgent = daysUntil in 0..3
    val isSoon = daysUntil in 4..7

    val borderColor = when {
        isPast -> Color(0xFFFF5252)
        isUrgent -> Color(0xFFFF9800)
        isSoon -> Color(0xFFFFC107)
        else -> Color(0xFF4CAF50)
    }
    val statusText = when {
        isPast -> "OVERDUE ${-daysUntil}d"
        daysUntil == 0 -> "DUE TODAY"
        else -> "In ${daysUntil}d"
    }

    val typeIcon = when (item.type.lowercase(Locale.ROOT)) {
        "vaccination" -> Icons.Default.Vaccines
        "deworming" -> Icons.Default.BugReport
        "vitamin" -> Icons.Default.LocalPharmacy
        "heat check" -> Icons.Default.Favorite
        "farrowing", "farrowing expected" -> Icons.Default.ChildFriendly
        else -> Icons.Default.MedicalServices
    }

    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = borderColor.copy(alpha = 0.08f)),
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(typeIcon, null, tint = borderColor, modifier = Modifier.size(26.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.type, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text(item.label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, maxLines = 2)
                    Text(item.pigTag, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                    if (item.intervalDays > 0) {
                        Text("Every ${item.intervalDays} days", color = Color(0xFF4CAF50), fontSize = 10.sp, fontWeight = FontWeight.Medium)
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(dateFormat.format(Date(item.dueDateMs)), color = MaterialTheme.colorScheme.onSurface, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Surface(shape = RoundedCornerShape(6.dp), color = borderColor.copy(alpha = 0.18f)) {
                        Text(statusText, color = borderColor, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                }
            }
            if (onLogBooster != null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Button(
                        onClick = onLogBooster,
                        colors = ButtonDefaults.buttonColors(containerColor = if (isPast) Color(0xFFD32F2F) else Color(0xFF2E7D32)),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text("Log Booster", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
