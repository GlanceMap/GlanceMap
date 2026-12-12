package com.glancemap.glancemapcompanionapp.refuges

import com.glancemap.glancemapcompanionapp.filepicker.PoiAreaMethod
import com.glancemap.glancemapcompanionapp.transfer.PoiImportSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PoiImportFormRulesTest {
    @Test
    fun refugesTypePresetsKeepOnlyKnownTypesAndFallBackToAll() {
        val presets = buildRefugesTypePresets(setOf(7, 9, 10, 23, 4), "Huts", "Huts + water", "All")

        assertEquals(listOf("Huts", "Huts + water", "All"), presets.map { it.label })
        assertEquals(setOf(7, 9, 10), presets[0].typeIds)
        assertEquals(setOf(7, 9, 10, 23), presets[1].typeIds)
        assertEquals(setOf(7, 9, 10, 23, 4), presets[2].typeIds)

        val withoutHuts = buildRefugesTypePresets(setOf(4, 5), "Huts", "Huts + water", "All")
        assertTrue(withoutHuts.all { it.typeIds == setOf(4, 5) })
    }

    @Test
    fun importBboxComesFromTheWatchMapOrTheTrimmedInput() {
        assertEquals("6,45,7,46", resolvePoiImportBbox(PoiAreaMethod.WATCH_MAP, "6,45,7,46", " typed "))
        assertEquals("", resolvePoiImportBbox(PoiAreaMethod.WATCH_MAP, null, "typed"))
        PoiAreaMethod.entries.filterNot { it == PoiAreaMethod.WATCH_MAP }.forEach { method ->
            assertEquals("typed", resolvePoiImportBbox(method, "6,45,7,46", " typed "))
        }
    }

    @Test
    fun osmCategoriesAreRequiredForOsmAndEnrichedRefuges() {
        assertTrue(requiresOsmPoiCategorySelection(PoiImportSource.OSM, enrichWithOsm = false))
        assertTrue(requiresOsmPoiCategorySelection(PoiImportSource.REFUGES, enrichWithOsm = true))
        assertFalse(requiresOsmPoiCategorySelection(PoiImportSource.REFUGES, enrichWithOsm = false))
    }

    @Test
    fun importInputsNeedTheSourceSelectionsAndAnArea() {
        assertTrue(inputs(PoiImportSource.OSM, osmIds = setOf("huts"), typeIds = emptySet()))
        assertFalse(inputs(PoiImportSource.OSM, osmIds = emptySet()))
        assertFalse(inputs(PoiImportSource.OSM, bbox = " "))
        assertTrue(inputs(PoiImportSource.REFUGES, typeIds = setOf(7), osmIds = emptySet()))
        assertFalse(inputs(PoiImportSource.REFUGES, typeIds = emptySet()))
        assertFalse(inputs(PoiImportSource.REFUGES, enrich = true, typeIds = setOf(7), osmIds = emptySet()))
        assertTrue(inputs(PoiImportSource.REFUGES, enrich = true, typeIds = setOf(7), osmIds = setOf("huts")))
        assertTrue(inputs(PoiImportSource.OPEN_BETA, typeIds = emptySet(), osmIds = emptySet()))
        assertFalse(inputs(PoiImportSource.OPEN_BETA, bbox = " "))
    }

    @Test
    fun busySpinnerShowsOnlyWhileConnectingOrWaiting() {
        assertTrue(showsPoiImportBusySpinner(isRunning = true, status = "Connecting OpenStreetMap…"))
        assertTrue(showsPoiImportBusySpinner(isRunning = true, status = "waiting for server response…"))
        assertFalse(showsPoiImportBusySpinner(isRunning = true, status = "Parsing OpenStreetMap…"))
        assertFalse(showsPoiImportBusySpinner(isRunning = false, status = "Connecting OpenStreetMap…"))
    }

    private fun inputs(
        source: PoiImportSource,
        enrich: Boolean = false,
        typeIds: Set<Int> = setOf(7),
        osmIds: Set<String> = setOf("huts"),
        bbox: String = "6,45,7,46",
    ): Boolean = hasPoiImportInputs(source, enrich, typeIds, osmIds, bbox)
}
