package com.glancemap.glancemapcompanionapp.map.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.glancemap.glancemapcompanionapp.map.tools.MapToolFeatureSettingsSection as Section

class MapToolSettingsSearchTest {
    private val items =
        listOf(
            item("GPS settings", "Settings", help = "Long battery: fewer points."),
            item("GPS profile", "GPS settings"),
            item("Auto recenter", "Map settings"),
            item("Center button", "Map settings"),
            item("GPS accuracy circle", "Map settings › Display"),
            item("Units", "User profile", related = "Metric Imperial"),
            item("Off-route alerts", "Guidance settings"),
            item("Précision de l’écran", "Réglages"),
            item("Wygładzanie śladu", "REC"),
        )

    @Test
    fun namesMatchWithoutCaseOrAccents() {
        assertEquals(listOf("Précision de l’écran"), search("PRECISION ecran"))
        assertEquals(listOf("Wygładzanie śladu"), search("wygladzanie sladu"))
        assertEquals(listOf("Off-route alerts"), search("off route"))
    }

    @Test
    fun wordStartsComeBeforeWordsInsideAName() {
        assertEquals(listOf("Center button", "Auto recenter"), search("center"))
        // An option finds its setting too.
        assertEquals(listOf("Units"), search("imperial"))
    }

    @Test
    fun aPagesNameHelpsButDoesNotListThePageAlone() {
        assertEquals(listOf("GPS settings"), search("gps settings").take(1))
        assertEquals(listOf("GPS accuracy circle"), search("display circle"))
        assertTrue(search("display").isEmpty())
    }

    @Test
    fun helpIsSearchedOnlyWhenNoNameMatches() {
        assertEquals(listOf("GPS settings"), search("battery"))
        assertTrue(search("nothing like this").isEmpty())
        assertTrue(search("  ").isEmpty())
    }

    @Test
    fun namesLoseTheirValueButKeepTheActivity() {
        assertEquals("GPS profile", settingsSearchLabel("GPS profile: %1\$s"))
        assertEquals("Intensité du relief", settingsSearchLabel("Intensité du relief : %1\$d%%"))
        assertEquals("Bottom bar: icons only", settingsSearchLabel("Bottom bar: icons only"))
        assertEquals("Auto-pause for hike", settingsSearchLabel("Auto-pause for %1\$s", "hike"))
        assertEquals("Track smoothing for hike", settingsSearchLabel("Track smoothing for %1\$s: %2\$s", "hike"))
    }

    @Test
    fun searchOpensFullAndBackLeavesIt() {
        val general = PhoneMapUiState().selectTool(MapTool.SETTINGS)
        val search = general.openSettingsSearch()
        assertEquals(MapToolPanelMode.EXPANDED, search.toolPanel.mode)
        assertEquals(Section.GENERAL_SEARCH, search.toolPanel.featureSettingsSection)
        val back = search.onMapBack().toolPanel
        assertEquals(MapTool.SETTINGS, back.activeTool)
        assertEquals(MapToolContentMode.MAIN, back.contentMode)
    }

    @Test
    fun backFromAResultReturnsToTheSearch() {
        val search = PhoneMapUiState().selectTool(MapTool.SETTINGS).openSettingsSearch()
        listOf(
            MapToolSettingsPage(MapTool.SETTINGS, Section.GENERAL_RECORDING_ADVANCED),
            MapToolSettingsPage(MapTool.MAPS, Section.MAP_DISPLAY),
            MapToolSettingsPage(MapTool.GPX),
        ).forEach { page ->
            val result = search.openSettingsSearchResult(page)
            assertEquals(page.tool, result.toolPanel.settingsTool)
            assertEquals(page.section, result.toolPanel.featureSettingsSection)
            assertEquals(page.toString(), search, result.onMapBack())
        }
    }

    @Test
    fun aPageOpenedFromAResultGoesBackToThatResultFirst() {
        val search = PhoneMapUiState().selectTool(MapTool.SETTINGS).openSettingsSearch()
        val recording =
            search.openSettingsSearchResult(MapToolSettingsPage(MapTool.SETTINGS, Section.GENERAL_RECORDING))
        val deeper = recording.toolPanel.showFeatureSettingsSection(Section.GENERAL_RECORDING_SOURCE)
        assertEquals(recording.toolPanel, deeper.back())
        assertEquals(search.toolPanel, deeper.back().back())
    }

    @Test
    fun theHostKeepsTheResultAndTheSearchItAlreadyShows() {
        val search = PhoneMapUiState().openToolPage(MapTool.SETTINGS, featureSettings = false).openSettingsSearch()
        val result = search.openSettingsSearchResult(MapToolSettingsPage(MapTool.MAPS, Section.MAP_DISPLAY))
        assertEquals(result, result.openToolPage(MapTool.MAPS, featureSettings = true))
        assertEquals(search, search.openToolPage(MapTool.SETTINGS, featureSettings = false))
        // Any other page still opens from its start.
        val poi = result.openToolPage(MapTool.POI, featureSettings = true).toolPanel
        assertEquals(Section.ROOT, poi.featureSettingsSection)
        assertFalse(poi.openedFromSearch)
        assertFalse(result.selectTool(MapTool.LIBRARY).toolPanel.openedFromSearch)
    }

    private fun search(query: String) = items.matchingSettings(query).map { it.label }

    private fun item(
        label: String,
        path: String,
        related: String = "",
        help: String = "",
    ) = MapToolSettingsSearchItem(
        entry = MapToolSettingsSearchEntry(MapToolSettingsPage(MapTool.SETTINGS), label = 0),
        label = label,
        path = path,
        related = related,
        help = help,
    )
}
