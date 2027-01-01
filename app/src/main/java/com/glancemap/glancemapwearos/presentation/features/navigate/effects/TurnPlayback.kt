package com.glancemap.glancemapwearos.presentation.features.navigate.effects

import com.glancemap.glancemapwearos.domain.sensors.CompassHeadingSample
import com.glancemap.glancemapwearos.presentation.features.navigate.angleDeltaDeg
import kotlin.math.exp

/**
 * Draws a turn from the times the sensor measured it. Google's heading can advance in alternating small and big
 * steps (OPWWE251), which shows as an uneven turn. The mean of two neighbouring samples has no such steps, and
 * following it at a steady delay behind the sensor keeps the display and sensor rates apart.
 */
internal class TurnPlayback {
    private var delayMs = Double.NaN

    fun reset() {
        delayMs = Double.NaN
    }

    /** The heading to approach on the frame at [frameAtMs], or null when the samples cannot carry the turn. */
    fun headingAt(
        samples: List<CompassHeadingSample>,
        frameAtMs: Double,
    ): Float? {
        if (samples.size < MIN_SAMPLES || frameAtMs - samples.last().arrivedAtMs > MAX_SAMPLE_AGE_MS) {
            reset()
            return null
        }
        val wantedDelayMs = samples.map { it.arrivedAtMs - it.measuredAtMs }.average() + DELAY_MARGIN_MS
        // The sensor's delay changes between sessions; a slow approach keeps the turn even meanwhile.
        delayMs = if (delayMs.isNaN()) wantedDelayMs else delayMs + (wantedDelayMs - delayMs) * DELAY_APPROACH
        return headingMeasuredAt(samples.neighbourMeans(), frameAtMs - delayMs)
    }

    private fun headingMeasuredAt(
        means: List<TurnPoint>,
        measuredAtMs: Double,
    ): Float {
        val newest = means.last()
        val next = means.indexOfFirst { it.atMs > measuredAtMs }
        val headingDeg =
            when (next) {
                // Newer than all means: go on at the last speed, but only for the moment a sample is late.
                -1 -> {
                    val aheadMs = (measuredAtMs - newest.atMs).coerceAtMost(MAX_AHEAD_MS)
                    newest.headingDeg + newest.speedSince(means[means.lastIndex - 2]) * aheadMs
                }
                0 -> means.first().headingDeg
                else -> {
                    val before = means[next - 1]
                    before.headingDeg + means[next].speedSince(before) * (measuredAtMs - before.atMs)
                }
            }
        return ((headingDeg % FULL_TURN_DEG + FULL_TURN_DEG) % FULL_TURN_DEG).toFloat()
    }

    companion object {
        /** Three means, so that the speed covers one small and one big step. */
        const val MIN_SAMPLES = 4
        const val MAX_SAMPLE_AGE_MS = 100.0
        const val DELAY_MARGIN_MS = 20.0
        const val DELAY_APPROACH = 0.02
        const val MAX_AHEAD_MS = 10.0
        const val TIME_CONSTANT_MS = 16f
        private const val FULL_TURN_DEG = 360.0
    }
}

/** The part of [diffDeg] to turn on one frame while a turn is played back. */
internal fun resolveTurnPlaybackDelta(
    diffDeg: Float,
    frameDeltaMs: Float,
    maxStepDeg: Float,
): Float = (diffDeg * (1f - exp(-frameDeltaMs / TurnPlayback.TIME_CONSTANT_MS))).coerceIn(-maxStepDeg, maxStepDeg)

/** A heading that is not wrapped at north, so that a turn through north stays a straight line. */
private class TurnPoint(
    val atMs: Double,
    val headingDeg: Double,
) {
    fun speedSince(earlier: TurnPoint): Double = (headingDeg - earlier.headingDeg) / (atMs - earlier.atMs)
}

private fun List<CompassHeadingSample>.neighbourMeans(): List<TurnPoint> {
    var headingDeg = first().headingDeg.toDouble()
    return zipWithNext { earlier, later ->
        val stepDeg = angleDeltaDeg(later.headingDeg, earlier.headingDeg)
        headingDeg += stepDeg
        TurnPoint(
            atMs = (earlier.measuredAtMs + later.measuredAtMs) / 2.0,
            headingDeg = headingDeg - stepDeg / 2.0,
        )
    }
}
