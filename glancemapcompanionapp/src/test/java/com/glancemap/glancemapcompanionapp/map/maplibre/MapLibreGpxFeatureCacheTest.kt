package com.glancemap.glancemapcompanionapp.map.maplibre

import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxOverlay
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteSegment
import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test

class MapLibreGpxFeatureCacheTest {
    @Test
    fun reusesUnchangedFeaturesAndInvalidatesChangedOrRemovedRoutes() {
        val cache = MapLibreGpxFeatureCache()
        val settings = PhoneMapGpxSettings()
        val segment = PhoneMapRouteSegment(listOf(GeoPoint(1.0, 2.0), GeoPoint(1.1, 2.1)))
        val route = PhoneMapGpxOverlay("route", "Route", listOf(segment))
        val first = cache.features(listOf(route), settings).single()
        assertSame(first, cache.features(listOf(route.copy()), settings).single())
        val altered = settings.copy(trackWidth = settings.trackWidth + 1)
        val changed = cache.features(listOf(route), altered).single()
        assertNotSame(first, changed)
        cache.features(emptyList(), settings)
        assertNotSame(changed, cache.features(listOf(route), altered).single())
    }

    @Test
    fun recordingUpdateRetainsOtherRouteAndRebuildsRecording() {
        val cache = MapLibreGpxFeatureCache()
        val settings = PhoneMapGpxSettings()
        val segment = PhoneMapRouteSegment(listOf(GeoPoint(1.0, 2.0), GeoPoint(1.1, 2.1)))
        val route = PhoneMapGpxOverlay("route", "Route", listOf(segment))
        val recording = PhoneMapGpxOverlay("recording", "Recording", listOf(segment), renderRevision = 1)
        val first = cache.features(listOf(route, recording), settings)
        val next = cache.features(listOf(route, recording.copy(renderRevision = 2)), settings)
        assertSame(first[0], next[0])
        assertNotSame(first[1], next[1])
        assertEquals(first[1].toJson(), next[1].toJson())
    }
}
