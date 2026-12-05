package com.glancemap.glancemapcompanionapp.map.mapsforge

import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.io.File

class PhoneMapsforgeTerrainLayersTest {
    private val mapFile = File("/maps/alps.map")
    private val settings =
        PhoneMapSettings(
            hillShadingEnabled = true,
            reliefOverlayEnabled = false,
            reliefOverlayOpacityPercent = 40,
        )

    @Test
    fun terrainKeyKeepsTheRecordedFieldOrder() {
        assertEquals(
            "${mapFile.absolutePath}|7|true|true|false|40",
            phoneMapsforgeTerrainKey(mapFile, settings, dataVersion = 7L, dataAvailable = true),
        )
    }

    @Test
    fun terrainKeyChangesWithEveryInputThatRebuildsTheLayers() {
        val key = phoneMapsforgeTerrainKey(mapFile, settings, 7L, true)

        assertNotEquals(key, phoneMapsforgeTerrainKey(File("/maps/other.map"), settings, 7L, true))
        assertNotEquals(key, phoneMapsforgeTerrainKey(mapFile, settings, 8L, true))
        assertNotEquals(key, phoneMapsforgeTerrainKey(mapFile, settings, 7L, false))
        assertNotEquals(
            key,
            phoneMapsforgeTerrainKey(mapFile, settings.copy(hillShadingEnabled = false), 7L, true),
        )
        assertNotEquals(
            key,
            phoneMapsforgeTerrainKey(mapFile, settings.copy(reliefOverlayEnabled = true), 7L, true),
        )
        assertNotEquals(
            key,
            phoneMapsforgeTerrainKey(mapFile, settings.copy(reliefOverlayOpacityPercent = 60), 7L, true),
        )
    }

    @Test
    fun terrainKeyIgnoresSettingsThatDoNotAffectTerrain() {
        assertEquals(
            phoneMapsforgeTerrainKey(mapFile, settings, 7L, true),
            phoneMapsforgeTerrainKey(mapFile, settings.copy(showTimeOnMap = true), 7L, true),
        )
    }
}
