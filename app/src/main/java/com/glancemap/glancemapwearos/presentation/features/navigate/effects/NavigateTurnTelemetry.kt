package com.glancemap.glancemapwearos.presentation.features.navigate.effects

import com.glancemap.glancemapwearos.core.service.diagnostics.DebugTelemetry
import com.glancemap.glancemapwearos.core.service.diagnostics.isCompassTelemetryCaptureActive
import com.glancemap.glancemapwearos.domain.sensors.COMPASS_TELEMETRY_TAG
import com.glancemap.glancemapwearos.domain.sensors.CompassHeadingSample
import com.glancemap.glancemapwearos.presentation.features.navigate.NavMode
import com.glancemap.glancemapwearos.presentation.features.navigate.NavigationRotationTarget
import com.glancemap.glancemapwearos.presentation.features.navigate.angleDeltaDeg
import java.util.Locale
import kotlin.math.abs

/** While a compass capture runs, writes one line per turn with how evenly the map or the marker turned. */
internal class NavigateTurnTelemetry(
    private val navMode: NavMode,
    private val isCapturing: () -> Boolean = ::isCompassTelemetryCaptureActive,
    private val log: (String) -> Unit = { DebugTelemetry.log(COMPASS_TELEMETRY_TAG, it) },
) {
    private val drawn = TurnSteps()
    private val sensor = TurnSteps()
    private var playedBackFrames = 0
    private var sensorDelayMs = 0L

    fun onFrame(
        turning: Boolean,
        frameTimeNanos: Long,
        displayedHeadingDeg: Float,
        target: NavigationRotationTarget,
        turnSamples: List<CompassHeadingSample>?,
    ) {
        if (!turning || !isCapturing() || drawn.isFull) {
            finish()
            return
        }
        drawn.add(frameTimeNanos / NANOS_PER_MS, displayedHeadingDeg)
        if (target.playsBackTurn) playedBackFrames += 1
        turnSamples?.forEach { sample ->
            if (sensor.add(sample.measuredAtMs.toDouble(), sample.headingDeg)) {
                sensorDelayMs += sample.arrivedAtMs - sample.measuredAtMs
            }
        }
    }

    private fun finish() {
        if (abs(drawn.turnedDeg) >= MIN_REPORTED_TURN_DEG) {
            val frames = drawn.evenness()
            val samples = sensor.evenness()
            log(
                "compass_turn navMode=${navMode.name} turnedDeg=${drawn.turnedDeg.format()} " +
                    "durationMs=${drawn.durationMs.format()} peakDegPerSec=${frames.peakDegPerSec.format()} " +
                    "frames=${drawn.count} lateFrames=${drawn.stepsLongerThan(LATE_FRAME_MS)} " +
                    "longestFrameMs=${drawn.longestStepMs.format()} playedBackFrames=$playedBackFrames " +
                    "unevenPct=${frames.typicalPct.format()} unevenWorstTenthPct=${frames.worstTenthPct.format()} " +
                    "samples=${sensor.count} sampleUnevenPct=${samples.typicalPct.format()} " +
                    "sensorDelayMs=${if (sensor.count > 0) sensorDelayMs / sensor.count else 0}",
            )
        }
        drawn.clear()
        sensor.clear()
        playedBackFrames = 0
        sensorDelayMs = 0L
    }

    private companion object {
        const val MIN_REPORTED_TURN_DEG = 45.0
        const val LATE_FRAME_MS = 25.0
        const val NANOS_PER_MS = 1_000_000.0
    }
}

/** Difference of each step from the speed around it, in percent. Null when nothing turned fast enough. */
internal data class TurnEvenness(
    val typicalPct: Double?,
    val worstTenthPct: Double?,
    val peakDegPerSec: Double?,
)

/** The headings of one turn in time order, and how even the steps between them are. */
internal class TurnSteps {
    private val timesMs = ArrayList<Double>()
    private val headingsDeg = ArrayList<Double>()

    val headings: List<Double> get() = headingsDeg
    val count: Int get() = timesMs.size
    val isFull: Boolean get() = count >= MAX_POINTS
    val turnedDeg: Double get() = if (count == 0) 0.0 else headingsDeg.last() - headingsDeg.first()
    val durationMs: Double get() = if (count == 0) 0.0 else timesMs.last() - timesMs.first()
    val longestStepMs: Double get() = timesMs.zipWithNext { a, b -> b - a }.maxOrNull() ?: 0.0

    fun stepsLongerThan(limitMs: Double): Int = timesMs.zipWithNext { a, b -> b - a }.count { it > limitMs }

    /** Returns false for a point that is not newer than the last one. */
    fun add(
        atMs: Double,
        headingDeg: Float,
    ): Boolean {
        if (isFull || (count > 0 && atMs <= timesMs.last())) return false
        val previous = headingsDeg.lastOrNull()
        headingsDeg +=
            if (previous == null) {
                headingDeg.toDouble()
            } else {
                previous + angleDeltaDeg(headingDeg, (previous % FULL_TURN_DEG).toFloat())
            }
        timesMs += atMs
        return true
    }

    fun clear() {
        timesMs.clear()
        headingsDeg.clear()
    }

    fun evenness(): TurnEvenness {
        val differencesPct = ArrayList<Double>()
        var peakDegPerSec: Double? = null
        for (step in WINDOW_STEPS until count - 1 - WINDOW_STEPS) {
            val speed = speedAroundDegPerMs(step)
            val degPerSec = abs(speed) * MILLIS_PER_SECOND
            if (degPerSec >= MIN_SPEED_DEG_PER_SEC) {
                differencesPct += abs(speedDegPerMs(step, step + 1) / speed - 1.0) * PERCENT
                peakDegPerSec = maxOf(peakDegPerSec ?: 0.0, degPerSec)
            }
        }
        differencesPct.sort()
        return TurnEvenness(
            typicalPct = differencesPct.getOrNull(differencesPct.size / 2),
            worstTenthPct = differencesPct.getOrNull(differencesPct.size * 9 / 10),
            peakDegPerSec = peakDegPerSec,
        )
    }

    /** Both windows have as many small as big steps when the two alternate. */
    private fun speedAroundDegPerMs(step: Int): Double {
        val before = speedDegPerMs(step - WINDOW_STEPS, step + WINDOW_STEPS)
        val after = speedDegPerMs(step + 1 - WINDOW_STEPS, step + 1 + WINDOW_STEPS)
        return (before + after) / 2.0
    }

    private fun speedDegPerMs(
        from: Int,
        to: Int,
    ): Double = (headingsDeg[to] - headingsDeg[from]) / (timesMs[to] - timesMs[from])

    private companion object {
        /** About ten seconds of frames; a longer turn is written in parts. */
        const val MAX_POINTS = 600
        const val WINDOW_STEPS = 4
        const val MIN_SPEED_DEG_PER_SEC = 60.0
        const val MILLIS_PER_SECOND = 1_000.0
        const val PERCENT = 100.0
        const val FULL_TURN_DEG = 360.0
    }
}

private fun Double?.format(): String = this?.let { "%.0f".format(Locale.US, it) } ?: "na"
