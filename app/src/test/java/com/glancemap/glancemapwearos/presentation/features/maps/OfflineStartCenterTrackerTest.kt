package com.glancemap.glancemapwearos.presentation.features.maps

import com.glancemap.glancemapwearos.presentation.features.gpx.GpxTrackDetails
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mapsforge.core.model.LatLong

class OfflineStartCenterTrackerTest {
    private val tracker = OfflineStartCenterTracker()
    private val map = "/maps/alps.map"
    private val noGpx = emptyList<GpxTrackDetails>()

    @Test
    fun startCenterIsAppliedOncePerContext() {
        assertTrue(tracker.shouldApply(map, noGpx))
        tracker.markHandled(map, noGpx)
        assertFalse(tracker.shouldApply(map, noGpx))
        // Activating a track is a new context: center again.
        assertTrue(tracker.shouldApply(map, listOf(track("a"))))
    }

    @Test
    fun choosingAMapForcesTheStartCenterUntilConsumed() {
        tracker.onSelectedMapPathChanged(" $map ")
        assertTrue(tracker.shouldForce(map, noGpx))
        tracker.consumeForced(map, noGpx)
        assertFalse(tracker.shouldForce(map, noGpx))
    }

    @Test
    fun aNewActiveTrackForcesTheStartCenter() {
        val gpx = listOf(track("a"))
        tracker.shouldApply(map, gpx)
        assertTrue(tracker.shouldForce(map, gpx))
    }

    @Test
    fun viewportIsSavedOnlyAfterTheStartCenterAndRestoredForTheSameContext() {
        val center = LatLong(45.9, 6.8)
        tracker.saveViewport(map, noGpx, center, zoomLevel = 14)
        assertNull(tracker.restoreViewport(map, noGpx))

        tracker.markHandled(map, noGpx)
        tracker.saveViewport(map, noGpx, center, zoomLevel = 14)
        assertEquals(center to 14, tracker.restoreViewport(map, noGpx))
        assertEquals(center, tracker.savedCenter)
        assertNull(tracker.restoreViewport(map, listOf(track("a"))))
        // A saved viewport for this context wins over a forced start center.
        tracker.onSelectedMapPathChanged(map)
        assertFalse(tracker.shouldForce(map, noGpx))
    }

    @Test
    fun leavingOfflineModeForgetsTheViewportAndTheForcedCenter() {
        tracker.onSelectedMapPathChanged(map)
        tracker.markHandled(map, noGpx)
        tracker.saveViewport(map, noGpx, LatLong(45.9, 6.8), zoomLevel = 14)

        tracker.clearViewportMemory()
        assertNull(tracker.savedCenter)
        assertFalse(tracker.shouldForce(map, noGpx))
        assertTrue(tracker.shouldApply(map, noGpx))
    }

    @Test
    fun reselectingTheSameMapKeepsTheAppliedState() {
        tracker.onSelectedMapPathChanged(map)
        tracker.markHandled(map, noGpx)
        tracker.onSelectedMapPathChanged(map)
        assertFalse(tracker.shouldApply(map, noGpx))
    }

    private fun track(id: String) =
        GpxTrackDetails(
            id = id,
            points = listOf(LatLong(45.0, 6.0)),
            title = id,
            distance = 0.0,
            elevationGain = 0.0,
            startPoint = LatLong(45.0, 6.0),
            endPoint = LatLong(45.0, 6.0),
        )
}
