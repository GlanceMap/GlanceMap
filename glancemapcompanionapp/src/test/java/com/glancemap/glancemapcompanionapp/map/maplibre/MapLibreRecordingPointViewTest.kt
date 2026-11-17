package com.glancemap.glancemapcompanionapp.map.maplibre

import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Test
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

class MapLibreRecordingPointViewTest {
    @Test
    fun buildingRecordingLineDoesNotTraverseItsHistory() {
        var reads = 0
        val original = listOf(GeoPoint(46.0, 7.0), GeoPoint(46.1, 7.1), GeoPoint(46.2, 7.2))
        val points =
            object : AbstractList<GeoPoint>() {
                override val size: Int = original.size

                override fun get(index: Int): GeoPoint {
                    reads++
                    return original[index]
                }
            }
        val line = LineString.fromLngLats(mapLibreRecordingPointView(points))
        assertEquals(0, reads)
        assertEquals(7.1, line.coordinates()[1].longitude(), 0.0)
        assertEquals(46.1, line.coordinates()[1].latitude(), 0.0)
        val expectedPoints = original.map { Point.fromLngLat(it.longitude, it.latitude) }
        val expected = LineString.fromLngLats(expectedPoints)
        assertEquals(expected.toJson(), line.toJson())
    }
}
