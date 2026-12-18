package com.glancemap.glancemapwearos.presentation.features.navigate

/** Zoom input source the Navigate screen reports for crown and rotating-bezel zoom. */
internal const val CROWN_ZOOM_INPUT_SOURCE = "rotary_crown"

// Keep the threshold low enough that a single crown detent feels immediate.
private const val CROWN_ROTARY_STEP_THRESHOLD_PX = 24f

/** Whether an applied zoom from [inputSource] should give the short zoom buzz. */
internal fun shouldVibrateForZoom(
    inputSource: String,
    crownZoomHapticsEnabled: Boolean,
): Boolean = inputSource != CROWN_ZOOM_INPUT_SOURCE || crownZoomHapticsEnabled

/** Turns crown or bezel scroll pixels into whole zoom steps. */
internal class CrownRotarySteps {
    private var pendingPx = 0f

    fun reset() {
        pendingPx = 0f
    }

    /**
     * Adds [deltaPx] and returns the zoom steps it completes, in order. Turning the other way first
     * drops the remainder left from the previous direction.
     */
    fun consume(
        deltaPx: Float,
        inverted: Boolean,
    ): List<Int> {
        if (pendingPx != 0f && (pendingPx > 0f) != (deltaPx > 0f)) {
            pendingPx = 0f
        }
        pendingPx += deltaPx
        val positiveStep = positiveStep(inverted)
        val steps = mutableListOf<Int>()
        while (pendingPx >= CROWN_ROTARY_STEP_THRESHOLD_PX) {
            steps += positiveStep
            pendingPx -= CROWN_ROTARY_STEP_THRESHOLD_PX
        }
        while (pendingPx <= -CROWN_ROTARY_STEP_THRESHOLD_PX) {
            steps += -positiveStep
            pendingPx += CROWN_ROTARY_STEP_THRESHOLD_PX
        }
        return steps
    }

    /** The step the not-yet-complete remainder is heading towards, or 0 when there is none. */
    fun pendingStep(inverted: Boolean): Int =
        when {
            pendingPx > 0f -> positiveStep(inverted)
            pendingPx < 0f -> -positiveStep(inverted)
            else -> 0
        }

    private fun positiveStep(inverted: Boolean): Int = if (inverted) +1 else -1
}
