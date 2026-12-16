package com.glancemap.glancemapcompanionapp.map.tools

import com.glancemap.glancemapcompanionapp.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MapToolSettingsHelpTest {
    private fun settings(
        section: MapToolFeatureSettingsSection,
        tool: MapTool = MapTool.SETTINGS,
    ) = MapToolPanelState(
        activeTool = tool,
        mode = MapToolPanelMode.SPLIT,
        contentMode = MapToolContentMode.FEATURE_SETTINGS,
        featureSettingsSection = section,
    )

    @Test
    fun everySettingsPageHasHelpExceptTheLegendAndTheSearch() {
        val withoutHelp =
            setOf(
                MapToolFeatureSettingsSection.ROOT,
                MapToolFeatureSettingsSection.MAP_LEGEND,
                MapToolFeatureSettingsSection.GENERAL_SEARCH,
            )
        (MapToolFeatureSettingsSection.entries - withoutHelp)
            .forEach { section -> assertNotNull(section.name, settings(section).settingsHelpResource()) }
        assertNull(settings(MapToolFeatureSettingsSection.MAP_LEGEND, MapTool.LAYER).settingsHelpResource())
        assertNull(settings(MapToolFeatureSettingsSection.GENERAL_SEARCH).settingsHelpResource())
    }

    @Test
    fun aToolsOwnSettingsPageUsesThatToolsHelp() {
        val root = MapToolFeatureSettingsSection.ROOT
        assertEquals(R.string.settings_help_maps, settings(root, MapTool.MAPS).settingsHelpResource())
        assertEquals(R.string.settings_help_gpx, settings(root, MapTool.GPX).settingsHelpResource())
        assertEquals(R.string.settings_help_poi, settings(root, MapTool.POI).settingsHelpResource())
        assertEquals(R.string.settings_help_tbt, settings(root, MapTool.HIKE).settingsHelpResource())
        // Library opens a content tool's settings inside its panel.
        val inLibrary = settings(root, MapTool.LIBRARY).copy(librarySettingsTool = MapTool.GPX)
        assertEquals(R.string.settings_help_gpx, inLibrary.settingsHelpResource())
    }

    @Test
    fun generalSettingsHasHelpButToolPagesDoNot() {
        val general = MapToolPanelState(activeTool = MapTool.SETTINGS, mode = MapToolPanelMode.SPLIT)
        assertEquals(R.string.settings_help_general, general.settingsHelpResource())
        assertNull(general.copy(activeTool = MapTool.LAYER).settingsHelpResource())
        assertNull(general.copy(activeTool = MapTool.LIBRARY).settingsHelpResource())
    }

    @Test
    fun aListShowsEachSettingsNameInBold() {
        val lines = settingsHelpLines("Best trace: precise.\nÉquilibré : for 1:1 days.")
        assertEquals(listOf("Best trace: precise.", "Équilibré : for 1:1 days."), lines.map { it.text })
        assertEquals(
            listOf("Best trace:", "Équilibré :"),
            lines.map { line -> line.spanStyles.single().let { line.text.substring(it.start, it.end) } },
        )
    }

    @Test
    fun aSingleLineStaysPlainEvenWithAColon() {
        val line = settingsHelpLines("Auto-pause is the usual change: it stops the clock.").single()
        assertEquals("Auto-pause is the usual change: it stops the clock.", line.text)
        assertTrue(line.spanStyles.isEmpty())
    }

    @Test
    fun everyLanguageListsTheSameSettings() {
        val english = helpLists("values")
        assertEquals(27, english.size)
        listOf("values", "values-de", "values-es", "values-fr", "values-it", "values-pl").forEach { folder ->
            val lists = helpLists(folder)
            assertEquals(folder, english.mapValues { it.value.size }, lists.mapValues { it.value.size })
            lists.forEach { (name, lines) -> assertTrue("$folder $name", lines.all { it.indexOf(':') > 0 }) }
        }
    }

    /** The help texts written as lists, by string name. */
    private fun helpLists(folder: String): Map<String, List<String>> =
        Regex("<string name=\"(settings_help_\\w+)\">(.*?)</string>")
            .findAll(File("src/main/res/$folder/settings_help.xml").readText())
            .associate { it.groupValues[1] to it.groupValues[2].split("\\n") }
            .filterValues { it.size > 1 }
}
