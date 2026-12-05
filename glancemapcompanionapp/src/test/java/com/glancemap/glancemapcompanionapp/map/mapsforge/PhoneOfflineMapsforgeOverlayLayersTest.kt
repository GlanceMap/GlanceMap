package com.glancemap.glancemapcompanionapp.map.mapsforge

import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxColorMode
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxOverlay
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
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
        val arrows = solid.copy(directionArrowsEnabled = true)
        assertFalse(canAppend(appliedSettings = arrows, currentSettings = arrows))
    }

    @Test
    fun changedSegmentCountIsRebuilt() {
        assertFalse(canAppend(layerCountMatchesSegments = false))
    }
}
