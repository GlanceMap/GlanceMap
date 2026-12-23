package com.glancemap.glancemapcompanionapp.map.offline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mapsforge.map.rendertheme.XmlRenderThemeStyleMenu

class PhoneOfflineThemeCatalogTest {
    @Test
    fun defaultThemeUsesEstablishedElevateHikingStyle() {
        assertEquals(
            PhoneOfflineThemeConfig(
                themeId = PhoneOfflineThemeCatalog.ELEVATE_THEME_ID,
                styleId = PhoneOfflineThemeCatalog.ELEVATE_HIKING_STYLE_ID,
            ),
            PhoneOfflineThemeCatalog.defaultConfig,
        )
    }

    @Test
    fun elevationStylesKeepTheirStableXmlIds() {
        val styles = PhoneOfflineThemeCatalog.themeFor(PhoneOfflineThemeCatalog.ELEVATE_THEME_ID).styles

        assertEquals(
            listOf(
                PhoneOfflineThemeCatalog.ELEVATE_HIKING_STYLE_ID,
                PhoneOfflineThemeCatalog.ELEVATE_CITY_STYLE_ID,
                PhoneOfflineThemeCatalog.ELEVATE_CYCLING_STYLE_ID,
                PhoneOfflineThemeCatalog.ELEVATE_MTB_STYLE_ID,
            ),
            styles.map(PhoneOfflineThemeStyle::id),
        )
    }

    @Test
    fun catalogIncludesWatchThemeFamiliesAndStyles() {
        assertEquals(
            listOf(
                PhoneOfflineThemeCatalog.ELEVATE_THEME_ID,
                PhoneOfflineThemeCatalog.ELEVATE_WINTER_THEME_ID,
                PhoneOfflineThemeCatalog.HIKE_RIDE_SIGHT_THEME_ID,
                PhoneOfflineThemeCatalog.VOLUNTARY_THEME_ID,
                PhoneOfflineThemeCatalog.OS_MAP_THEME_ID,
                PhoneOfflineThemeCatalog.OPENHIKING_THEME_ID,
                PhoneOfflineThemeCatalog.FRENCH_KISS_THEME_ID,
                PhoneOfflineThemeCatalog.TIRAMISU_THEME_ID,
                PhoneOfflineThemeCatalog.MAPSFORGE_THEME_ID,
            ),
            PhoneOfflineThemeCatalog.themes.map(PhoneOfflineTheme::id),
        )
        assertEquals(
            6,
            PhoneOfflineThemeCatalog
                .themeFor(PhoneOfflineThemeCatalog.MAPSFORGE_THEME_ID)
                .styles
                .size,
        )
        assertEquals(
            "${PhoneOfflineThemeCatalog.OS_MAP_NIGHT_STYLE_PREFIX}os-landranger",
            PhoneOfflineThemeCatalog
                .themeFor(PhoneOfflineThemeCatalog.OS_MAP_THEME_ID)
                .styles
                .first { style -> style.label.contains("Landranger") && style.label.startsWith("Night") }
                .id,
        )
    }

    @Test
    fun invalidSavedThemeOrStyleFallsBackToThemeDefault() {
        assertEquals(
            PhoneOfflineThemeCatalog.defaultConfig,
            PhoneOfflineThemeCatalog.resolve("missing", "missing"),
        )
        assertEquals(
            PhoneOfflineThemeConfig(
                PhoneOfflineThemeCatalog.ELEVATE_THEME_ID,
                PhoneOfflineThemeCatalog.ELEVATE_HIKING_STYLE_ID,
            ),
            PhoneOfflineThemeCatalog.resolve(PhoneOfflineThemeCatalog.ELEVATE_THEME_ID, "missing"),
        )
    }

    @Test
    fun mapsforgeFallbackThemeRetainsStableStyleSelection() {
        val config =
            PhoneOfflineThemeCatalog.resolve(
                PhoneOfflineThemeCatalog.MAPSFORGE_THEME_ID,
                PhoneOfflineThemeCatalog.MAPSFORGE_DARK_STYLE_ID,
            )

        assertEquals(PhoneOfflineThemeCatalog.MAPSFORGE_THEME_ID, config.themeId)
        assertEquals(PhoneOfflineThemeCatalog.MAPSFORGE_DARK_STYLE_ID, config.styleId)
        assertTrue(config != PhoneOfflineThemeCatalog.defaultConfig)
    }

    @Test
    fun elevateFileResourcesResolveInsideBundledThemeDirectory() {
        assertEquals(
            "theme/elevate/ele-res/s_peak.svg",
            resolvePhoneOfflineThemeAssetPath("theme/elevate/", "file:ele-res/s_peak.svg"),
        )
        assertEquals(
            "theme/elevate/ele-res/s_city.svg",
            resolvePhoneOfflineThemeAssetPath("theme/elevate/", "file:ele-res/s_city.svg"),
        )
    }

    @Test
    fun nonFileResourcesRemainWithMapsforgeDefaultResolution() {
        assertEquals(
            null,
            resolvePhoneOfflineThemeAssetPath("theme/elevate/", "jar:ele-res/s_peak.svg"),
        )
    }

    @Test
    fun themeSettingsKeepTheCreatorsOrderInsideTheirGroup() {
        val overlays =
            listOf("placenames" to "places", "ski" to "winter", "tracks" to "tracks", "hiking" to "paths")
                .map { (id, label) -> PhoneOfflineThemeOverlay(id, label, enabledByDefault = true) }

        val groups = phoneOfflineThemeOverlayGroups(overlays).map { (id, items) -> id to items.map { it.id } }

        assertEquals(listOf("winter" to listOf("ski"), "routes" to listOf("placenames", "tracks", "hiking")), groups)
    }

    @Test
    fun overlayPresetsUseDefaultsMinimalRulesAndAllAvailableLayers() {
        val overlays =
            listOf(
                PhoneOfflineThemeOverlay("elv-h_routes", "Routes", true),
                PhoneOfflineThemeOverlay("elv-winter_reference", "Winter reference", false),
                PhoneOfflineThemeOverlay("elv-shops", "Shops", false),
            )

        assertEquals(
            setOf("elv-h_routes"),
            PhoneOfflineThemeOverlayCatalog.idsForPreset(overlays, PhoneOfflineThemeOverlayPreset.DEFAULT),
        )
        assertEquals(
            setOf("elv-h_routes", "elv-winter_reference"),
            PhoneOfflineThemeOverlayCatalog.idsForPreset(overlays, PhoneOfflineThemeOverlayPreset.MINIMAL),
        )
        assertEquals(
            overlays.mapTo(linkedSetOf(), PhoneOfflineThemeOverlay::id),
            PhoneOfflineThemeOverlayCatalog.idsForPreset(overlays, PhoneOfflineThemeOverlayPreset.ALL_ON),
        )
    }

    @Test
    fun mapsforgeMenuCallbackUsesExplicitOverlayIdsAndKeepsXmlDefaultsWhenUnchanged() {
        val menu = XmlRenderThemeStyleMenu("test", "style", "en")
        val style = menu.createLayer("style", true, true).apply { addCategory("base") }
        style.addOverlay(menu.createLayer("routes", false, true).apply { addCategory("route-lines") })
        style.addOverlay(menu.createLayer("contours", false, false).apply { addCategory("contour-lines") })

        assertEquals(setOf("base", "route-lines"), enabledPhoneOfflineThemeCategories(style, null))
        assertEquals(setOf("base"), enabledPhoneOfflineThemeCategories(style, emptySet()))
        assertEquals(setOf("base", "contour-lines"), enabledPhoneOfflineThemeCategories(style, setOf("contours")))
    }

    @Test
    fun cyclicImportedOverlaysDoNotOverflow() {
        val menu = XmlRenderThemeStyleMenu("test", "style", "en")
        val style = menu.createLayer("style", true, true).apply { addCategory("base") }
        val overlay = menu.createLayer("overlay", false, true).apply { addCategory("detail") }
        style.addOverlay(overlay)
        overlay.addOverlay(style)
        assertEquals(setOf("base", "detail"), enabledPhoneOfflineThemeCategories(style, null))
    }

    @Test
    fun deepImportedOverlayChainsDoNotOverflow() {
        val menu = XmlRenderThemeStyleMenu("test", "style", "en")
        val style = menu.createLayer("style", true, true)
        var parent = style
        repeat(5000) { index ->
            val child = menu.createLayer("overlay-$index", false, true)
            parent.addOverlay(child)
            parent = child
        }
        parent.addCategory("last")
        assertEquals(setOf("last"), enabledPhoneOfflineThemeCategories(style, null))
    }
}
