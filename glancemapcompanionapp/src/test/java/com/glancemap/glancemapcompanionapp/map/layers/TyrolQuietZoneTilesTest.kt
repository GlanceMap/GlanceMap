package com.glancemap.glancemapcompanionapp.map.layers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class TyrolQuietZoneTilesTest {
    private val answer =
        """
        {"type":"FeatureCollection","features":[
          {"type":"Feature","id":1,"geometry":{"type":"Polygon","coordinates":[
            [[11.25,47.0],[11.3,47.0],[11.3,47.05],[11.25,47.0]],
            [[11.27,47.01],[11.28,47.01],[11.28,47.02],[11.27,47.01]]]}},
          {"type":"Feature","id":2,"geometry":{"type":"MultiPolygon","coordinates":[
            [[[12.0,47.0],[12.1,47.0],[12.1,47.1],[12.0,47.0]]],
            [[[12.4,47.2],[12.5,47.2],[12.5,47.3],[12.4,47.2]]]]}},
          {"type":"Feature","id":3,"geometry":null}]}
        """.trimIndent()

    @Test
    fun zonesKeepTheirHolesAndSeparateParts() {
        val zones = parseQuietZones(answer)

        assertEquals(listOf(2, 2), zones.map { it.rings.size })
        // 11.25 degrees east is 0.53125 of the way round; 47 degrees north is just over 35 % of the way down.
        val outline = zones.first().rings.first()
        val (x, y) = outline.toList()
        assertEquals(0.53125, x, 1e-9)
        assertEquals(0.351_726, y, 1e-6)
    }

    @Test
    fun aTileDrawsOnlyTheZonesThatReachIt() {
        val (first, second) = parseQuietZones(answer)

        // Zoom 9, tile 272/180: 11.25 to 11.95 east, 46.56 to 47.04 north.
        val tile = QuietZoneTile(9, 272, 180)
        assertTrue(first.touches(tile))
        assertFalse(second.touches(tile))
        assertTrue(second.touches(QuietZoneTile(9, 273, 180)))
        assertFalse(first.touches(QuietZoneTile(9, 272, 182)))
    }

    @Test
    fun onlyTilePathsAreAnswered() {
        assertEquals(QuietZoneTile(12, 2175, 1441), quietZoneTile("/12/2175/1441.png"))
        assertNull(quietZoneTile("/19/1/1.png"))
        assertNull(quietZoneTile("/12/2175.png"))
    }

    @Test
    fun anErrorFromTheServiceIsNotTakenForNoZones() {
        assertThrows(RuntimeException::class.java) {
            parseQuietZones("""{"error":{"code":400,"message":"Invalid query"}}""")
        }
    }
}
