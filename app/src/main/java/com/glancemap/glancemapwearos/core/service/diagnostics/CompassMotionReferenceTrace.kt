package com.glancemap.glancemapwearos.core.service.diagnostics

import java.util.ArrayDeque
import kotlin.math.roundToInt

/**
 * The raw gyroscope's own turn, recorded beside Google's heading and the game-rotation witness.
 *
 * It exists to judge those two against a third sensor, offline. It never feeds the heading engine, uses the sensors
 * the opt-in trace already registers, and has its own bounded buffer so it does not push out other trace lines.
 * Values are scaled integers: the lines are written while the watch turns, where text formatting is too slow.
 */
internal class CompassMotionReferenceTrace(
    private val lineCapacity: Int = MOTION_REFERENCE_LINE_CAPACITY,
) {
    private val completedLines = ArrayDeque<String>()
    private val points = StringBuilder()
    private var pointCount = 0
    private var lineProvenance: String? = null
    private var lineStartedAtMs = 0L
    private var lastPointAtMs = 0L
    private val turnDeg = DoubleArray(AXIS_COUNT)
    private val lastRateRadPerSec = FloatArray(AXIS_COUNT)
    private var lastGyroAtMs = 0L
    private var gyroGapCount = 0
    private var acceleration: FloatArray? = null

    var droppedLines = 0
        private set

    fun clear() {
        completedLines.clear()
        droppedLines = 0
        points.setLength(0)
        pointCount = 0
        lineProvenance = null
        lastPointAtMs = 0L
        turnDeg.fill(0.0)
        lastGyroAtMs = 0L
        gyroGapCount = 0
        acceleration = null
    }

    fun recordSensor(
        sensor: CompassDeepTraceRawSensor,
        values: FloatArray,
        atElapsedMs: Long,
    ) {
        if (values.size < AXIS_COUNT || (0 until AXIS_COUNT).any { !values[it].isFinite() }) return
        when (sensor) {
            CompassDeepTraceRawSensor.GYROSCOPE -> addTurn(values, atElapsedMs)
            CompassDeepTraceRawSensor.ACCELEROMETER -> acceleration = values.copyOf(AXIS_COUNT)
            else -> Unit
        }
    }

    fun recordProvider(sample: CompassDeepTraceProviderSample) {
        if (lastGyroAtMs <= 0L || !sample.headingDeg.isFinite()) return
        val provenance = "${sample.provider}_${sample.provenance?.generation ?: "na"}"
        val elapsedMs = sample.atElapsedMs - lastPointAtMs
        if (provenance == lineProvenance && elapsedMs < MOTION_REFERENCE_POINT_INTERVAL_MS) return
        if (provenance != lineProvenance || elapsedMs > MOTION_REFERENCE_MAX_POINT_GAP_MS) finishLine()
        if (pointCount == 0) {
            lineProvenance = provenance
            lineStartedAtMs = sample.atElapsedMs
        }
        lastPointAtMs = sample.atElapsedMs
        appendPoint(sample)
        if (pointCount >= MOTION_REFERENCE_POINTS_PER_LINE) finishLine()
    }

    fun finishLine() {
        if (pointCount > 0) {
            completedLines.addLast(
                "motion_reference startAtMs=$lineStartedAtMs provenance=$lineProvenance gyroGaps=$gyroGapCount " +
                    "pointFormat=$MOTION_REFERENCE_POINT_FORMAT points=$points",
            )
            while (completedLines.size > lineCapacity) {
                completedLines.removeFirst()
                droppedLines += 1
            }
        }
        points.setLength(0)
        pointCount = 0
    }

    fun lines(): List<String> = completedLines.toList()

    /** Turns are totals since the trace began, so no motion is lost between two points or two lines. */
    private fun addTurn(
        values: FloatArray,
        atElapsedMs: Long,
    ) {
        val intervalMs = atElapsedMs - lastGyroAtMs
        if (lastGyroAtMs > 0L && intervalMs <= 0L) return
        if (lastGyroAtMs > 0L && intervalMs > MOTION_REFERENCE_MAX_GYRO_INTERVAL_MS) {
            gyroGapCount += 1
        } else if (lastGyroAtMs > 0L) {
            for (axis in 0 until AXIS_COUNT) {
                val averageRate = (lastRateRadPerSec[axis] + values[axis]) / 2.0
                turnDeg[axis] += Math.toDegrees(averageRate * intervalMs / MILLIS_PER_SECOND)
            }
        }
        values.copyInto(lastRateRadPerSec, endIndex = AXIS_COUNT)
        lastGyroAtMs = atElapsedMs
    }

    private fun appendPoint(sample: CompassDeepTraceProviderSample) {
        if (pointCount > 0) points.append('|')
        points.append(sample.atElapsedMs - lineStartedAtMs)
        appendScaled(sample.headingDeg, TENTHS)
        appendScaled(sample.relativeHeadingDeg, TENTHS)
        turnDeg.forEach { appendScaled(it.toFloat(), TENTHS) }
        points.append(':').append(sample.atElapsedMs - lastGyroAtMs)
        for (axis in 0 until AXIS_COUNT) appendScaled(acceleration?.get(axis), HUNDREDTHS)
        appendScaled(sample.magneticFieldUt, UNITS)
        pointCount += 1
    }

    private fun appendScaled(
        value: Float?,
        scale: Float,
    ) {
        points.append(':')
        if (value == null || !value.isFinite()) points.append("na") else points.append((value * scale).roundToInt())
    }
}

internal const val MOTION_REFERENCE_LINE_CAPACITY = 300
private const val MOTION_REFERENCE_POINTS_PER_LINE = 25
private const val MOTION_REFERENCE_POINT_INTERVAL_MS = 30L
private const val MOTION_REFERENCE_MAX_POINT_GAP_MS = 1_000L
private const val MOTION_REFERENCE_MAX_GYRO_INTERVAL_MS = 200L
private const val MOTION_REFERENCE_POINT_FORMAT =
    "dtMs:headingDeg10:relativeDeg10:gyroXDeg10:gyroYDeg10:gyroZDeg10:gyroAgeMs:" +
        "accelX100:accelY100:accelZ100:fieldUt"
private const val AXIS_COUNT = 3
private const val MILLIS_PER_SECOND = 1_000.0
private const val TENTHS = 10f
private const val HUNDREDTHS = 100f
private const val UNITS = 1f
