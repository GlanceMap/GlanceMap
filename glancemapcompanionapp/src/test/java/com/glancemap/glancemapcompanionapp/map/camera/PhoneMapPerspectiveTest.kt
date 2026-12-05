package com.glancemap.glancemapcompanionapp.map.camera

import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PhoneMapPerspectiveTest {
    private val offline = PhoneMapSource.Offline(PhoneOfflineMap(File("fixture.map")))
    private val freeMap = PhoneOnlineMapSource.OPEN_FREE_MAP
    private val topo = PhoneOnlineMapSource.OPEN_TOPO
    private val onlineComparison = PhoneMapComparisonLayer.Online(PhoneOnlineMapSource.ESRI_WORLD_IMAGERY)
    private val freeMapComparison = PhoneMapComparisonLayer.Online(freeMap)
    private val offlineComparison = PhoneMapComparisonLayer.Offline(offline.map)

    @Test
    fun perspectiveIsOptInAndUses45DegreesOnOpenFreeMap() {
        assertFalse(PhoneMapSettings().tiltedViewEnabled)
        assertTrue(phoneMapSupportsTilt(PhoneMapSource.Online, freeMap, null))
        assertEquals(0.0, phoneMapTiltDegrees(false, PhoneMapSource.Online, freeMap, null), 0.0)
        assertEquals(45.0, phoneMapTiltDegrees(true, PhoneMapSource.Online, freeMap, null), 0.0)
    }

    @Test
    fun openFreeMapOnEitherSideTiltsBothOnlineMapsTogether() {
        assertTrue(phoneMapSupportsTilt(PhoneMapSource.Online, freeMap, onlineComparison))
        assertTrue(phoneMapSupportsTilt(PhoneMapSource.Online, topo, freeMapComparison))
        assertEquals(45.0, phoneMapTiltDegrees(true, PhoneMapSource.Online, topo, freeMapComparison), 0.0)
        assertEquals(0.0, phoneMapTiltDegrees(false, PhoneMapSource.Online, freeMap, onlineComparison), 0.0)
    }

    @Test
    fun mapsWithoutBuildingsStayFlatWithoutDiscardingThePreference() {
        val settings = PhoneMapSettings(tiltedViewEnabled = true)

        assertFalse(phoneMapHas3dBuildings(PhoneMapSource.Online, topo, onlineComparison))
        assertFalse(phoneMapSupportsTilt(PhoneMapSource.Online, topo, null))
        assertEquals(0.0, phoneMapTiltDegrees(settings.tiltedViewEnabled, PhoneMapSource.Online, topo, null), 0.0)
        assertTrue(settings.tiltedViewEnabled)
    }

    @Test
    fun offlineSelectionsStayFlatWithoutDiscardingThePreference() {
        val settings = PhoneMapSettings(tiltedViewEnabled = true)
        val combinations =
            listOf(
                offline to null,
                offline to freeMapComparison,
                offline to offlineComparison,
                PhoneMapSource.Online to offlineComparison,
            )
        combinations.forEach { (base, comparison) ->
            assertFalse(phoneMapSupportsTilt(base, freeMap, comparison))
            assertEquals(0.0, phoneMapTiltDegrees(settings.tiltedViewEnabled, base, freeMap, comparison), 0.0)
        }
        assertTrue(phoneMapHas3dBuildings(offline, topo, freeMapComparison))
        assertTrue(settings.tiltedViewEnabled)
    }
}
