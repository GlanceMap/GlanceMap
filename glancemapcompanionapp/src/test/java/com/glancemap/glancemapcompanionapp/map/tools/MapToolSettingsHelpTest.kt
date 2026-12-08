package com.glancemap.glancemapcompanionapp.map.tools

import com.glancemap.glancemapcompanionapp.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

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
    fun everySettingsPageHasHelpExceptTheLegend() {
        MapToolFeatureSettingsSection.entries
            .filterNot { it == MapToolFeatureSettingsSection.ROOT || it == MapToolFeatureSettingsSection.MAP_LEGEND }
            .forEach { section -> assertNotNull(section.name, settings(section).settingsHelpResource()) }
        assertNull(settings(MapToolFeatureSettingsSection.MAP_LEGEND, MapTool.LAYER).settingsHelpResource())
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
}
