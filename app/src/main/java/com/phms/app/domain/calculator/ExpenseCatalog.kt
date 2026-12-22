package com.phms.app.domain.calculator

import java.util.Locale
import kotlin.math.abs

data class ExpenseItemPreset(
    val category: String,
    val name: String,
    val defaultUnit: String,
    val hint: String = ""
)

data class ParsedExpenseDetails(
    val itemName: String = "",
    val quantity: Double? = null,
    val unit: String = "pcs",
    val unitPrice: Double? = null,
    val extraNotes: String = ""
)

object FarmExpenseCatalog {

    val categoryOptions: List<String> = listOf(
        "Building Materials",
        "Input Materials",
        "Repairs & Maintenance",
        "Equipment",
        "Labor",
        "Utilities",
        "Transport",
        "Housing",
        "Health & Vet",
        "Feed",
        "Purchase",
        "Misc"
    )

    val filterTabs: List<String> = listOf(
        "All",
        "Building",
        "Inputs & Equip",
        "Repairs",
        "Labor",
        "Utilities",
        "Transport",
        "Feed",
        "Health & Vet",
        "Purchase",
        "Misc"
    )

    val unitOptions: List<String> = listOf(
        "pcs",
        "bags",
        "sheets",
        "kg",
        "litres",
        "meters",
        "rolls",
        "lorries",
        "loads",
        "packs",
        "days"
    )

    val presets: List<ExpenseItemPreset> = listOf(
        // Building & Pig House Construction Materials
        ExpenseItemPreset("Building Materials", "Cement (50kg Bag)", "bags", "Floor, walls & foundation"),
        ExpenseItemPreset("Building Materials", "Iron Sheets (Mabati)", "sheets", "Roofing sheets"),
        ExpenseItemPreset("Building Materials", "Timber / Poles / Posts", "pcs", "Roof trusses, framing & partitions"),
        ExpenseItemPreset("Building Materials", "Sand / Ballast / Gravel", "lorries", "Concrete & floor slab"),
        ExpenseItemPreset("Building Materials", "Bricks / Building Blocks", "pcs", "Pen walls & perimeter"),
        ExpenseItemPreset("Building Materials", "Wire Mesh / Weld Mesh", "rolls", "Pen gates & ventilation"),
        ExpenseItemPreset("Building Materials", "Steel Gates / Hinges / Latches", "pcs", "Pen doors & locks"),
        ExpenseItemPreset("Building Materials", "Nails / Roofing Screws", "kg", "Framing & roofing fasteners"),
        ExpenseItemPreset("Building Materials", "PVC Pipes & Plumbing Fittings", "pcs", "Water supply & drainage"),
        ExpenseItemPreset("Building Materials", "Concrete Slats / Flooring", "pcs", "Slatted drainage floor"),
        ExpenseItemPreset("Building Materials", "Wood Preservative / Paint", "litres", "Timber & wall protection"),
        ExpenseItemPreset("Building Materials", "Mason / Carpenter Labor", "days", "Pig house construction work"),

        // Farm Input Materials & Pen Equipment
        ExpenseItemPreset("Input Materials", "Nipple Drinkers", "pcs", "Automatic pig waterers"),
        ExpenseItemPreset("Input Materials", "Bite Drinkers / Water Bowls", "pcs", "Pen drinking bowls"),
        ExpenseItemPreset("Input Materials", "Feeding Troughs", "pcs", "Concrete / metal / plastic troughs"),
        ExpenseItemPreset("Input Materials", "Creep Feeders (Piglets)", "pcs", "Nursery & farrowing creep box"),
        ExpenseItemPreset("Input Materials", "Water Tank / Gutter / Pipe", "pcs", "Clean water storage"),
        ExpenseItemPreset("Input Materials", "Heat Lamp / Infrared Bulb", "pcs", "Newborn piglet warming"),
        ExpenseItemPreset("Input Materials", "Disinfectant / Footbath / Lime", "litres", "Biosecurity & pen sanitation"),
        ExpenseItemPreset("Input Materials", "Sawdust / Straw Bedding", "bags", "Dry pen & farrowing bedding"),
        ExpenseItemPreset("Input Materials", "Ear Tags & Applicator", "packs", "Pig ID tagging"),
        ExpenseItemPreset("Input Materials", "Syringes & Needles", "packs", "Dosing & vaccination supplies"),
        ExpenseItemPreset("Input Materials", "Weighing Scale (Digital/Hanging)", "pcs", "Growth & market weight tracking"),
        ExpenseItemPreset("Input Materials", "Wheelbarrow / Shovel / Scraper", "pcs", "Daily manure & feed handling"),

        // Repairs & Maintenance
        ExpenseItemPreset("Repairs & Maintenance", "Nipple / Pipe Leak Repair", "pcs", "Drinker & line replacement"),
        ExpenseItemPreset("Repairs & Maintenance", "Gate / Welding Repair", "pcs", "Broken latch or pen bars"),
        ExpenseItemPreset("Repairs & Maintenance", "Roof / Mabati Patch", "sheets", "Leak & storm repair"),
        ExpenseItemPreset("Repairs & Maintenance", "Floor Concrete Patch", "bags", "Resurfacing worn floor"),

        // Legacy Equipment alias presets
        ExpenseItemPreset("Equipment", "Nipple Drinkers", "pcs", "Automatic waterers"),
        ExpenseItemPreset("Equipment", "Feeding Troughs", "pcs", "Pen feeders"),
        ExpenseItemPreset("Equipment", "Weighing Scale", "pcs", "Pig weight checks"),

        // Labor, Utilities & Transport
        ExpenseItemPreset("Labor", "Farm Attendant Wage", "days", "Routine daily herd care"),
        ExpenseItemPreset("Labor", "Casual Worker / Pen Wash", "days", "Cleaning or loading help"),
        ExpenseItemPreset("Utilities", "Water / Borehole Supply", "loads", "Drinking & washdown water"),
        ExpenseItemPreset("Utilities", "Electricity / Solar Power", "days", "Heat lamps & lighting"),
        ExpenseItemPreset("Utilities", "Generator / Pump Fuel", "litres", "Farm power & pumping"),
        ExpenseItemPreset("Transport", "Hardware / Material Delivery", "loads", "Boda, pickup or lorry haulage"),
        ExpenseItemPreset("Transport", "Feed & Input Delivery", "loads", "Agrovet / mill transport")
    )

    fun presetsForCategory(category: String): List<ExpenseItemPreset> {
        val normalized = when {
            category.equals("Housing", ignoreCase = true) -> "Building Materials"
            else -> category
        }
        return presets.filter { it.category.equals(normalized, ignoreCase = true) }
    }

    fun isBuildingCategory(category: String): Boolean {
        val c = category.trim()
        return c.equals("Building Materials", ignoreCase = true) ||
            c.equals("Housing", ignoreCase = true) ||
            c.equals("Construction", ignoreCase = true)
    }

    fun isInputOrEquipmentCategory(category: String): Boolean {
        val c = category.trim()
        return c.equals("Input Materials", ignoreCase = true) ||
            c.equals("Farm Inputs", ignoreCase = true) ||
            c.equals("Equipment", ignoreCase = true) ||
            c.equals("Equipment & Tools", ignoreCase = true)
    }

    fun matchesFilterTab(category: String, filterTab: String): Boolean {
        return when (filterTab) {
            "All" -> true
            "Building" -> isBuildingCategory(category)
            "Inputs & Equip" -> isInputOrEquipmentCategory(category)
            "Repairs" -> category.contains("Repair", ignoreCase = true) || category.contains("Maintenance", ignoreCase = true)
            "Purchase" -> category.equals("Purchase", ignoreCase = true) || category.equals("Pig Purchase", ignoreCase = true)
            "Health & Vet" -> category.contains("Health", ignoreCase = true) || category.equals("Medication", ignoreCase = true)
            else -> category.equals(filterTab, ignoreCase = true)
        }
    }

    fun formatQuantity(qty: Double): String {
        val rounded = kotlin.math.round(qty)
        return if (abs(qty - rounded) < 0.005) {
            rounded.toInt().toString()
        } else {
            String.format(Locale.US, "%.2f", qty).trimEnd('0').trimEnd('.')
        }
    }

    fun formatExpenseNotes(
        itemName: String,
        quantity: Double?,
        unit: String,
        unitPrice: Double?,
        extraNotes: String,
        fallbackCategory: String
    ): String {
        val cleanItem = itemName.trim()
        val cleanNotes = extraNotes.trim()
        val cleanUnit = unit.trim().ifBlank { "pcs" }

        val qtySpec = when {
            quantity != null && quantity > 0.0 && unitPrice != null && unitPrice > 0.0 ->
                "${formatQuantity(quantity)} $cleanUnit @ KSh ${formatQuantity(unitPrice)}"
            quantity != null && quantity > 0.0 ->
                "${formatQuantity(quantity)} $cleanUnit"
            else -> null
        }

        val head = when {
            cleanItem.isNotBlank() && qtySpec != null -> "$cleanItem ($qtySpec)"
            cleanItem.isNotBlank() -> cleanItem
            qtySpec != null -> "$fallbackCategory ($qtySpec)"
            else -> ""
        }

        return when {
            head.isNotBlank() && cleanNotes.isNotBlank() -> "$head — $cleanNotes"
            head.isNotBlank() -> head
            cleanNotes.isNotBlank() -> cleanNotes
            else -> "$fallbackCategory expense"
        }
    }

    private val QTY_UNIT_PRICE_REGEX = Regex("""^(.+?)\s*\(([\d.]+)\s+([^)@]+?)(?:\s*@\s*KSh\s*([\d.]+))?\)$""")

    fun parseExpenseNotes(rawNotes: String?): ParsedExpenseDetails {
        val text = rawNotes?.trim().orEmpty()
        if (text.isBlank()) return ParsedExpenseDetails()

        val splitIdx = text.indexOf(" — ")
        val head = if (splitIdx >= 0) text.substring(0, splitIdx).trim() else text
        val extra = if (splitIdx >= 0) text.substring(splitIdx + 3).trim() else ""

        val m = QTY_UNIT_PRICE_REGEX.matchEntire(head)
        if (m != null) {
            return ParsedExpenseDetails(
                itemName = m.groupValues[1].trim(),
                quantity = m.groupValues[2].toDoubleOrNull(),
                unit = m.groupValues[3].trim().ifBlank { "pcs" },
                unitPrice = m.groupValues[4].takeIf { it.isNotBlank() }?.toDoubleOrNull(),
                extraNotes = extra
            )
        }

        return if (splitIdx >= 0) {
            ParsedExpenseDetails(itemName = head, extraNotes = extra)
        } else {
            ParsedExpenseDetails(extraNotes = text)
        }
    }
}
