package com.phms.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import com.phms.app.ui.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpensesScreen(viewModel: MainViewModel, navController: NavController) {
    val context = LocalContext.current
    val expenses by viewModel.expenses.collectAsState()
    val pnl by viewModel.pnlSummary.collectAsState()
    val pnlWindowDays by viewModel.pnlWindowDays.collectAsState()

    var selectedCategory by remember { mutableStateOf("All") }
    var showAddDialog by remember { mutableStateOf(false) }
    var expenseToDelete by remember { mutableStateOf<ExpenseEntity?>(null) }

    val dateFormat = remember { SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()) }

    val categoryOptions = listOf(
        "Labor", "Equipment", "Utilities", "Transport",
        "Housing", "Health & Vet", "Feed", "Purchase", "Misc"
    )
    val filterTabs = listOf("All", "Purchase", "Feed", "Health & Vet", "Labor", "Equipment", "Utilities", "Transport", "Misc")

    val nowMs = System.currentTimeMillis()
    val cutoffMs = pnlWindowDays?.let { nowMs - it * 86_400_000L } ?: 0L

    val filteredExpenses = remember(expenses, selectedCategory, cutoffMs) {
        expenses.filter { exp ->
            val inPeriod = exp.date >= cutoffMs
            val matchesCat = when (selectedCategory) {
                "All" -> true
                "Purchase" -> exp.category.equals("Purchase", true) || exp.category.equals("Pig Purchase", true)
                "Health & Vet" -> exp.category.contains("Health", true) || exp.category.equals("Medication", true)
                else -> exp.category.equals(selectedCategory, true)
            }
            inPeriod && matchesCat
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
                        "Expenses & Finances",
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "Purchases, feed, meds & costs",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Button(
                    onClick = { showAddDialog = true },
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
            // 1. Live P&L Breakdown Summary Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        ExpenseSummaryRow("Labor & Other Overheads", "- KSh ${(pnl?.overheadsCost ?: 0.0).toInt()}", Color(0xFFE57373))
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

            // 2. Category Filter Chips
            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    filterTabs.forEach { cat ->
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
                Text(
                    "Recorded Expense Entries (${filteredExpenses.size})",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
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
                            Text("Tap '+ Add Expense' above to record labor, repairs, transport, water, or other farm costs.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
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
                        exp.category.contains("Purchase", true) -> Color(0xFFFFB74D)
                        exp.category.contains("Health", true) || exp.category.equals("Medication", true) -> Color(0xFFE57373)
                        exp.category.equals("Feed", true) -> Color(0xFF81C784)
                        else -> Color(0xFF64B5F6)
                    }

                    Card(
                        modifier = Modifier.fillMaxWidth(),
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
                                    imageVector = when {
                                        exp.category.contains("Purchase", true) -> Icons.Default.Pets
                                        exp.category.contains("Health", true) -> Icons.Default.MedicalServices
                                        exp.category.equals("Feed", true) -> Icons.Default.Grass
                                        else -> Icons.Default.Payments
                                    },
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

    if (showAddDialog) {
        var category by remember { mutableStateOf("Labor") }
        var amountStr by remember { mutableStateOf("") }
        var payee by remember { mutableStateOf("") }
        var notes by remember { mutableStateOf("") }
        var scope by remember { mutableStateOf("Herd") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Record Farm Expense", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    StringDropdownSelector(
                        label = "Expense Category *",
                        options = categoryOptions,
                        selectedOption = category,
                        onSelect = { category = it }
                    )
                    FormField(
                        label = "Amount Spent (KSh) *",
                        value = amountStr,
                        onValueChange = { amountStr = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        placeholder = "e.g. 1500",
                        keyboardType = KeyboardType.Number
                    )
                    FormField(
                        label = "Paid To / Supplier",
                        value = payee,
                        onValueChange = { payee = it },
                        placeholder = "e.g. Farm attendant, Vet agrovet"
                    )
                    StringDropdownSelector(
                        label = "Scope",
                        options = listOf("Herd", "Category", "Single Pig"),
                        selectedOption = scope,
                        onSelect = { scope = it }
                    )
                    FormField(
                        label = "Description / Notes",
                        value = notes,
                        onValueChange = { notes = it },
                        placeholder = "e.g. Casual labor, cement, dewormer bottle"
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amt = amountStr.toDoubleOrNull() ?: 0.0
                        if (amt <= 0.0) {
                            Toast.makeText(context, "Enter a valid expense amount", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        viewModel.logExpense(
                            category = category,
                            amount = amt,
                            scope = scope,
                            targetId = null,
                            payee = payee.trim().ifBlank { category },
                            notes = notes.trim().ifBlank { "$category expense" }
                        )
                        Toast.makeText(context, "Expense saved & Net Profit updated", Toast.LENGTH_SHORT).show()
                        showAddDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4CAF50))
                ) {
                    Text("Save Expense", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showAddDialog = false }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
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
private fun ExpenseSummaryRow(label: String, value: String, color: Color) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.5.sp)
        Text(value, color = color, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
    }
}
