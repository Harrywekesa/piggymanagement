package com.phms.app.ui.screens

import android.app.DatePickerDialog
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.phms.app.data.local.entity.ExpenseEntity
import com.phms.app.data.local.entity.PenEntity
import com.phms.app.data.local.entity.PigEntity
import com.phms.app.domain.calculator.FarmExpenseCatalog
import com.phms.app.ui.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.*

data class ExpensePrefill(
    val category: String = "Building Materials",
    val itemName: String = "",
    val unit: String = "pcs",
    val scope: String = "Pig House / Pen"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpensesScreen(
    viewModel: MainViewModel,
    navController: NavController,
    initialCategory: String? = null
) {
    val context = LocalContext.current
    val expenses by viewModel.expenses.collectAsState()
    val pens by viewModel.pens.collectAsState()
    val pigs by viewModel.activePigs.collectAsState()
    val pnl by viewModel.pnlSummary.collectAsState()
    val pnlWindowDays by viewModel.pnlWindowDays.collectAsState()

    val initialTab = remember(initialCategory) {
        when {
            initialCategory.isNullOrBlank() -> "All"
            FarmExpenseCatalog.isBuildingCategory(initialCategory) -> "Building"
            FarmExpenseCatalog.isInputOrEquipmentCategory(initialCategory) -> "Inputs & Equip"
            initialCategory in FarmExpenseCatalog.filterTabs -> initialCategory
            else -> "All"
        }
    }

    var selectedCategory by remember(initialTab) { mutableStateOf(initialTab) }
    var searchQuery by remember { mutableStateOf("") }
    var showExpenseDialog by remember { mutableStateOf(false) }
    var editingExpense by remember { mutableStateOf<ExpenseEntity?>(null) }
    var pendingPrefill by remember { mutableStateOf<ExpensePrefill?>(null) }
    var expenseToDelete by remember { mutableStateOf<ExpenseEntity?>(null) }

    val dateFormat = remember { SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()) }
    val shortDateFormat = remember { SimpleDateFormat("d MMM yyyy", Locale.getDefault()) }

    val nowMs = System.currentTimeMillis()
    val cutoffMs = pnlWindowDays?.let { nowMs - it * 86_400_000L } ?: 0L

    val filteredExpenses = remember(expenses, selectedCategory, searchQuery, cutoffMs) {
        val q = searchQuery.trim()
        expenses.filter { exp ->
            val inPeriod = exp.date >= cutoffMs
            val matchesCat = FarmExpenseCatalog.matchesFilterTab(exp.category, selectedCategory)
            val matchesQuery = q.isEmpty() ||
                exp.category.contains(q, ignoreCase = true) ||
                exp.payee.contains(q, ignoreCase = true) ||
                exp.notes.orEmpty().contains(q, ignoreCase = true) ||
                exp.target_id.orEmpty().contains(q, ignoreCase = true) ||
                exp.target_scope.contains(q, ignoreCase = true)
            inPeriod && matchesCat && matchesQuery
        }
    }

    val filteredTotal = remember(filteredExpenses) {
        filteredExpenses.sumOf { exp ->
            val notes = exp.notes.orEmpty()
            val isLegacyDuplicateTag =
                (notes.contains("Additive:", true) && notes.contains(") added to ", true) && !notes.contains("(+")) ||
                    notes.startsWith("Health Event (", true) ||
                    notes.contains("Feed Batch:", true)
            if (isLegacyDuplicateTag) 0.0 else exp.amount
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(onClick = { navController.popBackStack() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onSurface)
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        "Expenses & Farm Inputs",
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "Building materials, nipple drinkers, equip & P&L",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Button(
                    onClick = {
                        editingExpense = null
                        pendingPrefill = ExpensePrefill(category = "Building Materials")
                        showExpenseDialog = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4CAF50)),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Expense", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Live P&L & Overhead Breakdown Summary Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                if (pnlWindowDays == null) "All-Time Profit & Loss" else "${pnlWindowDays}-Day Profit & Loss",
                                color = Color(0xFF4CAF50),
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(null to "All Time", 30 to "30 Days").forEach { (days, label) ->
                                    val selected = pnlWindowDays == days
                                    Surface(
                                        onClick = { viewModel.setDashboardPnLWindow(days) },
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (selected) Color(0xFF1B5E20) else MaterialTheme.colorScheme.surfaceVariant,
                                        border = BorderStroke(1.dp, if (selected) Color(0xFF4CAF50) else MaterialTheme.colorScheme.outline)
                                    ) {
                                        Text(
                                            label,
                                            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        ExpenseSummaryRow("Sales Revenue", "KSh ${(pnl?.totalRevenue ?: 0.0).toInt()}", Color(0xFF4CAF50))
                        ExpenseSummaryRow("Pig Purchases & Transport", "- KSh ${(pnl?.pigPurchasesCost ?: 0.0).toInt()}", Color(0xFFE57373))
                        ExpenseSummaryRow("Feed Purchases & Stock", "- KSh ${(pnl?.feedCost ?: 0.0).toInt()}", Color(0xFFE57373))
                        ExpenseSummaryRow("Health & Medications", "- KSh ${(pnl?.healthCost ?: 0.0).toInt()}", Color(0xFFE57373))
                        ExpenseSummaryRow("Building & Housing Materials", "- KSh ${(pnl?.buildingMaterialsCost ?: 0.0).toInt()}", Color(0xFFFFB74D))
                        ExpenseSummaryRow("Input Materials & Equipment", "- KSh ${(pnl?.inputMaterialsCost ?: 0.0).toInt()}", Color(0xFF4DD0E1))
                        ExpenseSummaryRow("Labor, Repairs & Utilities", "- KSh ${(pnl?.operationalOverheadsCost ?: 0.0).toInt()}", Color(0xFFE57373))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                        val net = (pnl?.netProfit ?: 0.0).toInt()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("NET PROFIT / LOSS", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                "${if (net >= 0) "+" else "-"}KSh ${kotlin.math.abs(net)}",
                                color = if (net >= 0) Color(0xFF4CAF50) else Color(0xFFFF5252),
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp
                            )
                        }
                    }
                }
            }

            // 2. Quick-Log Building & Input Material Buttons
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Quick Log Materials & Inputs",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QuickExpenseButton(
                            label = "+ Building Material",
                            icon = Icons.Default.Construction,
                            accent = Color(0xFFFFB74D),
                            onClick = {
                                editingExpense = null
                                pendingPrefill = ExpensePrefill(
                                    category = "Building Materials",
                                    itemName = "",
                                    unit = "bags",
                                    scope = "Pig House / Pen"
                                )
                                showExpenseDialog = true
                            }
                        )
                        QuickExpenseButton(
                            label = "+ Nipple Drinker / Input",
                            icon = Icons.Default.Plumbing,
                            accent = Color(0xFF4DD0E1),
                            onClick = {
                                editingExpense = null
                                pendingPrefill = ExpensePrefill(
                                    category = "Input Materials",
                                    itemName = "Nipple Drinkers",
                                    unit = "pcs",
                                    scope = "Pig House / Pen"
                                )
                                showExpenseDialog = true
                            }
                        )
                        QuickExpenseButton(
                            label = "+ Pen Repair",
                            icon = Icons.Default.Build,
                            accent = Color(0xFFFF8A65),
                            onClick = {
                                editingExpense = null
                                pendingPrefill = ExpensePrefill(
                                    category = "Repairs & Maintenance",
                                    itemName = "",
                                    unit = "pcs",
                                    scope = "Pig House / Pen"
                                )
                                showExpenseDialog = true
                            }
                        )
                        QuickExpenseButton(
                            label = "+ Labor / Utility",
                            icon = Icons.Default.Payments,
                            accent = Color(0xFF64B5F6),
                            onClick = {
                                editingExpense = null
                                pendingPrefill = ExpensePrefill(
                                    category = "Labor",
                                    itemName = "",
                                    unit = "days",
                                    scope = "Herd"
                                )
                                showExpenseDialog = true
                            }
                        )
                    }
                }
            }

            // 3. Search Bar
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = {
                        Text(
                            "Search cement, nipple drinkers, timber, hardware...",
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

            // 4. Category Filter Chips
            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FarmExpenseCatalog.filterTabs.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFF1B5E20),
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Recorded Entries (${filteredExpenses.size})",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFF4CAF50).copy(alpha = 0.14f)
                    ) {
                        Text(
                            "Total: KSh ${String.format(Locale.US, "%,.0f", filteredTotal)}",
                            color = Color(0xFF4CAF50),
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.5.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            if (filteredExpenses.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.ReceiptLong, contentDescription = null, tint = Color(0xFF4CAF50), modifier = Modifier.size(36.dp))
                            Text("No expenses match this filter", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                "Use the Quick Log buttons or '+ Add Expense' above to record building materials (cement, timber, mabati), nipple drinkers, troughs, labor, or other farm inputs.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            } else {
                items(filteredExpenses, key = { "exp_${it.id}" }) { exp ->
                    val notes = exp.notes.orEmpty()
                    val isLegacyDuplicateTag =
                        (notes.contains("Additive:", true) && notes.contains(") added to ", true) && !notes.contains("(+")) ||
                            notes.startsWith("Health Event (", true) ||
                            notes.contains("Feed Batch:", true)

                    val badgeColor = when {
                        FarmExpenseCatalog.isBuildingCategory(exp.category) -> Color(0xFFFFB74D)
                        FarmExpenseCatalog.isInputOrEquipmentCategory(exp.category) -> Color(0xFF4DD0E1)
                        exp.category.contains("Repair", true) -> Color(0xFFFF8A65)
                        exp.category.contains("Purchase", true) -> Color(0xFFFFD54F)
                        exp.category.contains("Health", true) || exp.category.equals("Medication", true) -> Color(0xFFE57373)
                        exp.category.equals("Feed", true) -> Color(0xFF81C784)
                        else -> Color(0xFF64B5F6)
                    }

                    val iconVec = when {
                        FarmExpenseCatalog.isBuildingCategory(exp.category) -> Icons.Default.Construction
                        FarmExpenseCatalog.isInputOrEquipmentCategory(exp.category) -> Icons.Default.Plumbing
                        exp.category.contains("Repair", true) -> Icons.Default.Build
                        exp.category.contains("Purchase", true) -> Icons.Default.Pets
                        exp.category.contains("Health", true) -> Icons.Default.MedicalServices
                        exp.category.equals("Feed", true) -> Icons.Default.Grass
                        exp.category.equals("Transport", true) -> Icons.Default.LocalShipping
                        else -> Icons.Default.Payments
                    }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !isLegacyDuplicateTag) {
                                editingExpense = exp
                                pendingPrefill = null
                                showExpenseDialog = true
                            },
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(badgeColor.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = iconVec,
                                    contentDescription = null,
                                    tint = badgeColor,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(exp.category, color = badgeColor, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    if (exp.payee.isNotBlank()) {
                                        Text("• ${exp.payee}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                if (notes.isNotBlank()) {
                                    Text(notes, color = MaterialTheme.colorScheme.onSurface, fontSize = 12.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(dateFormat.format(Date(exp.date)), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.5.sp)
                                    if (!exp.target_id.isNullOrBlank()) {
                                        Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFF1A2B3E)) {
                                            Text(
                                                exp.target_id,
                                                color = Color(0xFF90CAF9),
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                    if (isLegacyDuplicateTag) {
                                        Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFF2D2518)) {
                                            Text(
                                                "Excluded duplicate",
                                                color = Color(0xFFFFB74D),
                                                fontSize = 9.5.sp,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    "KSh ${String.format(Locale.US, "%,.0f", exp.amount)}",
                                    color = if (isLegacyDuplicateTag) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFFE57373),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Row {
                                    if (!isLegacyDuplicateTag) {
                                        IconButton(
                                            onClick = {
                                                editingExpense = exp
                                                pendingPrefill = null
                                                showExpenseDialog = true
                                            },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(Icons.Default.Edit, contentDescription = "Edit Expense", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
                                        }
                                    }
                                    IconButton(
                                        onClick = { expenseToDelete = exp },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete Expense", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showExpenseDialog) {
        AddOrEditExpenseDialog(
            editing = editingExpense,
            prefill = pendingPrefill,
            pens = pens,
            pigs = pigs,
            dateFormat = shortDateFormat,
            onDismiss = {
                showExpenseDialog = false
                editingExpense = null
            },
            onSave = { saved ->
                if (editingExpense != null) {
                    viewModel.updateExpense(saved)
                    Toast.makeText(context, "Expense updated & Net Profit recalculated", Toast.LENGTH_SHORT).show()
                } else {
                    viewModel.logExpense(
                        category = saved.category,
                        amount = saved.amount,
                        scope = saved.target_scope,
                        targetId = saved.target_id,
                        payee = saved.payee,
                        notes = saved.notes,
                        dateMs = saved.date
                    )
                    Toast.makeText(context, "Expense saved & Net Profit updated", Toast.LENGTH_SHORT).show()
                }
                showExpenseDialog = false
                editingExpense = null
            }
        )
    }

    if (expenseToDelete != null) {
        val target = expenseToDelete!!
        AlertDialog(
            onDismissRequest = { expenseToDelete = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Delete Expense Entry?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Remove '${target.category}: KSh ${target.amount.toInt()}' (${target.notes ?: target.payee}) from your expenses ledger? Net Profit will recalculate automatically.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteExpense(target.id)
                        expenseToDelete = null
                        Toast.makeText(context, "Expense removed", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE53935))
                ) {
                    Text("Delete", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { expenseToDelete = null }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }
}

@Composable
private fun QuickExpenseButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
            Text(label, color = accent, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun AddOrEditExpenseDialog(
    editing: ExpenseEntity?,
    prefill: ExpensePrefill?,
    pens: List<PenEntity>,
    pigs: List<PigEntity>,
    dateFormat: SimpleDateFormat,
    onDismiss: () -> Unit,
    onSave: (ExpenseEntity) -> Unit
) {
    val context = LocalContext.current
    val parsed = remember(editing?.id) { FarmExpenseCatalog.parseExpenseNotes(editing?.notes) }

    var category by remember(editing?.id, prefill) {
        mutableStateOf(editing?.category ?: prefill?.category ?: "Building Materials")
    }
    var itemName by remember(editing?.id, prefill) {
        mutableStateOf(parsed.itemName.ifBlank { prefill?.itemName ?: "" })
    }
    var quantityStr by remember(editing?.id) {
        mutableStateOf(parsed.quantity?.let { FarmExpenseCatalog.formatQuantity(it) } ?: "")
    }
    var unit by remember(editing?.id, prefill) {
        mutableStateOf(parsed.unit.ifBlank { prefill?.unit ?: "pcs" })
    }
    var unitPriceStr by remember(editing?.id) {
        mutableStateOf(parsed.unitPrice?.let { FarmExpenseCatalog.formatQuantity(it) } ?: "")
    }
    var amountStr by remember(editing?.id) {
        mutableStateOf(editing?.amount?.let { FarmExpenseCatalog.formatQuantity(it) } ?: "")
    }
    var payee by remember(editing?.id) {
        mutableStateOf(editing?.payee ?: "")
    }
    var scope by remember(editing?.id, prefill) {
        mutableStateOf(editing?.target_scope ?: prefill?.scope ?: "Pig House / Pen")
    }

    val penTargetOptions = remember(pens) {
        listOf("Main Pig House", "New Construction", "General Farm") +
            pens.map { it.name } +
            listOf("Custom House / Pen")
    }
    var selectedTarget by remember(editing?.id) {
        val existingTarget = editing?.target_id.orEmpty()
        mutableStateOf(
            when {
                existingTarget.isBlank() -> "Main Pig House"
                existingTarget in penTargetOptions -> existingTarget
                else -> "Custom House / Pen"
            }
        )
    }
    var customTargetText by remember(editing?.id) {
        val existingTarget = editing?.target_id.orEmpty()
        mutableStateOf(if (existingTarget.isNotBlank() && existingTarget !in penTargetOptions) existingTarget else "")
    }
    var selectedCategoryTarget by remember(editing?.id) {
        mutableStateOf(editing?.target_id ?: "Growers")
    }
    var selectedPigTag by remember(editing?.id, pigs) {
        mutableStateOf(editing?.target_id ?: pigs.firstOrNull()?.tag_number.orEmpty())
    }
    var extraNotes by remember(editing?.id) {
        mutableStateOf(parsed.extraNotes)
    }
    var expenseDateMs by remember(editing?.id) {
        mutableStateOf(editing?.date ?: System.currentTimeMillis())
    }
    var selectedPresetLabel by remember(category) { mutableStateOf("Pick common item (optional)") }

    val presets = remember(category) { FarmExpenseCatalog.presetsForCategory(category) }
    val allCategories = remember(category) {
        if (category in FarmExpenseCatalog.categoryOptions) FarmExpenseCatalog.categoryOptions
        else listOf(category) + FarmExpenseCatalog.categoryOptions
    }

    // Recompute total amount automatically whenever Quantity and Unit Price are both provided
    fun recalcTotalIfQtyAndPriceValid(qStr: String, uStr: String) {
        val q = qStr.toDoubleOrNull()
        val u = uStr.toDoubleOrNull()
        if (q != null && q > 0.0 && u != null && u > 0.0) {
            amountStr = FarmExpenseCatalog.formatQuantity(q * u)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                if (editing != null) "Edit Farm Expense" else "Record Farm Expense",
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                StringDropdownSelector(
                    label = "Expense Category *",
                    options = allCategories,
                    selectedOption = category,
                    onSelect = { chosen ->
                        category = chosen
                        selectedPresetLabel = "Pick common item (optional)"
                        if (FarmExpenseCatalog.isBuildingCategory(chosen) ||
                            FarmExpenseCatalog.isInputOrEquipmentCategory(chosen) ||
                            chosen.contains("Repair", ignoreCase = true)
                        ) {
                            scope = "Pig House / Pen"
                        }
                    }
                )

                if (presets.isNotEmpty()) {
                    StringDropdownSelector(
                        label = "Quick Material / Input Preset",
                        options = presets.map { "${it.name} (${it.defaultUnit})" },
                        selectedOption = selectedPresetLabel,
                        onSelect = { label ->
                            val match = presets.find { "${it.name} (${it.defaultUnit})" == label } ?: return@StringDropdownSelector
                            selectedPresetLabel = label
                            itemName = match.name
                            unit = match.defaultUnit
                            if (extraNotes.isBlank() && match.hint.isNotBlank()) {
                                extraNotes = match.hint
                            }
                        }
                    )
                }

                FormField(
                    label = "Item / Material Name *",
                    value = itemName,
                    onValueChange = { itemName = it },
                    placeholder = "e.g. Nipple Drinkers, Cement, Iron Sheets"
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) {
                        FormField(
                            label = "Quantity",
                            value = quantityStr,
                            onValueChange = {
                                val filtered = it.filter { ch -> ch.isDigit() || ch == '.' }
                                quantityStr = filtered
                                recalcTotalIfQtyAndPriceValid(filtered, unitPriceStr)
                            },
                            placeholder = "e.g. 8",
                            keyboardType = KeyboardType.Decimal
                        )
                    }
                    Box(Modifier.weight(1f)) {
                        StringDropdownSelector(
                            label = "Unit",
                            options = FarmExpenseCatalog.unitOptions,
                            selectedOption = unit,
                            onSelect = { unit = it }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) {
                        FormField(
                            label = "Unit Price (KSh)",
                            value = unitPriceStr,
                            onValueChange = {
                                val filtered = it.filter { ch -> ch.isDigit() || ch == '.' }
                                unitPriceStr = filtered
                                recalcTotalIfQtyAndPriceValid(quantityStr, filtered)
                            },
                            placeholder = "e.g. 350",
                            keyboardType = KeyboardType.Decimal
                        )
                    }
                    Box(Modifier.weight(1f)) {
                        FormField(
                            label = "Total Spent (KSh) *",
                            value = amountStr,
                            onValueChange = { amountStr = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            placeholder = "e.g. 2800",
                            keyboardType = KeyboardType.Decimal
                        )
                    }
                }

                FormField(
                    label = "Paid To / Hardware / Agrovet",
                    value = payee,
                    onValueChange = { payee = it },
                    placeholder = "e.g. Kitale Hardware, Agrovet"
                )

                // Scope & Pig House / Pen target
                StringDropdownSelector(
                    label = "Used For (Scope)",
                    options = listOf("Pig House / Pen", "Herd", "Category", "Single Pig"),
                    selectedOption = scope,
                    onSelect = { scope = it }
                )

                when (scope) {
                    "Pig House / Pen" -> {
                        StringDropdownSelector(
                            label = "Pig House / Pen Location",
                            options = penTargetOptions,
                            selectedOption = selectedTarget,
                            onSelect = { selectedTarget = it }
                        )
                        if (selectedTarget == "Custom House / Pen") {
                            FormField(
                                label = "Custom Pen / House Name",
                                value = customTargetText,
                                onValueChange = { customTargetText = it },
                                placeholder = "e.g. Grower Wing B, Borehole"
                            )
                        }
                    }
                    "Category" -> {
                        StringDropdownSelector(
                            label = "Pig Category",
                            options = listOf("Piglets", "Weaners", "Growers", "Finishers", "Sows", "Gilts", "Boars"),
                            selectedOption = selectedCategoryTarget,
                            onSelect = { selectedCategoryTarget = it }
                        )
                    }
                    "Single Pig" -> {
                        if (pigs.isNotEmpty()) {
                            StringDropdownSelector(
                                label = "Select Pig Tag",
                                options = pigs.map { it.tag_number },
                                selectedOption = selectedPigTag.ifBlank { pigs.first().tag_number },
                                onSelect = { selectedPigTag = it }
                            )
                        }
                    }
                }

                // Purchase Date picker row
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Purchase Date: ${dateFormat.format(Date(expenseDateMs))}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                        TextButton(
                            onClick = {
                                val cal = Calendar.getInstance().apply { timeInMillis = expenseDateMs }
                                DatePickerDialog(
                                    context,
                                    { _, year, month, dayOfMonth ->
                                        val picked = Calendar.getInstance().apply {
                                            set(year, month, dayOfMonth, 12, 0, 0)
                                            set(Calendar.MILLISECOND, 0)
                                        }
                                        expenseDateMs = picked.timeInMillis.coerceAtMost(System.currentTimeMillis())
                                    },
                                    cal.get(Calendar.YEAR),
                                    cal.get(Calendar.MONTH),
                                    cal.get(Calendar.DAY_OF_MONTH)
                                ).apply {
                                    datePicker.maxDate = System.currentTimeMillis()
                                }.show()
                            },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                        ) {
                            Icon(Icons.Default.CalendarMonth, null, tint = Color(0xFF4CAF50), modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Pick Date", color = Color(0xFF4CAF50), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0 to "Today", 1 to "Yesterday", 7 to "7d ago").forEach { (daysAgo, lbl) ->
                            val dayCal = Calendar.getInstance().apply {
                                add(Calendar.DAY_OF_YEAR, -daysAgo)
                            }
                            Surface(
                                onClick = { expenseDateMs = dayCal.timeInMillis },
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    lbl,
                                    fontSize = 10.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                FormField(
                    label = "Additional Notes (optional)",
                    value = extraNotes,
                    onValueChange = { extraNotes = it },
                    placeholder = "e.g. Receipt #104, concrete floor wing"
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val qty = quantityStr.toDoubleOrNull()
                    val unitP = unitPriceStr.toDoubleOrNull()
                    val amt = amountStr.toDoubleOrNull()
                        ?: if (qty != null && qty > 0.0 && unitP != null && unitP > 0.0) qty * unitP else 0.0

                    if (amt <= 0.0) {
                        Toast.makeText(context, "Enter a valid expense amount", Toast.LENGTH_SHORT).show()
                        return@Button
                    }

                    val resolvedTargetId = when (scope) {
                        "Pig House / Pen" -> if (selectedTarget == "Custom House / Pen") customTargetText.trim().ifBlank { "Pig House" } else selectedTarget
                        "Category" -> selectedCategoryTarget
                        "Single Pig" -> selectedPigTag.ifBlank { null }
                        else -> null
                    }

                    val formattedNotes = FarmExpenseCatalog.formatExpenseNotes(
                        itemName = itemName,
                        quantity = qty,
                        unit = unit,
                        unitPrice = unitP,
                        extraNotes = extraNotes,
                        fallbackCategory = category
                    )

                    val entity = (editing ?: ExpenseEntity(
                        category = category,
                        amount = amt,
                        date = expenseDateMs
                    )).copy(
                        category = category,
                        amount = amt,
                        date = expenseDateMs,
                        target_scope = scope,
                        target_id = resolvedTargetId,
                        payee = payee.trim().ifBlank { category },
                        notes = formattedNotes
                    )
                    onSave(entity)
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4CAF50))
            ) {
                Text(if (editing != null) "Update Expense" else "Save Expense", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}

@Composable
private fun ExpenseSummaryRow(label: String, value: String, color: Color) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.5.sp)
        Text(value, color = color, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
    }
}
