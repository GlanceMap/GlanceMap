package com.glancemap.glancemapcompanionapp.map.worldwind

import com.glancemap.glancemapcompanionapp.map.offline.MbtilesBounds
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMbtilesRasterInfo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneWorldWindMbtilesImageryTest {
    private val alps = MbtilesBounds(west = 6.0, south = 45.5, east = 8.0, north = 46.5)

    @Test
    fun tilesOutsideTheFileZoomsAreNotAskedFor() {
        val info = PhoneMbtilesRasterInfo(8..14, bounds = null, credit = null)
        assertTrue(phoneWorldWindMbtilesTileWanted(info, PhoneWorldWindTile(8, 0, 0)))
        assertTrue(phoneWorldWindMbtilesTileWanted(info, PhoneWorldWindTile(14, 16_383, 16_383)))
        assertFalse(phoneWorldWindMbtilesTileWanted(info, PhoneWorldWindTile(7, 0, 0)))
        assertFalse(phoneWorldWindMbtilesTileWanted(info, PhoneWorldWindTile(15, 0, 0)))
        assertFalse(phoneWorldWindMbtilesTileWanted(info, PhoneWorldWindTile(8, 256, 0)))
        assertFalse(phoneWorldWindMbtilesTileWanted(info, PhoneWorldWindTile(8, 0, -1)))
    }

    @Test
    fun tilesOutsideTheDeclaredBoundsStayEmpty() {
        val info = PhoneMbtilesRasterInfo(0..14, bounds = alps, credit = null)
        val inside = phoneWorldWindTile(46.0, 7.0, 12)
        val outside = phoneWorldWindTile(48.0, 2.0, 12)
        assertTrue(phoneWorldWindMbtilesTileWanted(info, inside))
        assertFalse(phoneWorldWindMbtilesTileWanted(info, outside))
        // The world tile always overlaps the area.
        assertTrue(phoneWorldWindMbtilesTileWanted(info, PhoneWorldWindTile(0, 0, 0)))
    }
}
