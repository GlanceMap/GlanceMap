package com.glancemap.glancemapcompanionapp.map.tools

import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import com.glancemap.glancemapcompanionapp.map.tools.MapToolFeatureSettingsSection as Section

class MapToolSettingsSearchIndexTest {
    private val sources = File("src/main/java/com/glancemap/glancemapcompanionapp")

    @Test
    fun everySettingsPageCanBeFound() {
        val found = settingsSearchIndex.filter { it.isPage }.map { it.page }
        val notPages = setOf(Section.ROOT, Section.MAP_LEGEND, Section.GENERAL_SEARCH)
        assertEquals(Section.entries.toSet() - notPages, found.map { it.section }.toSet() - Section.ROOT)
        assertTrue(found.containsAll(libraryMapTools.map { MapToolSettingsPage(it) }))
        assertEquals(found.size, found.toSet().size)
    }

    @Test
    fun everyPageOpensInItsOwnTool() {
        settingsSearchIndex.filter { it.isPage }.forEach { entry ->
            val tool = MapToolPanelState(activeTool = entry.page.tool, mode = MapToolPanelMode.EXPANDED)
            val opened = tool.showFeatureSettingsSection(entry.page.section)
            assertEquals(entry.page.toString(), entry.page.section, opened.featureSettingsSection)
            assertTrue(entry.page.toString(), opened.hasFeatureSettingsBack)
        }
    }

    /** A new toggle, picker or number on a settings page must be added to the search. */
    @Test
    fun everyLabelledSettingCanBeFound() {
        val index =
            listOf("Index", "ContentIndex")
                .map { File(sources, "map/tools/MapToolSettingsSearch$it.kt") }
                .joinToString { it.readText() }
        val indexed = Regex("R\\.string\\.(\\w+)").findAll(index).map { it.groupValues[1] }.toSet()
        val labels = Regex("label = stringResource\\(R\\.string\\.(\\w+)\\)")
        settingsSources.forEach { name ->
            val shown = labels.findAll(File(sources, name).readText()).map { it.groupValues[1] }.toSet()
            assertTrue("$name has no labelled setting", shown.isNotEmpty())
            assertEquals(name, emptySet<String>(), shown - indexed - notSettings)
        }
    }

    @Test
    fun settingsOfTheOtherActivityAreLeftOut() {
        val hike = settingsSearchEntries(PhoneActivityProfile.HIKE).map { it.label }
        val bike = settingsSearchEntries(PhoneActivityProfile.BIKE).map { it.label }
        assertTrue(R.string.map_tools_settings_backpack_weight in hike)
        assertFalse(R.string.map_tools_settings_bike_weight in hike)
        assertTrue(R.string.map_tools_settings_bike_weight in bike)
        assertFalse(R.string.phone_route_max_difficulty in bike)
        assertFalse(R.string.phone_route_advanced_hike in bike)
    }

    @Test
    fun healthConnectAutomaticSendingIsOnTheHealthConnectPage() {
        val healthConnect = MapToolSettingsPage(MapTool.SETTINGS, Section.GENERAL_HEALTH_CONNECT)
        val found = settingsSearchIndex.filter { it.label == R.string.health_connect_auto_title }
        assertEquals(listOf(healthConnect), found.map { it.page })
        assertEquals(listOf(R.string.health_connect_title), healthConnect.titleTrail())

        val settings = MapToolPanelState().select(MapTool.SETTINGS)
        val opened = settings.showFeatureSettingsSection(Section.GENERAL_HEALTH_CONNECT)
        assertEquals(Section.GENERAL_HEALTH_CONNECT, opened.featureSettingsSection)
        assertEquals(settings, opened.back())
    }

    /** General settings shows only the row that opens the page; the switch is drawn by the page itself. */
    @Test
    fun generalSettingsListsNoHealthConnectSwitch() {
        val root = File(sources, "map/tools/MapToolPanels.kt").readText()
        assertTrue(root.contains("Section.GENERAL_HEALTH_CONNECT"))
        assertFalse(root.contains("HealthConnectAutoSendSetting"))
        val page = File(sources, "health/HealthConnectSettingsPage.kt").readText()
        val pageBody = page.substringAfter("internal fun HealthConnectSettingsPage()")
        val rowBody = page.substringAfter("internal fun HealthConnectSettingsRow(").substringBefore("internal fun ")
        assertTrue(pageBody.contains("HealthConnectAutoSendSetting("))
        assertFalse(rowBody.contains("HealthConnectAutoSendSetting("))
    }

    @Test
    fun theTrailFollowsThePagesBackGoesThrough() {
        assertEquals(
            listOf(R.string.phone_rec_settings_title, R.string.phone_settings_advanced),
            MapToolSettingsPage(MapTool.SETTINGS, Section.GENERAL_RECORDING_ADVANCED).titleTrail(),
        )
        val maps = MapTool.MAPS.titleResource(MapToolContentMode.FEATURE_SETTINGS)
        assertEquals(
            listOf(maps, R.string.map_tools_maps_settings_display_title),
            MapToolSettingsPage(MapTool.MAPS, Section.MAP_DISPLAY).titleTrail(),
        )
        assertEquals(listOf(maps), MapToolSettingsPage(MapTool.MAPS).titleTrail())
    }

    private companion object {
        /** The Maps panel's online/offline choice, in the same file as General settings. */
        val notSettings = setOf("map_source_offline_label")

        val settingsSources =
            listOf(
                "hike/PhoneHikeBestStartOptions.kt",
                "layout/CompanionPortraitLock.kt",
                "map/gpx/PhoneGpxElevationFilter.kt",
                "map/gpx/PhoneGpxToolsSettings.kt",
                "map/guidance/PhoneGuidanceAdvancedSettings.kt",
                "map/guidance/PhoneGuidanceGpsSettings.kt",
                "map/guidance/PhoneGuidancePanel.kt",
                "map/recording/PhoneRecordingSettingsPages.kt",
                "map/tools/MapToolCompassSettings.kt",
                "map/tools/MapToolGeneralSettingsPages.kt",
                "map/tools/MapToolGpxSettings.kt",
                "map/tools/MapToolMapDisplaySettings.kt",
                "map/tools/MapToolPanels.kt",
                "map/tools/MapToolPoiSettings.kt",
                "map/tools/MapToolTerrainSettings.kt",
                "map/tools/PhoneNumberSettings.kt",
            )
    }
}
