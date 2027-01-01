package com.glancemap.glancemapcompanionapp.map.mapsforge

import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeCatalog
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettingsPreferences
import com.glancemap.glancemapcompanionapp.testing.InMemorySharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapsforgeLabelPlacementTest {
    private val theme = PhoneOfflineThemeCatalog.defaultConfig

    @Test
    fun uprightNamesAreOffByDefaultAndWhenNothingIsSaved() {
        assertFalse(PhoneMapSettings().offlineUprightLabelsEnabled)
        assertFalse(PhoneMapSettings().normalized().offlineUprightLabelsEnabled)
        assertFalse(PhoneMapSettingsPreferences(InMemorySharedPreferences()).load().offlineUprightLabelsEnabled)
    }

    @Test
    fun theChoiceIsSavedAndSurvivesLoadingAgain() {
        val stored = InMemorySharedPreferences()
        PhoneMapSettingsPreferences(stored).save(PhoneMapSettings(offlineUprightLabelsEnabled = true))

        // Loading saves its own result too; a second load must still see the choice.
        assertTrue(PhoneMapSettingsPreferences(stored).load().offlineUprightLabelsEnabled)
        assertTrue(PhoneMapSettingsPreferences(stored).load().offlineUprightLabelsEnabled)

        PhoneMapSettingsPreferences(stored).save(PhoneMapSettings(offlineUprightLabelsEnabled = false))
        assertFalse(PhoneMapSettingsPreferences(stored).load().offlineUprightLabelsEnabled)
    }

    @Test
    fun settingsReadOutsideTheMainLoadAlsoSurviveLoadingTwice() {
        val stored = InMemorySharedPreferences()
        PhoneMapSettingsPreferences(stored).save(
            PhoneMapSettings(offlineFeatureTapEnabled = false, toolbarIconsOnly = true),
        )

        repeat(2) {
            val loaded = PhoneMapSettingsPreferences(stored).load()
            assertFalse(loaded.offlineFeatureTapEnabled)
            assertTrue(loaded.toolbarIconsOnly)
        }
    }

    @Test
    fun offKeepsTodaysTileLayerWithNamesInTheTiles() {
        val placement = phoneMapsforgeLabelPlacement(theme)

        assertEquals(PhoneMapsforgeLabelPlacement.IN_TILES, placement)
        // The arguments the tile layer has always been built with: labels rendered, none cached.
        assertTrue(placement.renderLabelsInTiles)
        assertFalse(placement.cacheLabels)
    }

    @Test
    fun onDrawsTilesWithoutNamesAndKeepsTheNamesForTheLabelLayer() {
        val placement = phoneMapsforgeLabelPlacement(theme.copy(uprightLabels = true))

        assertEquals(PhoneMapsforgeLabelPlacement.LABEL_LAYER, placement)
        assertFalse(placement.renderLabelsInTiles)
        assertTrue(placement.cacheLabels)
    }

    @Test
    fun tilesWithoutNamesGetTheirOwnCacheAndTheDefaultCacheKeyIsUnchanged() {
        val off = PhoneMapsforgeBaseLayerIdentity("map", theme)
        val on = off.copy(themeConfig = theme.copy(uprightLabels = true))

        assertEquals(phoneMapsforgeTileCacheId(off), phoneMapsforgeTileCacheId(off.copy(themeConfig = theme.copy())))
        assertNotEquals(phoneMapsforgeTileCacheId(off), phoneMapsforgeTileCacheId(on))
        assertEquals(PhoneMapsforgeBaseLayerChange.THEME_RELOAD, phoneMapsforgeBaseLayerChange(off, on))
    }

    @Test
    fun resolvingTheThemeKeepsTheChoice() {
        assertTrue(PhoneOfflineThemeCatalog.resolve(theme.copy(uprightLabels = true)).uprightLabels)
        assertFalse(PhoneOfflineThemeCatalog.resolve(theme).uprightLabels)
    }

    @Test
    fun theLabelLayerGoesJustAboveTheTiles() {
        assertEquals(1, phoneMapsforgeLabelLayerIndex(tileIndex = 0, layerCount = 1))
        assertEquals(1, phoneMapsforgeLabelLayerIndex(tileIndex = 0, layerCount = 4))
        assertEquals(3, phoneMapsforgeLabelLayerIndex(tileIndex = -1, layerCount = 3))
    }
}
