package com.glancemap.glancemapcompanionapp.map.mapsforge

import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxColorMode
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxOverlay
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneOfflineMapsforgeOverlayLayersTest {
    private val solid = PhoneMapGpxSettings(colorMode = PhoneMapGpxColorMode.SOLID, directionArrowsEnabled = false)
    private val previous = liveOverlay(revision = 4L, baseRevision = 3L)
    private val next = liveOverlay(revision = 5L, baseRevision = 4L)

    private fun liveOverlay(
        revision: Long?,
        baseRevision: Long?,
    ) = PhoneMapGpxOverlay(
        id = "live",
        displayName = "Recording",
        segments = emptyList(),
        renderRevision = revision,
        renderBaseRevision = baseRevision,
    )

    private fun canAppend(
        overlay: PhoneMapGpxOverlay = next,
        previousOverlay: PhoneMapGpxOverlay? = previous,
        appliedSettings: PhoneMapGpxSettings = solid,
        currentSettings: PhoneMapGpxSettings = solid,
        layerCountMatchesSegments: Boolean = true,
    ) = canAppendPhoneLiveGpxTail(overlay, previousOverlay, appliedSettings, currentSettings, layerCountMatchesSegments)

    @Test
    fun liveTailFollowingTheAppliedRevisionIsAppended() {
        assertTrue(canAppend())
    }

    @Test
    fun overlayWithoutRevisionIsRebuilt() {
        assertFalse(canAppend(overlay = liveOverlay(revision = null, baseRevision = 4L)))
    }

    @Test
    fun skippedRevisionIsRebuilt() {
        assertFalse(canAppend(previousOverlay = liveOverlay(revision = 3L, baseRevision = 2L)))
        assertFalse(canAppend(previousOverlay = null))
    }

    @Test
    fun changedOrStyledAppearanceIsRebuilt() {
        assertFalse(canAppend(appliedSettings = solid.copy(trackWidth = solid.trackWidth + 1f)))
        val elevation = solid.copy(colorMode = PhoneMapGpxColorMode.ELEVATION)
        assertFalse(canAppend(appliedSettings = elevation, currentSettings = elevation))
    }

    @Test
    fun directionArrowsDrawnOnTheirOwnLayerKeepTheLiveTailAppend() {
        val arrows = solid.copy(directionArrowsEnabled = true)
        assertTrue(canAppend(appliedSettings = arrows, currentSettings = arrows))
    }

    @Test
    fun liveRecordingGoesAboveTheOtherTracksAndUnderTheMarkers() {
        // Base map at 0, two tracks at 1 and 2, markers from 3; -1 is the recording's own layer, not added yet.
        assertEquals(1, phoneGpxInsertionIndex(baseIndex = 0, layerCount = 5))
        assertEquals(3, phoneGpxInsertionIndex(baseIndex = 0, layerCount = 5, belowIndices = listOf(1, 2, -1)))
        assertEquals(1, phoneGpxInsertionIndex(baseIndex = 0, layerCount = 3, belowIndices = listOf(-1)))
        assertEquals(5, phoneGpxInsertionIndex(baseIndex = -1, layerCount = 5, belowIndices = listOf(1, 2)))
    }

    @Test
    fun changedSegmentCountIsRebuilt() {
        assertFalse(canAppend(layerCountMatchesSegments = false))
    }
}
