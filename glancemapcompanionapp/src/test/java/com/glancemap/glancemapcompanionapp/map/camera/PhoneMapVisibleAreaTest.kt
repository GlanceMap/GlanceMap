package com.glancemap.glancemapcompanionapp.map.camera

import com.glancemap.glancemapcompanionapp.map.offline.bundle.fraction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

class PhoneMapVisibleAreaTest {
    @Test
    fun onlyADockedPanelsOwnHeightChangeKeepsABrowsedMapInPlace() {
        val open = PhoneMapPanelCover(bottomInsetPx = 800, windowHeightPx = 2_000)

        assertTrue(open.isPanelResizeOf(PhoneMapPanelCover(windowHeightPx = 2_000)))
        assertTrue(open.copy(bottomInsetPx = 900).isPanelResizeOf(open))
        assertFalse(open.isPanelResizeOf(open))

        // The first size, a turned or folded window and a half-screen panel change more than the panel's height.
        assertFalse(open.isPanelResizeOf(PhoneMapPanelCover()))
        assertFalse(open.copy(bottomInsetPx = 500, windowHeightPx = 1_200).isPanelResizeOf(open))
        val beside = PhoneMapPanelCover(sideInsets = PhoneMapSideInsets(rightPx = 900), windowHeightPx = 2_000)
        assertFalse(beside.isPanelResizeOf(open))
    }

    @Test
    fun panelHeightMatchesTheScaffoldSizingItReplaces() {
        listOf(0f, 0.2f, 0.35f, 0.6f, 1f).forEach { fraction ->
            val height = 2_000
            val launcher = 125
            val legacy = ((height * fraction).roundToInt() - launcher.coerceAtMost(height)).coerceAtLeast(0)
            assertEquals(legacy, mapToolPortraitPanelHeightPx(height, fraction, launcher))
        }
        assertEquals(0, mapToolPortraitPanelHeightPx(heightPx = 100, panelFraction = 0.5f, launcherHeightPx = 200))
    }

    @Test
    fun closingDragSlidesThePanelDownUntilItIsGone() {
        // 2000 * 0.2 - 125 = 275 px of panel under the toolbar.
        assertEquals(275, mapToolPortraitPanelHeightPx(2_000, 0.2f, 125, closeOverscrollPx = 0f))
        assertEquals(175, mapToolPortraitPanelHeightPx(2_000, 0.2f, 125, closeOverscrollPx = 100f))
        assertEquals(0, mapToolPortraitPanelHeightPx(2_000, 0.2f, 125, closeOverscrollPx = 900f))
        assertEquals(275, mapToolPortraitPanelHeightPx(2_000, 0.2f, 125, closeOverscrollPx = -40f))
    }

    @Test
    fun visibleCentreIsTheMiddleOfTheUncoveredPart() {
        assertEquals(1_000f, phoneMapVisibleCenterYPx(rendererHeightPx = 2_000, bottomInsetPx = 0))
        assertEquals(700f, phoneMapVisibleCenterYPx(rendererHeightPx = 2_000, bottomInsetPx = 600))
        assertEquals(1_000f, phoneMapVisibleCenterYPx(rendererHeightPx = 2_000, bottomInsetPx = -50))
        assertEquals(1, phoneMapVisibleHeightPx(rendererHeightPx = 2_000, bottomInsetPx = 5_000))
    }

    @Test
    fun visibleCentreMovesIntoTheHalfAHalfScreenPanelLeaves() {
        assertEquals(1_000f, phoneMapVisibleCenterXPx(2_000, PhoneMapSideInsets.NONE))
        // Panel on the right half (left-to-right layout): the centre of the left half.
        assertEquals(500f, phoneMapVisibleCenterXPx(2_000, PhoneMapSideInsets(rightPx = 1_000)))
        // Panel on the left half (right-to-left layout): the centre of the right half.
        assertEquals(1_500f, phoneMapVisibleCenterXPx(2_000, PhoneMapSideInsets(leftPx = 1_000)))
        assertEquals(1_000f, phoneMapVisibleCenterXPx(2_000, PhoneMapSideInsets(leftPx = -40, rightPx = -40)))
        // A panel wider than the renderer still leaves a centre on screen.
        assertEquals(0.5f, phoneMapVisibleCenterXPx(2_000, PhoneMapSideInsets(rightPx = 5_000)))
    }

    @Test
    fun rendererCentreFractionKeepsTheVisiblePosition() {
        val renderer = 2_000
        val inset = 600
        val visible = renderer - inset
        // Centre anchor: the camera centre stays in the middle of the visible area.
        assertEquals(
            visible * 0.5f,
            phoneMapRendererCenterFraction(0.5f, renderer, inset) * renderer,
            0.01f,
        )
        // Lower anchor: the same share of the visible height as before.
        assertEquals(
            visible * 0.82f,
            phoneMapRendererCenterFraction(0.82f, renderer, inset) * renderer,
            0.01f,
        )
        assertEquals(0.5f, phoneMapRendererCenterFraction(0.5f, renderer, 0), 0f)
        assertEquals(0.5f, phoneMapRendererCenterFraction(0.5f, rendererHeightPx = 0, bottomInsetPx = 10), 0f)
    }
}
