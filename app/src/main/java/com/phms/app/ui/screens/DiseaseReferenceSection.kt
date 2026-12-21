package com.phms.app.ui.screens

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.phms.app.R
import com.phms.app.domain.engine.DiseaseCategory
import com.phms.app.domain.engine.DiseaseSeverity
import com.phms.app.domain.engine.PigDiseaseDatabase
import com.phms.app.domain.engine.PigDiseaseInfo
import java.util.Locale

@DrawableRes
fun diseaseDrawableForId(id: String): Int? = when (id) {
    "asf" -> R.drawable.disease_asf
    "csf" -> R.drawable.disease_csf
    "fmd" -> R.drawable.disease_fmd
    "prrs" -> R.drawable.disease_prrs
    "pcv2" -> R.drawable.disease_pcv2
    "parvo" -> R.drawable.disease_parvo
    "swine_flu" -> R.drawable.disease_swine_flu
    "erysipelas" -> R.drawable.disease_erysipelas
    "mycoplasma" -> R.drawable.disease_mycoplasma
    "app" -> R.drawable.disease_app
    "ecoli_scours" -> R.drawable.disease_ecoli_scours
    "clostridial" -> R.drawable.disease_clostridial
    "greasy_pig" -> R.drawable.disease_greasy_pig
    "swine_dysentery" -> R.drawable.disease_swine_dysentery
    "leptospirosis" -> R.drawable.disease_leptospirosis
    "atrophic_rhinitis" -> R.drawable.disease_atrophic_rhinitis
    "mma" -> R.drawable.disease_mma
    "foot_rot" -> R.drawable.disease_foot_rot
    "coccidiosis" -> R.drawable.disease_coccidiosis
    "worms" -> R.drawable.disease_worms
    "mange" -> R.drawable.disease_mange
    "lice" -> R.drawable.disease_lice
    "anemia" -> R.drawable.disease_anemia
    "salt_poisoning" -> R.drawable.disease_salt_poisoning
    "mycotoxin" -> R.drawable.disease_mycotoxin
    else -> null
}

@Composable
fun DiseasesTabContent(
    onLogFromDisease: (PigDiseaseInfo) -> Unit,
    onOpenVaccineProtocol: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(DiseaseCategory.ALL) }
    var notifiableOnly by remember { mutableStateOf(false) }
    var selectedDisease by remember { mutableStateOf<PigDiseaseInfo?>(null) }

    val quickSymptomChips = remember {
        listOf("Diarrhea", "Cough", "Blisters", "Purple", "Lameness", "Abortion", "Itching", "Pale")
    }

    val filteredDiseases = remember(selectedCategory, notifiableOnly, searchQuery) {
        PigDiseaseDatabase.filter(selectedCategory, notifiableOnly, searchQuery)
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        // Search & Quick Symptom Matcher
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = {
                    Text(
                        "Search disease, symptom (e.g. bloody diarrhea, cough)...",
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = { Icon(Icons.Default.Search, null, tint = Color(0xFF4CAF50)) },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Clear, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color(0xFF4CAF50),
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface
                )
            )
        }

        // Quick symptom shortcut chips
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Symptom:", fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
                quickSymptomChips.forEach { sym ->
                    val active = searchQuery.equals(sym, ignoreCase = true)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (active) Color(0xFF2E7D32) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, if (active) Color(0xFF4CAF50) else MaterialTheme.colorScheme.outline),
                        modifier = Modifier.clickable { searchQuery = if (active) "" else sym }
                    ) {
                        Text(
                            sym,
                            fontSize = 10.5.sp,
                            color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        // Category + Notifiable filters
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DiseaseCategory.entries.forEach { cat ->
                    val count = if (cat == DiseaseCategory.ALL) {
                        PigDiseaseDatabase.diseases.size
                    } else {
                        PigDiseaseDatabase.diseases.count { it.category == cat }
                    }
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text("${cat.label} ($count)", fontSize = 11.5.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF1B5E20),
                            selectedLabelColor = Color.White,
                            containerColor = MaterialTheme.colorScheme.surface,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
                FilterChip(
                    selected = notifiableOnly,
                    onClick = { notifiableOnly = !notifiableOnly },
                    label = { Text("Reportable", fontSize = 11.5.sp) },
                    leadingIcon = {
                        Icon(
                            Icons.Default.Warning,
                            null,
                            modifier = Modifier.size(14.dp),
                            tint = if (notifiableOnly) Color.White else Color(0xFFFF5252)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(0xFFB71C1C),
                        selectedLabelColor = Color.White,
                        containerColor = MaterialTheme.colorScheme.surface,
                        labelColor = Color(0xFFFF5252)
                    )
                )
            }
        }

        // Vet disclaimer strip
        item {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Row(
                    Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(Icons.Default.LocalHospital, null, tint = Color(0xFF4CAF50), modifier = Modifier.size(15.dp).padding(top = 1.dp))
                    Text(
                        PigDiseaseDatabase.VET_DISCLAIMER,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp,
                        lineHeight = 13.5.sp
                    )
                }
            }
        }

        if (filteredDiseases.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.SearchOff, null, tint = Color(0xFF4CAF50), modifier = Modifier.size(34.dp))
                        Text("No matching diseases found", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text("Try clearing filters or searching another symptom.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.5.sp)
                    }
                }
            }
        } else {
            items(filteredDiseases, key = { "dis_${it.id}" }) { disease ->
                DiseaseListCard(
                    disease = disease,
                    onClick = { selectedDisease = disease }
                )
            }
        }
    }

    selectedDisease?.let { disease ->
        DiseaseDetailDialog(
            disease = disease,
            onDismiss = { selectedDisease = null },
            onLogEvent = {
                selectedDisease = null
                onLogFromDisease(disease)
            },
            onOpenVaccineProtocol = { protocolId ->
                selectedDisease = null
                onOpenVaccineProtocol(protocolId)
            }
        )
    }
}

@Composable
private fun DiseaseSeverity.accentColor(): Color = when (this) {
    DiseaseSeverity.CRITICAL -> Color(0xFFFF5252)
    DiseaseSeverity.HIGH -> Color(0xFFFF9800)
    DiseaseSeverity.MODERATE -> Color(0xFF42A5F5)
}

@Composable
private fun DiseaseCategory.badgeColor(): Color = when (this) {
    DiseaseCategory.VIRAL -> Color(0xFFEF5350)
    DiseaseCategory.BACTERIAL -> Color(0xFFFFB74D)
    DiseaseCategory.PARASITIC -> Color(0xFFAB47BC)
    DiseaseCategory.NUTRITIONAL -> Color(0xFF26A69A)
    DiseaseCategory.ALL -> Color(0xFF4CAF50)
}

@Composable
private fun DiseaseHeroImage(
    disease: PigDiseaseInfo,
    heightDp: Int,
    modifier: Modifier = Modifier
) {
    val resId = diseaseDrawableForId(disease.id)
    val sevColor = disease.severity.accentColor()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(heightDp.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        if (resId != null) {
            Image(
                painter = painterResource(id = resId),
                contentDescription = disease.name,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.25f), Color.Transparent, Color.Black.copy(alpha = 0.55f))
                        )
                    )
            )
        } else {
            Column(
                Modifier.fillMaxSize().padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Default.MedicalInformation, null, tint = sevColor, modifier = Modifier.size(40.dp))
                Spacer(Modifier.height(4.dp))
                Text(disease.name, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }

        // Top badges
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
                .align(Alignment.TopStart),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(shape = RoundedCornerShape(6.dp), color = sevColor.copy(alpha = 0.92f)) {
                    Text(
                        disease.severity.label.uppercase(Locale.ROOT),
                        color = Color.White,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
                Surface(shape = RoundedCornerShape(6.dp), color = disease.category.badgeColor().copy(alpha = 0.9f)) {
                    Text(
                        disease.category.label.uppercase(Locale.ROOT),
                        color = Color.White,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (disease.isNotifiable) {
                    Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFB71C1C)) {
                        Text(
                            "REPORTABLE",
                            color = Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                if (disease.isZoonotic) {
                    Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFF6A1B9A)) {
                        Text(
                            "ZOONOTIC",
                            color = Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DiseaseListCard(
    disease: PigDiseaseInfo,
    onClick: () -> Unit
) {
    val sevColor = disease.severity.accentColor()
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, sevColor.copy(alpha = 0.55f))
    ) {
        Column(Modifier.fillMaxWidth()) {
            DiseaseHeroImage(disease = disease, heightDp = 155)
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            disease.name,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        if (disease.alias.isNotBlank()) {
                            Text(
                                "Also known as: ${disease.alias}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp
                            )
                        }
                    }
                    Icon(
                        Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    "Affected: ${disease.affectedStages}",
                    color = Color(0xFF4CAF50),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )

                Text(
                    disease.summary,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )

                // Key visual clue preview
                val firstSign = disease.signsAndSymptoms.firstOrNull()
                if (!firstSign.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = sevColor.copy(alpha = 0.08f)
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.Visibility, null, tint = sevColor, modifier = Modifier.size(14.dp))
                            Text(
                                "Key sign: $firstSign",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Signs • Cause • Prevention • Medication",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.5.sp
                    )
                    Text(
                        "Open Guide",
                        color = Color(0xFF4CAF50),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun DiseaseDetailDialog(
    disease: PigDiseaseInfo,
    onDismiss: () -> Unit,
    onLogEvent: () -> Unit,
    onOpenVaccineProtocol: (String) -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 20.dp),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(Modifier.fillMaxSize()) {
                // Top bar
                Surface(color = MaterialTheme.colorScheme.surface) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                disease.name,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (disease.alias.isNotBlank()) {
                                Text(
                                    disease.alias,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }

                // Scrollable body
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    DiseaseHeroImage(disease = disease, heightDp = 210)

                    Column(
                        Modifier.padding(horizontal = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (disease.isNotifiable) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFFB71C1C).copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, Color(0xFFFF5252))
                            ) {
                                Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Default.ReportProblem, null, tint = Color(0xFFFF5252), modifier = Modifier.size(18.dp))
                                    Text(
                                        "NOTIFIABLE DISEASE: Stop pig/pork movement and notify your county/state veterinarian immediately upon suspicion.",
                                        color = Color(0xFFFF8A80),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        lineHeight = 15.sp
                                    )
                                }
                            }
                        }

                        if (disease.isZoonotic) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFF6A1B9A).copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, Color(0xFFCE93D8))
                            ) {
                                Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Default.HealthAndSafety, null, tint = Color(0xFFCE93D8), modifier = Modifier.size(18.dp))
                                    Text(
                                        "ZOONOTIC RISK: Can infect humans! Wear gloves/boots and wash hands thoroughly after handling sick pigs or birth fluids.",
                                        color = Color(0xFFE1BEE7),
                                        fontSize = 11.sp,
                                        lineHeight = 15.sp
                                    )
                                }
                            }
                        }

                        Text(
                            "Affected Stages: ${disease.affectedStages}",
                            color = Color(0xFF4CAF50),
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                        Text(
                            disease.summary,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        )

                        // 1. Signs & Symptoms
                        DiseaseDetailSectionCard(
                            title = "Signs & Symptoms",
                            icon = Icons.Default.Visibility,
                            accent = Color(0xFFFF9800),
                            bullets = disease.signsAndSymptoms
                        )

                        // 2. Detailed Cause & Transmission
                        Card(
                            Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, Color(0xFF42A5F5).copy(alpha = 0.55f))
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Default.Science, null, tint = Color(0xFF42A5F5), modifier = Modifier.size(17.dp))
                                    Text("Detailed Cause & Transmission", color = Color(0xFF42A5F5), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                                Text("Cause:", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                                Text(disease.detailedCause, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, lineHeight = 16.5.sp)
                                Text("How It Spreads:", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                                Text(disease.transmission, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, lineHeight = 16.5.sp)
                            }
                        }

                        // 3. Prevention
                        DiseaseDetailSectionCard(
                            title = "Prevention & Biosecurity",
                            icon = Icons.Default.Shield,
                            accent = Color(0xFF4CAF50),
                            bullets = disease.prevention
                        )

                        // 4. Medication & Management
                        DiseaseDetailSectionCard(
                            title = "Medication & Management",
                            icon = Icons.Default.Medication,
                            accent = Color(0xFFAB47BC),
                            bullets = disease.medicationAndManagement,
                            footerNote = "Withdrawal Rule: ${disease.typicalWithdrawalNote}"
                        )

                        // 5. Urgent Vet Action Trigger
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFFF5252).copy(alpha = 0.1f),
                            border = BorderStroke(1.dp, Color(0xFFFF5252).copy(alpha = 0.65f))
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Default.Call, null, tint = Color(0xFFFF5252), modifier = Modifier.size(16.dp))
                                    Text("When to Call a Veterinarian", color = Color(0xFFFF5252), fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                                }
                                Text(disease.vetActionTrigger, color = MaterialTheme.colorScheme.onSurface, fontSize = 11.5.sp, lineHeight = 16.sp)
                            }
                        }

                        Spacer(Modifier.height(4.dp))
                    }
                }

                // Bottom action bar
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (disease.linkedProtocolId != null) {
                            OutlinedButton(
                                onClick = { onOpenVaccineProtocol(disease.linkedProtocolId) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, Color(0xFF4CAF50))
                            ) {
                                Icon(Icons.Default.Vaccines, null, tint = Color(0xFF4CAF50), modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Protocol", color = Color(0xFF4CAF50), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Button(
                            onClick = onLogEvent,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4CAF50)),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.MedicalServices, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(
                                if (disease.quickLogEventType == "Vaccination") "Log Vaccine"
                                else if (disease.quickLogEventType == "Deworming") "Log Deworming"
                                else "Log Treatment",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiseaseDetailSectionCard(
    title: String,
    icon: ImageVector,
    accent: Color,
    bullets: List<String>,
    footerNote: String? = null
) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f))
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(icon, null, tint = accent, modifier = Modifier.size(17.dp))
                Text(title, color = accent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
            bullets.forEach { bullet ->
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.Top) {
                    Text("•", color = accent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text(
                        bullet,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 12.sp,
                        lineHeight = 16.5.sp
                    )
                }
            }
            if (!footerNote.isNullOrBlank()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    footerNote,
                    color = Color(0xFFFFB74D),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 15.sp
                )
            }
        }
    }
}
