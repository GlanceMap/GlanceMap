package com.glancemap.glancemapwearos.presentation.features.navigate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrownRotaryStepsTest {
    @Test
    fun `one detent of 24 px gives one step in the configured direction`() {
        assertEquals(listOf(1), CrownRotarySteps().consume(24f, inverted = true))
        assertEquals(listOf(-1), CrownRotarySteps().consume(24f, inverted = false))
        assertEquals(listOf(-1), CrownRotarySteps().consume(-24f, inverted = true))
    }

    @Test
    fun `small deltas add up and a fast turn gives several steps`() {
        val steps = CrownRotarySteps()

        assertEquals(emptyList<Int>(), steps.consume(10f, inverted = true))
        assertEquals(1, steps.pendingStep(inverted = true))
        assertEquals(listOf(1), steps.consume(14f, inverted = true))
        assertEquals(0, steps.pendingStep(inverted = true))
        assertEquals(listOf(1, 1, 1), steps.consume(80f, inverted = true))
        assertEquals(1, steps.pendingStep(inverted = true))
    }

    @Test
    fun `turning back drops the remainder from the other direction`() {
        val steps = CrownRotarySteps()

        steps.consume(20f, inverted = true)

        assertEquals(emptyList<Int>(), steps.consume(-20f, inverted = true))
        assertEquals(-1, steps.pendingStep(inverted = true))
    }

    @Test
    fun `reset clears the remainder`() {
        val steps = CrownRotarySteps()
        steps.consume(20f, inverted = true)

        steps.reset()

        assertEquals(0, steps.pendingStep(inverted = true))
        assertEquals(emptyList<Int>(), steps.consume(4f, inverted = true))
    }

    @Test
    fun `crown zoom buzz follows the setting and other zoom inputs always buzz`() {
        assertTrue(shouldVibrateForZoom(CROWN_ZOOM_INPUT_SOURCE, crownZoomHapticsEnabled = true))
        assertFalse(shouldVibrateForZoom(CROWN_ZOOM_INPUT_SOURCE, crownZoomHapticsEnabled = false))
        assertTrue(shouldVibrateForZoom("zoom_button", crownZoomHapticsEnabled = false))
        assertTrue(shouldVibrateForZoom("pinch_zoom_out_fallback", crownZoomHapticsEnabled = false))
    }
}
