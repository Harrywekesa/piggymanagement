package com.phms.app

import com.phms.app.domain.calculator.FarmExpenseCatalog
import org.junit.Assert.*
import org.junit.Test

class FarmExpenseCatalogTest {

    @Test
    fun formatAndParseExpenseNotes_roundTripsItemQuantityUnitPriceAndNotes() {
        val formatted = FarmExpenseCatalog.formatExpenseNotes(
            itemName = "Nipple Drinkers",
            quantity = 8.0,
            unit = "pcs",
            unitPrice = 350.0,
            extraNotes = "Grower & farrowing pens",
            fallbackCategory = "Input Materials"
        )
        assertEquals("Nipple Drinkers (8 pcs @ KSh 350) — Grower & farrowing pens", formatted)

        val parsed = FarmExpenseCatalog.parseExpenseNotes(formatted)
        assertEquals("Nipple Drinkers", parsed.itemName)
        assertEquals(8.0, parsed.quantity!!, 0.001)
        assertEquals("pcs", parsed.unit)
        assertEquals(350.0, parsed.unitPrice!!, 0.001)
        assertEquals("Grower & farrowing pens", parsed.extraNotes)
    }

    @Test
    fun parseExpenseNotes_handlesLegacyPlainTextWithoutBreaking() {
        val parsed = FarmExpenseCatalog.parseExpenseNotes("Casual attendant wage")
        assertEquals("", parsed.itemName)
        assertNull(parsed.quantity)
        assertNull(parsed.unitPrice)
        assertEquals("Casual attendant wage", parsed.extraNotes)

        val itemOnly = FarmExpenseCatalog.formatExpenseNotes(
            itemName = "Iron Sheets (Mabati)",
            quantity = null,
            unit = "sheets",
            unitPrice = null,
            extraNotes = "",
            fallbackCategory = "Building Materials"
        )
        assertEquals("Iron Sheets (Mabati)", itemOnly)
    }

    @Test
    fun presetsAndFilterTabs_coverBuildingAndInputMaterialsCleanly() {
        val buildingPresets = FarmExpenseCatalog.presetsForCategory("Building Materials")
        assertTrue(buildingPresets.any { it.name.contains("Cement", ignoreCase = true) })
        assertTrue(buildingPresets.any { it.name.contains("Iron Sheets", ignoreCase = true) })
        assertTrue(FarmExpenseCatalog.presetsForCategory("Housing").isNotEmpty())

        val inputPresets = FarmExpenseCatalog.presetsForCategory("Input Materials")
        assertTrue(inputPresets.any { it.name.contains("Nipple Drinkers", ignoreCase = true) })

        assertTrue(FarmExpenseCatalog.matchesFilterTab("Building Materials", "Building"))
        assertTrue(FarmExpenseCatalog.matchesFilterTab("Housing", "Building"))
        assertFalse(FarmExpenseCatalog.matchesFilterTab("Input Materials", "Building"))

        assertTrue(FarmExpenseCatalog.matchesFilterTab("Input Materials", "Inputs & Equip"))
        assertTrue(FarmExpenseCatalog.matchesFilterTab("Equipment", "Inputs & Equip"))
        assertTrue(FarmExpenseCatalog.matchesFilterTab("Repairs & Maintenance", "Repairs"))
        assertTrue(FarmExpenseCatalog.matchesFilterTab("Building Materials", "All"))
    }
}
