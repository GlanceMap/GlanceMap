package com.glancemap.glancemapcompanionapp.map.mapsforge

import com.glancemap.glancemapcompanionapp.map.controls.PHONE_MAP_DEFAULT_ZOOM
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteSegment
import com.glancemap.glancemapcompanionapp.map.layers.PhoneMapLayerMutationQueue
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeConfig
import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Rotation
import org.mapsforge.core.model.Tile
import java.io.File

class PhoneOfflineMapsforgeSurfaceTest {
    @Test
    fun rendererWorkDoesNotApplyBeforeEveryReadinessConditionIsTrue() {
        val gate = PhoneMapsforgeRenderWorkGate()
        gate.requestWork()

        listOf(
            PhoneMapViewRenderReadiness(false, 720, 801, true),
            PhoneMapViewRenderReadiness(true, 0, 801, true),
            PhoneMapViewRenderReadiness(true, 720, 0, true),
            PhoneMapViewRenderReadiness(true, 720, 801, false),
        ).forEach { readiness ->
            assertFalse(readiness.isReady)
            assertNull(gate.scheduleIfReady(readiness))
        }
        assertTrue(gate.hasPendingWork())
    }

    @Test
    fun pendingRendererWorkAppliesOnceTheMapViewIsReady() {
        val gate = PhoneMapsforgeRenderWorkGate()
        gate.requestWork()
        val scheduled = requireNotNull(gate.scheduleIfReady(ready()))

        assertTrue(gate.consumeIfCurrent(scheduled, ready()))
        assertFalse(gate.consumeIfCurrent(scheduled, ready()))
        assertFalse(gate.hasPendingWork())
    }

    @Test
    fun pendingRendererWorkCanBeRescheduledAfterReadinessReturns() {
        val gate = PhoneMapsforgeRenderWorkGate()
        gate.requestWork()
        val scheduled = requireNotNull(gate.scheduleIfReady(ready()))
        val notReady = ready().copy(hasHadWindowFocus = false)

        assertFalse(gate.consumeIfCurrent(scheduled, notReady))
        assertTrue(gate.hasPendingWork())

        val rescheduled = requireNotNull(gate.scheduleIfReady(ready()))
        assertNotEquals(scheduled, rescheduled)
        assertFalse(gate.consumeIfCurrent(scheduled, ready()))
        assertTrue(gate.consumeIfCurrent(rescheduled, ready()))
        assertFalse(gate.hasPendingWork())
    }

    @Test
    fun staleDelayedRendererWorkIsIgnored() {
        val gate = PhoneMapsforgeRenderWorkGate()
        gate.requestWork()
        val stale = requireNotNull(gate.scheduleIfReady(ready()))
        assertTrue(gate.consumeIfCurrent(stale, ready()))
        gate.requestWork()
        val current = requireNotNull(gate.scheduleIfReady(ready()))

        assertFalse(gate.consumeIfCurrent(stale, ready().copy(hasHadWindowFocus = false)))
        assertNull(gate.scheduleIfReady(ready()))
        assertTrue(gate.consumeIfCurrent(current, ready()))
    }

    @Test
    fun continuousInputAppliesLatestStateAtTheOriginalDeadlines() {
        val gate = PhoneMapsforgeRenderWorkGate()
        val callbacks = mutableListOf<Pair<Int, Long>>()
        val applied = mutableListOf<Pair<Int, Int>>()
        var latestState = 0
        var maxQueuedCallbacks = 0

        // Input arrives twice as often as the renderer delay, including at each deadline.
        for (timeMs in 0..96 step 8) {
            latestState = timeMs
            gate.requestWork()
            gate.scheduleIfReady(ready())?.let { callbacks += timeMs + 16 to it }
            maxQueuedCallbacks = maxOf(maxQueuedCallbacks, callbacks.size)
            val due = callbacks.filter { it.first <= timeMs }
            callbacks.removeAll(due.toSet())
            due.forEach { (_, ticket) ->
                if (gate.consumeIfCurrent(ticket, ready())) applied += timeMs to latestState
            }
        }

        assertEquals(1, maxQueuedCallbacks)
        assertEquals(listOf(16 to 16, 40 to 40, 64 to 64, 88 to 88), applied)
        assertTrue(gate.hasPendingWork())
        assertEquals(1, callbacks.size)
        assertTrue(gate.consumeIfCurrent(callbacks.single().second, ready()))
        assertEquals(96, latestState)
        assertFalse(gate.hasPendingWork())
    }

    @Test
    fun sameMapAndThemeDoNotRebuildTheBaseLayer() {
        val identity = identity("Bayern_oam.osm.map", "elv-hiking")

        assertEquals(PhoneMapsforgeBaseLayerChange.NONE, phoneMapsforgeBaseLayerChange(identity, identity))
    }

    @Test
    fun mapsforgeCameraConversionPreservesFractionalZoom() {
        val camera = PhoneMapCameraSnapshot(47.5, 11.5, 12.75, 90f)

        val converted = camera.toRendererMapPosition().toPhoneMapCameraSnapshotOrNull()

        assertEquals(12.75, requireNotNull(converted).zoom, 1e-9)
    }

    @Test
    fun rendererPositionCarriesItsRotationSoBearingAndCentreChangeTogether() {
        val camera = PhoneMapCameraSnapshot(47.5, 11.5, 12.75, 90f)
        val rotation = Rotation(-90f, 360f, 740f)

        assertEquals(rotation, camera.toRendererMapPosition(rotation = rotation).rotation)
        assertEquals(Rotation.NULL_ROTATION, camera.toRendererMapPosition().rotation)
    }

    @Test
    fun changingMapSwapsBaseLayerWhileChangingThemeReloadsIt() {
        val bayernHiking = identity("Bayern_oam.osm.map", "elv-hiking")
        val wurzburgHiking = identity("Wurzburg.map", "elv-hiking")
        val bayernCycling = identity("Bayern_oam.osm.map", "elv-cycling")

        assertEquals(
            PhoneMapsforgeBaseLayerChange.MAP_SWAP,
            phoneMapsforgeBaseLayerChange(bayernHiking, wurzburgHiking),
        )
        assertEquals(
            PhoneMapsforgeBaseLayerChange.THEME_RELOAD,
            phoneMapsforgeBaseLayerChange(bayernHiking, bayernCycling),
        )
    }

    @Test
    fun panelResizeCompassOverlayAndLocationUpdatesKeepBaseIdentity() {
        val active = identity("Bayern_oam.osm.map", "elv-hiking")
        val panelResize = active
        val compassUpdate = active
        val overlayUpdate = active
        val locationUpdate = active

        listOf(panelResize, compassUpdate, overlayUpdate, locationUpdate).forEach { update ->
            assertEquals(PhoneMapsforgeBaseLayerChange.NONE, phoneMapsforgeBaseLayerChange(active, update))
        }
    }

    @Test
    fun layerMutationQueueDefersDuringGestureAndFlushesAfterIdle() {
        val queue = PhoneMapLayerMutationQueue()
        val executed = mutableListOf<String>()
        queue.setGestureActive(true)

        assertFalse(queue.submit("base") { executed += "stale" })
        assertFalse(queue.submit("base") { executed += "latest" })
        assertTrue(executed.isEmpty())

        queue.setGestureActive(false)
        queue.drainAfterGestureIdle().forEach { it.invoke() }

        assertEquals(listOf("latest"), executed)
    }

    @Test
    fun rendererCleanupReleasesEachOwnedBundleOnlyOnce() {
        val releaseOnce = PhoneMapsforgeReleaseOnce()
        var releaseCount = 0

        assertTrue(releaseOnce.release { releaseCount += 1 })
        assertFalse(releaseOnce.release { releaseCount += 1 })

        assertEquals(1, releaseCount)
    }

    @Test
    fun firstVisibleDetectorRequiresDrawableTileRatherThanCacheKeyPresence() {
        val tile = Tile(0, 0, 10.toByte(), 256)
        val coverageWithoutDrawable = phoneFirstVisibleTileCoverage(listOf(tile)) { false }
        val coverageWithDrawable = phoneFirstVisibleTileCoverage(listOf(tile)) { candidate -> candidate == tile }

        assertEquals(0, coverageWithoutDrawable.drawableVisibleTiles)
        assertEquals(1, coverageWithDrawable.drawableVisibleTiles)
    }

    @Test
    fun firstVisibleCoverageSamplingIsThrottledAfterTheInitialSample() {
        assertTrue(
            isPhoneFirstVisibleTileCoverageSampleDue(
                lastSampleAtElapsedMs = null,
                nowElapsedMs = 0L,
                sampleIntervalMs = 250L,
            ),
        )
        assertFalse(
            isPhoneFirstVisibleTileCoverageSampleDue(
                lastSampleAtElapsedMs = 1_000L,
                nowElapsedMs = 1_249L,
                sampleIntervalMs = 250L,
            ),
        )
        assertTrue(
            isPhoneFirstVisibleTileCoverageSampleDue(
                lastSampleAtElapsedMs = 1_000L,
                nowElapsedMs = 1_250L,
                sampleIntervalMs = 250L,
            ),
        )
    }

    @Test
    fun initialCameraUsesCurrentViewportOnlyWhenItIsInsideTheSelectedMap() {
        val bounds = BoundingBox(47.0, 11.0, 48.0, 12.0)
        val inside = PhoneMapCameraSnapshot(47.5, 11.5, 14.0)
        val outside = PhoneMapCameraSnapshot(20.0, 0.0, 2.0)

        assertEquals(
            PhoneOfflineInitialCameraReason.CURRENT_VIEWPORT,
            phoneOfflineInitialCameraSelection(inside, cameraContext(bounds, null)).reason,
        )
        assertEquals(
            PhoneOfflineInitialCameraReason.MAP_METADATA,
            phoneOfflineInitialCameraSelection(outside, cameraContext(bounds, bounds.centerPoint)).reason,
        )
        assertEquals(
            12.0,
            phoneOfflineInitialCameraSelection(outside, cameraContext(bounds, bounds.centerPoint)).rendererZoom,
            0.0,
        )
    }

    @Test
    fun defaultPhoneZoomIsAUsefulHikingScaleAndOfflineCameraClampsIt() {
        assertEquals(14.0, PHONE_MAP_DEFAULT_ZOOM, 0.0)
        val selection =
            phoneOfflineInitialCameraSelection(
                requested = PhoneMapCameraSnapshot(47.5, 11.5, 30.0),
                context = cameraContext(BoundingBox(47.0, 11.0, 48.0, 12.0), null),
            )

        assertEquals(18.0, selection.camera.zoom, 0.0)

        val fallback =
            phoneOfflineInitialCameraSelection(
                requested = PhoneMapCameraSnapshot(20.0, 0.0, PHONE_MAP_DEFAULT_ZOOM),
                context = cameraContext(BoundingBox(47.0, 11.0, 48.0, 12.0), null).copy(mapStartZoom = null),
            )
        assertEquals(PHONE_MAP_DEFAULT_ZOOM, fallback.camera.zoom, 0.0)
        assertEquals(PhoneOfflineInitialCameraReason.DEFAULT, fallback.reason)
    }

    @Test
    fun initialOfflineViewportConvertsMapLibreZoomToTheActualMapsforgeScale() {
        val bounds = BoundingBox(47.0, 11.0, 48.0, 12.0)
        val selection =
            phoneOfflineInitialCameraSelection(
                requested = PhoneMapCameraSnapshot(47.5, 11.5, 14.0),
                context = cameraContext(bounds, null),
                mapsforgeTileSizePx = 256.0,
                mapLibrePixelRatio = 1.0,
            )

        assertEquals(15.0, selection.rendererZoom, 0.0)
    }

    @Test
    fun mapsforgeRotationUsesTheInverseSemanticBearing() {
        assertEquals(-90f, mapsforgeRotationDegreesFor(90f), 0.001f)
        assertEquals(90f, mapsforgeMapBearingDegrees(-90f), 0.001f)
    }

    @Test
    fun mapsforgeSelectionRoundTripsThroughRotationAndViewportOffsets() {
        val viewportWidth = 720
        val viewportHeight = 1000
        val mapViewCenterX = 0.5
        val mapViewCenterY = 0.82
        val viewportOffsetX = viewportWidth * (mapViewCenterX - 0.5)
        val viewportOffsetY = viewportHeight * (mapViewCenterY - 0.5)
        val rotationPivot = Point(viewportWidth / 2.0, viewportHeight / 2.0)
        val projectedPoint = Point(428.0, 444.0)

        val screenPoint =
            phoneMapsforgeScreenPointForMapPoint(
                point = projectedPoint,
                pivot = rotationPivot,
                rotationDegrees = 37.0,
                offsetX = viewportOffsetX,
                offsetY = viewportOffsetY,
            )
        val recoveredPoint =
            phoneMapsforgeMapPointFromScreen(
                point = Point(screenPoint.x.toDouble(), screenPoint.y.toDouble()),
                pivot = rotationPivot,
                rotationDegrees = 37.0,
                offsetX = viewportOffsetX,
                offsetY = viewportOffsetY,
            )

        assertEquals(projectedPoint.x, recoveredPoint.x, 0.01)
        assertEquals(projectedPoint.y, recoveredPoint.y, 0.01)
        assertEquals(
            (rotationPivot.y + viewportOffsetY).toFloat(),
            phoneMapsforgeScreenPointForMapPoint(
                rotationPivot,
                rotationPivot,
                37.0,
                offsetX = viewportOffsetX,
                offsetY = viewportOffsetY,
            ).y,
            0.0f,
        )
    }

    @Test
    fun nativeRotationTrackerReportsOnlyMeaningfulTwoFingerBearingChanges() {
        val tracker = PhoneMapsforgeRotationGestureTracker()
        tracker.onTouch(PhoneMapsforgeTouchAction.DOWN, pointerCount = 1)
        tracker.onTouch(PhoneMapsforgeTouchAction.POINTER_DOWN, pointerCount = 2)

        assertNull(tracker.observeBearing(0f, reportUserRotation = true))
        assertEquals(90f, requireNotNull(tracker.observeBearing(90f, reportUserRotation = true)), 0.001f)
        assertNull(tracker.observeBearing(90.2f, reportUserRotation = true))
        assertEquals(91f, requireNotNull(tracker.observeBearing(91f, reportUserRotation = true)), 0.001f)
    }

    @Test
    fun panPinchAndPointerLiftDoNotCreateRotationCallbacks() {
        val tracker = PhoneMapsforgeRotationGestureTracker()
        tracker.onTouch(PhoneMapsforgeTouchAction.DOWN, pointerCount = 1)
        tracker.onTouch(PhoneMapsforgeTouchAction.MOVE, pointerCount = 1)
        assertNull(tracker.observeBearing(45f, reportUserRotation = true))

        tracker.onTouch(PhoneMapsforgeTouchAction.POINTER_DOWN, pointerCount = 2)
        assertNull(tracker.observeBearing(45f, reportUserRotation = true))
        tracker.onTouch(PhoneMapsforgeTouchAction.MOVE, pointerCount = 2)
        assertNull(tracker.observeBearing(45f, reportUserRotation = true))

        tracker.onTouch(PhoneMapsforgeTouchAction.POINTER_UP, pointerCount = 2)
        assertNull(tracker.observeBearing(90f, reportUserRotation = true))

        tracker.onTouch(PhoneMapsforgeTouchAction.POINTER_DOWN, pointerCount = 2)
        assertNull(tracker.observeBearing(90f, reportUserRotation = true))
        tracker.onTouch(PhoneMapsforgeTouchAction.MOVE, pointerCount = 2)
        assertEquals(120f, requireNotNull(tracker.observeBearing(120f, reportUserRotation = true)), 0.001f)
    }

    @Test
    fun programmaticRotationIsObservedButNeverReportedAsUserRotation() {
        val tracker = PhoneMapsforgeRotationGestureTracker()
        tracker.onTouch(PhoneMapsforgeTouchAction.DOWN, pointerCount = 1)
        tracker.onTouch(PhoneMapsforgeTouchAction.POINTER_DOWN, pointerCount = 2)

        assertNull(tracker.observeBearing(0f, reportUserRotation = false))
        assertNull(tracker.observeBearing(45f, reportUserRotation = false))
        assertEquals(90f, requireNotNull(tracker.observeBearing(90f, reportUserRotation = true)), 0.001f)
    }

    @Test
    fun slowRotationAccumulatesUntilItIsMeaningful() {
        val tracker = PhoneMapsforgeRotationGestureTracker()
        tracker.onTouch(PhoneMapsforgeTouchAction.POINTER_DOWN, pointerCount = 2)
        assertNull(tracker.observeBearing(0f, reportUserRotation = true))
        assertNull(tracker.observeBearing(0.25f, reportUserRotation = true))
        assertNull(tracker.observeBearing(0.5f, reportUserRotation = true))
        assertEquals(0.75f, requireNotNull(tracker.observeBearing(0.75f, reportUserRotation = true)), 0.001f)
        assertNull(tracker.observeBearing(1f, reportUserRotation = true))
        assertNull(tracker.observeBearing(1.25f, reportUserRotation = true))
        assertEquals(1.5f, requireNotNull(tracker.observeBearing(1.5f, reportUserRotation = true)), 0.001f)
    }

    @Test
    fun slowRotationCrossesNorthAndRebasesAfterProgrammaticChanges() {
        val tracker = PhoneMapsforgeRotationGestureTracker()
        tracker.onTouch(PhoneMapsforgeTouchAction.POINTER_DOWN, pointerCount = 2)
        assertNull(tracker.observeBearing(359.75f, reportUserRotation = true))
        assertNull(tracker.observeBearing(0f, reportUserRotation = true))
        assertNull(tracker.observeBearing(0.25f, reportUserRotation = true))
        assertEquals(0.5f, requireNotNull(tracker.observeBearing(0.5f, reportUserRotation = true)), 0.001f)
        assertNull(tracker.observeBearing(180f, reportUserRotation = false))
        assertNull(tracker.observeBearing(180.25f, reportUserRotation = true))
        assertEquals(180.75f, requireNotNull(tracker.observeBearing(180.75f, reportUserRotation = true)), 0.001f)
    }

    @Test
    fun mapsforgeSegmentsKeepEachRouteSegmentSeparate() {
        val segments =
            listOf(
                PhoneMapRouteSegment(listOf(GeoPoint(45.0, 6.0), GeoPoint(45.1, 6.1))),
                PhoneMapRouteSegment(listOf(GeoPoint(45.2, 6.2), GeoPoint(45.3, 6.3))),
            )

        val mapsforgeSegments = segments.toMapsforgeSegments()

        assertEquals(listOf(2, 2), mapsforgeSegments.map { it.size })
        assertEquals(45.2, mapsforgeSegments[1].first().latitude, 0.0)
    }

    @Test
    fun mapsforgeViewportUsesVisibleBoundsAndZoom() {
        val viewport = mapsforgeViewportOrNull(BoundingBox(45.0, 6.0, 46.0, 7.0), 14)

        requireNotNull(viewport)
        assertEquals(45.0, viewport.minLat, 0.0)
        assertEquals(7.0, viewport.maxLon, 0.0)
        assertEquals(14.0, viewport.zoom, 0.0)
        assertNull(mapsforgeViewportOrNull(bounds = null, zoom = 14))
    }

    @Test
    fun mapIdentityChangesOnlyForDifferentSelectedFiles() {
        val wurzburg = PhoneOfflineMap(File("/maps/Wurzburg.map"))
        val bayern = PhoneOfflineMap(File("/maps/Bayern_oam.osm.map"))

        assertNotEquals(wurzburg.rendererIdentity, bayern.rendererIdentity)
        assertEquals(bayern.rendererIdentity, PhoneOfflineMap(File("/maps/Bayern_oam.osm.map")).rendererIdentity)
    }

    private fun ready() = PhoneMapViewRenderReadiness(true, 720, 801, true)

    private fun cameraContext(
        bounds: BoundingBox,
        start: org.mapsforge.core.model.LatLong?,
    ): PhoneOfflineMapCameraContext =
        PhoneOfflineMapCameraContext(
            bounds = bounds,
            mapStart = start,
            mapStartZoom = 12,
            zoomMin = 8,
            zoomMax = 18,
        )

    private fun identity(
        mapName: String,
        styleId: String,
    ): PhoneMapsforgeBaseLayerIdentity =
        PhoneMapsforgeBaseLayerIdentity(
            mapIdentity = "/maps/$mapName",
            themeConfig = PhoneOfflineThemeConfig("elevate", styleId),
        )

    @Test
    fun baseLayerOpacityUpdateClampsAndSkipsEquivalentValues() {
        assertEquals(0.4f, phoneOfflineBaseLayerOpacityUpdate(1f, 0.4f)!!, 0f)
        assertEquals(0f, phoneOfflineBaseLayerOpacityUpdate(0.4f, -1f)!!, 0f)
        assertEquals(1f, phoneOfflineBaseLayerOpacityUpdate(0.4f, 2f)!!, 0f)
        assertNull(phoneOfflineBaseLayerOpacityUpdate(0.4f, 0.4005f))
    }
}
