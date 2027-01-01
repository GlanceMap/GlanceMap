package com.glancemap.glancemapwearos.core.maps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class OnlineMapTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun everyOnlineMapIsFoundAgainFromItsStoredName() {
        OnlineMap.entries.forEach { map ->
            assertEquals(map, onlineMapOf(" ${map.selection} "))
            assertNull(offlineMapPathOf(map.selection))
        }
        assertEquals(OnlineMap.OPEN_TOPO_MAP, onlineMapOf("online:opentopomap"))
    }

    @Test
    fun onlyEsriKeepsACreditOnTheMap() {
        val permanent = OnlineMap.entries.filter { it.permanentCredit != null }
        assertEquals(listOf(OnlineMap.ESRI_WORLD_IMAGERY), permanent)
        assertEquals("Powered by Esri", OnlineMap.ESRI_WORLD_IMAGERY.permanentCredit)
    }

    @Test
    fun aMapFileKeepsItsPathAndNoMapStaysNoMap() {
        assertFalse(isOnlineMapSelection("/maps/Alps_West.map"))
        assertEquals("/maps/Alps_West.map", offlineMapPathOf(" /maps/Alps_West.map "))
        assertNull(offlineMapPathOf(null))
        assertNull(offlineMapPathOf("  "))
    }

    @Test
    fun hiddenMapsLeaveTheListExceptTheChosenOne() {
        assertEquals(OnlineMap.entries, listedOnlineMaps(emptySet(), chosen = null))
        val everyId = OnlineMap.entries.map { it.id }.toSet()
        assertEquals(emptyList<OnlineMap>(), listedOnlineMaps(everyId, chosen = null))
        assertEquals(listOf(OnlineMap.CYCL_OSM), listedOnlineMaps(everyId, chosen = OnlineMap.CYCL_OSM))
    }

    @Test
    fun theRowShowsTheMapInUseThenTheOneUsedLast() {
        val all = OnlineMap.entries
        assertEquals(OnlineMap.CYCL_OSM, onlineMapForRow(all, OnlineMap.CYCL_OSM, lastUsedId = "openstreetmap"))
        assertEquals(OnlineMap.OPEN_STREET_MAP, onlineMapForRow(all, null, lastUsedId = "openstreetmap"))
        assertEquals(OnlineMap.OPEN_TOPO_MAP, onlineMapForRow(all, null, lastUsedId = null))
        assertNull(onlineMapForRow(emptyList(), null, lastUsedId = "openstreetmap"))
    }

    @Test
    fun esriPutsTheRowBeforeTheColumn() {
        val openTopoMap = OnlineMap.OPEN_TOPO_MAP.tileUrl(15, 17000, 11700)
        assertEquals("https://a.tile.opentopomap.org/15/17000/11700.png", openTopoMap)
        assertTrue(OnlineMap.ESRI_WORLD_IMAGERY.tileUrl(15, 17000, 11700).endsWith("/tile/15/11700/17000"))
    }

    @Test
    fun anyInstalledElevationDataCountsForAnOnlineMap() {
        val root = folder.newFolder("dem")
        val none = Dem3CoverageUtils.installedCoverage(listOf(root, File(root, "absent")))
        assertTrue(none.isCoverageKnown)
        assertFalse(none.isReady)
        assertEquals(0, none.availableTiles)

        File(root, "N45").mkdirs()
        File(root, "N45/N45E006.hgt.gz").writeText("terrain")
        File(root, "N45/N45E007.hgt.missing").writeText("")
        val one = Dem3CoverageUtils.installedCoverage(listOf(root))
        assertTrue(one.isReady)
        assertEquals(1, one.availableTiles)
    }
}
