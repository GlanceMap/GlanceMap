package com.glancemap.glancemapcompanionapp.map.maplibre

import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxOverlay
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteSegment
import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.maplibre.geojson.Feature
import org.maplibre.geojson.LineString

class MapLibreGpxFeatureCacheTest {
    private val cache = MapLibreGpxFeatureCache()
    private val settings = PhoneMapGpxSettings()
    private val segment = PhoneMapRouteSegment(listOf(GeoPoint(1.0, 2.0), GeoPoint(1.1, 2.1)))
    private val route = PhoneMapGpxOverlay("route", "Route", listOf(segment))

    @Test
    fun reusesUnchangedFeaturesAndInvalidatesChangedOrRemovedRoutes() {
        val first = features(route).single()
        assertTrue(cache.changed)
        assertSame(first, features(route.copy()).single())
        assertFalse(cache.changed)
        val altered = settings.copy(trackWidth = settings.trackWidth + 1)
        cache.update(listOf(route), altered)
        val changed = cache.features.single()
        assertTrue(cache.changed)
        assertNotSame(first, changed)
        features()
        assertTrue(cache.changed)
        cache.update(listOf(route), altered)
        assertNotSame(changed, cache.features.single())
    }

    @Test
    fun aNewPositionSendsOnlyTheRecordingsNewestPoints() {
        cache.update(listOf(route, recording(count = 600, revision = 1)), settings)
        val settled = cache.features
        assertEquals(listOf(2, 513), settled.map { it.pointCount() })
        assertEquals(listOf(600 - 512), cache.tailFeatures.map { it.pointCount() })

        cache.update(listOf(route, recording(count = 601, revision = 2)), settings)

        assertFalse(cache.changed)
        assertTrue(cache.tailChanged)
        assertEquals(settled, cache.features)
        assertEquals(listOf(601 - 512), cache.tailFeatures.map { it.pointCount() })

        cache.update(listOf(route, recording(count = 601, revision = 2)), settings)
        assertFalse(cache.tailChanged)
    }

    @Test
    fun theSettledPartGrowsAndFollowsLateCorrections() {
        cache.update(listOf(recording(count = 600, revision = 1)), settings)

        cache.update(listOf(recording(count = 800, revision = 2)), settings)
        assertTrue(cache.changed)
        assertEquals(769, cache.features.single().pointCount())

        // A correction of point 300 may not leave the old point in the settled part.
        cache.update(listOf(recording(count = 801, revision = 3, firstChanged = 300)), settings)
        assertTrue(cache.changed)
        assertEquals(257, cache.features.single().pointCount())
        assertEquals(801 - 256, cache.tailFeatures.single().pointCount())
    }

    @Test
    fun aSkippedRevisionSendsTheSettledPartAgain() {
        cache.update(listOf(recording(count = 600, revision = 1)), settings)

        cache.update(listOf(recording(count = 602, revision = 3)), settings)

        assertTrue(cache.changed)
    }

    @Test
    fun aShortOrFinishedRecordingLeavesNothingBehind() {
        cache.update(listOf(recording(count = 20, revision = 1)), settings)
        assertTrue(cache.features.isEmpty())
        assertEquals(20, cache.tailFeatures.single().pointCount())

        features()

        assertTrue(cache.tailChanged)
        assertTrue(cache.tailFeatures.isEmpty())
    }

    @Test
    fun bothPartsKeepPausesApart() {
        val points = points(700)
        val paused =
            recording(count = 700, revision = 1).copy(
                segments =
                    listOf(
                        PhoneMapRouteSegment(points.subList(0, 520), recordingStartIndex = 0),
                        PhoneMapRouteSegment(points.subList(519, 521), recordingStartIndex = 519, isGap = true),
                        PhoneMapRouteSegment(points.subList(520, 700), recordingStartIndex = 520),
                    ),
            )

        cache.update(listOf(paused), settings)

        assertEquals(listOf(513), cache.features.map { it.pointCount() })
        assertEquals(listOf(8, 2, 180), cache.tailFeatures.map { it.pointCount() })
    }

    private fun features(vararg overlays: PhoneMapGpxOverlay): List<Feature> {
        cache.update(overlays.toList(), settings)
        return cache.features
    }

    private fun recording(
        count: Int,
        revision: Long,
        firstChanged: Int = count - 3,
    ) = PhoneMapGpxOverlay(
        id = "recording",
        displayName = "Recording",
        segments = listOf(PhoneMapRouteSegment(points(count), recordingStartIndex = 0)),
        renderRevision = revision,
        renderBaseRevision = revision - 1,
        renderStartIndex = firstChanged.coerceAtLeast(0),
    )

    private fun points(count: Int) = List(count) { index -> GeoPoint(45.0 + index * 1e-5, 6.0) }

    private fun Feature.pointCount(): Int = (geometry() as LineString).coordinates().size
}
