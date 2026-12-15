package com.glancemap.glancemapcompanionapp.map.compass

import android.os.SystemClock
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneBatteryTelemetry
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.map.layers.summary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.roundToInt

internal const val PHONE_COMPASS_TRACE_TAG = "PhoneCompassTrace"
internal const val PHONE_COMPASS_TRACE_WINDOW_MS = 5_000L
internal const val PHONE_COMPASS_TRACE_GAP_EVENT_MS = 1_000L

/**
 * One published compass state. [sensorElapsedMs] is null when the state changed without a new
 * sensor or fused sample (accuracy callback, north reference, configuration); such updates only
 * produce change events and are not counted as samples.
 */
@Suppress("LongParameterList") // One immutable observation keeps every traced field explicit.
internal data class PhoneCompassTraceSample(
    val atElapsedMs: Long,
    val sensorElapsedMs: Long?,
    val pipeline: PhoneCompassPipeline,
    val inputHeadingDegrees: Float?,
    val outputHeadingDegrees: Float?,
    val accuracy: Int,
    val renderable: Boolean,
    val calibrationRecommended: Boolean,
    val magneticInterference: Boolean,
    val pitchDegrees: Float? = null,
    val rollDegrees: Float? = null,
    val fusedHeadingErrorDegrees: Float? = null,
    val magneticFieldMicroTesla: Float? = null,
)

/** Pure, single-threaded aggregation of compass samples into bounded windows and change events. */
@Suppress("TooManyFunctions") // Window, change and session accounting deliberately stay together.
internal class PhoneCompassTraceAggregator(
    private val windowMs: Long = PHONE_COMPASS_TRACE_WINDOW_MS,
) {
    private var window: Window? = null
    private var previous: PhoneCompassTraceSample? = null
    private var lastSensorSampleAtMs: Long? = null
    private var accuracyTimeAnchor: Pair<Long, Int>? = null
    private val accuracyTimeMs = LinkedHashMap<String, Long>()
    private var totalSamples = 0L
    private var totalWindows = 0
    private var totalChanges = 0
    private var gapEvents = 0
    private var maxGapMs = 0L
    private var maxLagDegrees = 0f

    /** Returns the trace lines this observation completes, in order. */
    fun record(sample: PhoneCompassTraceSample): List<String> {
        val lines = mutableListOf<String>()
        window?.takeIf { sample.atElapsedMs - it.startedAtMs >= windowMs }?.let {
            lines += it.line(sample.atElapsedMs)
            totalWindows += 1
            window = null
        }
        lines += changeLines(previous, sample)
        accountAccuracyTime(sample.atElapsedMs, sample.accuracy)
        previous = sample
        if (sample.sensorElapsedMs == null) return lines
        val gapMs = lastSensorSampleAtMs?.let { (sample.atElapsedMs - it).coerceAtLeast(0L) }
        lastSensorSampleAtMs = sample.atElapsedMs
        if (gapMs != null) {
            maxGapMs = maxOf(maxGapMs, gapMs)
            if (gapMs >= PHONE_COMPASS_TRACE_GAP_EVENT_MS) {
                gapEvents += 1
                lines += "event=compass_gap gapMs=$gapMs pipeline=${sample.pipeline}"
            }
        }
        totalSamples += 1
        val current = window ?: Window(sample.atElapsedMs).also { window = it }
        current.add(sample, gapMs)
        maxLagDegrees = maxOf(maxLagDegrees, current.maxLag)
        return lines
    }

    /** Emits the partial window, if any, without ending the session. */
    fun flush(nowElapsedMs: Long): List<String> {
        val current = window ?: return emptyList()
        window = null
        totalWindows += 1
        accountAccuracyTime(nowElapsedMs, previous?.accuracy)
        return listOf(current.line(nowElapsedMs))
    }

    fun summary(): String =
        buildString {
            appendLine("Compass Trace")
            appendLine("Windows: $totalWindows (${PHONE_COMPASS_TRACE_WINDOW_MS / 1_000L} s)")
            appendLine("Samples: $totalSamples")
            appendLine("State changes: $totalChanges")
            appendLine("Gaps >= ${PHONE_COMPASS_TRACE_GAP_EVENT_MS} ms: $gapEvents")
            appendLine("Max gap ms: $maxGapMs")
            appendLine("Max smoothing lag: ${maxLagDegrees.roundToInt()}°")
            append(
                "Time by accuracy: " +
                    accuracyTimeMs.entries.joinToString { (label, ms) -> "$label=${ms / 1_000L}s" }.ifEmpty { "none" },
            )
        }

    private fun accountAccuracyTime(
        atElapsedMs: Long,
        accuracy: Int?,
    ) {
        accuracyTimeAnchor?.let { (startMs, previousAccuracy) ->
            val label = phoneCompassAccuracyLabel(previousAccuracy)
            accuracyTimeMs[label] = (accuracyTimeMs[label] ?: 0L) + (atElapsedMs - startMs).coerceAtLeast(0L)
        }
        accuracyTimeAnchor = accuracy?.let { atElapsedMs to it }
    }

    private fun changeLines(
        before: PhoneCompassTraceSample?,
        after: PhoneCompassTraceSample,
    ): List<String> {
        if (before == null) {
            return listOf(
                "event=compass_initial pipeline=${after.pipeline} " +
                    "accuracy=${phoneCompassAccuracyLabel(after.accuracy)} renderable=${after.renderable} " +
                    "calibration=${after.calibrationRecommended} interference=${after.magneticInterference}",
            )
        }
        val changes =
            listOfNotNull(
                change("pipeline", before.pipeline, after.pipeline),
                change(
                    "accuracy",
                    phoneCompassAccuracyLabel(before.accuracy),
                    phoneCompassAccuracyLabel(after.accuracy),
                ),
                change("renderable", before.renderable, after.renderable),
                change("calibration", before.calibrationRecommended, after.calibrationRecommended),
                change("interference", before.magneticInterference, after.magneticInterference),
            )
        totalChanges += changes.size
        return changes.map { "$it heading=${traceAngle(after.outputHeadingDegrees)}" }
    }

    private fun change(
        field: String,
        from: Any,
        to: Any,
    ): String? = if (from == to) null else "event=compass_change field=$field from=$from to=$to"

    private class Window(
        val startedAtMs: Long,
    ) {
        private var samples = 0
        private var lastAtMs = startedAtMs
        private var maxGapMs = 0L
        private var latencySumMs = 0L
        private var latencyMaxMs = 0L
        private var pipeline = PhoneCompassPipeline.NONE
        private var minAccuracy = Int.MAX_VALUE
        private var maxAccuracy = Int.MIN_VALUE
        private var unrenderable = 0
        private val input = UnwrappedRange()
        private val output = UnwrappedRange()
        private var lagSum = 0f
        private var lagCount = 0
        var maxLag = 0f
            private set
        private val pitch = ScalarRange()
        private val roll = ScalarRange()
        private val fusedError = ScalarRange()
        private val field = ScalarRange()
        private var calibration = false
        private var interference = false

        fun add(
            sample: PhoneCompassTraceSample,
            gapMs: Long?,
        ) {
            samples += 1
            lastAtMs = sample.atElapsedMs
            gapMs?.let { maxGapMs = maxOf(maxGapMs, it) }
            sample.sensorElapsedMs?.let {
                val latency = (sample.atElapsedMs - it).coerceAtLeast(0L)
                latencySumMs += latency
                latencyMaxMs = maxOf(latencyMaxMs, latency)
            }
            pipeline = sample.pipeline
            minAccuracy = minOf(minAccuracy, sample.accuracy)
            maxAccuracy = maxOf(maxAccuracy, sample.accuracy)
            if (!sample.renderable) unrenderable += 1
            input.add(sample.inputHeadingDegrees)
            output.add(sample.outputHeadingDegrees)
            headingDelta(sample.inputHeadingDegrees, sample.outputHeadingDegrees)?.let {
                val lag = abs(it)
                lagSum += lag
                lagCount += 1
                maxLag = maxOf(maxLag, lag)
            }
            pitch.add(sample.pitchDegrees)
            roll.add(sample.rollDegrees)
            fusedError.add(sample.fusedHeadingErrorDegrees)
            field.add(sample.magneticFieldMicroTesla)
            calibration = calibration || sample.calibrationRecommended
            interference = interference || sample.magneticInterference
        }

        fun line(endedAtMs: Long): String {
            val durationMs = (endedAtMs - startedAtMs).coerceAtLeast(1L)
            val hz = samples * 1_000f / durationMs
            return buildString {
                append("event=compass_window durationMs=$durationMs samples=$samples")
                append(" hz=${(hz * 10f).roundToInt() / 10f} maxGapMs=$maxGapMs")
                append(" latencyAvgMs=${if (samples > 0) latencySumMs / samples else 0} latencyMaxMs=$latencyMaxMs")
                append(" pipeline=$pipeline")
                append(" accuracy=${phoneCompassAccuracyLabel(minAccuracy)}..${phoneCompassAccuracyLabel(maxAccuracy)}")
                append(" unrenderable=$unrenderable")
                append(" input=${input.describe()} output=${output.describe()}")
                append(" lagAvg=${traceAngle(if (lagCount > 0) lagSum / lagCount else null)}")
                append(" lagMax=${traceAngle(maxLag)}")
                append(" pitch=${pitch.describe()} roll=${roll.describe()}")
                append(" fusedErrorDeg=${fusedError.describe()} fieldUt=${field.describe()}")
                append(" calibration=$calibration interference=$interference")
            }
        }
    }

    /** Heading range that follows wraparound through north, using shortest steps between samples. */
    private class UnwrappedRange {
        private var first: Float? = null
        private var last: Float? = null
        private var offset = 0f
        private var min = 0f
        private var max = 0f
        private var maxStep = 0f

        fun add(degrees: Float?) {
            val value = degrees?.takeIf(Float::isFinite) ?: return
            val previous = last
            if (previous == null) {
                first = value
            } else {
                val step = headingDelta(previous, value) ?: return
                offset += step
                min = minOf(min, offset)
                max = maxOf(max, offset)
                maxStep = maxOf(maxStep, abs(step))
            }
            last = value
        }

        fun describe(): String =
            if (first == null) {
                "none"
            } else {
                "${traceAngle(first)}->${traceAngle(last)}" +
                    "/net${traceAngle(offset)}/spread${traceAngle(max - min)}/step${traceAngle(maxStep)}"
            }
    }

    private class ScalarRange {
        private var min = Float.POSITIVE_INFINITY
        private var max = Float.NEGATIVE_INFINITY

        fun add(value: Float?) {
            val finite = value?.takeIf(Float::isFinite) ?: return
            min = minOf(min, finite)
            max = maxOf(max, finite)
        }

        fun describe(): String = if (min > max) "na" else "${traceAngle(min)}..${traceAngle(max)}"
    }
}

private fun headingDelta(
    from: Float?,
    to: Float?,
): Float? =
    if (from?.isFinite() == true && to?.isFinite() == true) {
        // Positive is clockwise from [from] to [to].
        shortestPhoneHeadingDelta(normalizePhoneHeadingDegrees(to), normalizePhoneHeadingDegrees(from))
    } else {
        null
    }

private fun traceAngle(value: Float?): String = value?.takeIf(Float::isFinite)?.roundToInt()?.toString() ?: "na"

/**
 * Opt-in compass trace inside an explicit phone diagnostics capture, like the watch Compass Deep Trace.
 * It is requested from the diagnostics dialog, stays in memory only, registers no extra sensors, and
 * writes nothing unless a capture is active. Callers are the compass source on the main thread and
 * the capture's stop/checkpoint listener, so every entry point is synchronized.
 */
internal object PhoneCompassTrace {
    private val lock = Any()
    private val requestedFlow = MutableStateFlow(false)
    private var aggregator: PhoneCompassTraceAggregator? = null
    private var sessionId: Long? = null
    private var removeStopListener: (() -> Unit)? = null

    @Volatile internal var clock: () -> Long = SystemClock::elapsedRealtime

    val requested: StateFlow<Boolean> = requestedFlow.asStateFlow()

    fun isActive(): Boolean {
        val enabled = requestedFlow.value && !PhoneBatteryTelemetry.isBatteryOnly()
        return enabled && PhoneDebugCapture.isActive()
    }

    fun setRequested(enabled: Boolean) {
        synchronized(lock) {
            if (requestedFlow.value == enabled) return
            if (!enabled) endSessionLocked(reason = "manual")
            requestedFlow.value = enabled
            if (enabled && removeStopListener == null) {
                removeStopListener = PhoneDebugCapture.addBeforeStopListener(::checkpoint)
            }
        }
    }

    @Suppress("ReturnCount") // Keeps the existing early exits unchanged.
    fun record(sample: PhoneCompassTraceSample) {
        if (!requestedFlow.value || PhoneBatteryTelemetry.isBatteryOnly()) return
        val activeSession = PhoneDebugCapture.activeSessionId() ?: return
        synchronized(lock) {
            if (!requestedFlow.value) return
            if (sessionId != activeSession) {
                aggregator = PhoneCompassTraceAggregator()
                sessionId = activeSession
                log(
                    activeSession,
                    "event=compass_trace_start windowMs=$PHONE_COMPASS_TRACE_WINDOW_MS " +
                        "gapEventMs=$PHONE_COMPASS_TRACE_GAP_EVENT_MS",
                )
            }
            val trace = aggregator ?: return
            val lines = trace.record(sample)
            lines.forEach { log(activeSession, it) }
            if (lines.any { it.startsWith("event=compass_window") }) writeSummaryLocked(activeSession, trace)
        }
    }

    /** Flushes the partial window and summary while the capture is still active. */
    fun checkpoint() {
        synchronized(lock) {
            val activeSession = sessionId?.takeIf { it == PhoneDebugCapture.activeSessionId() } ?: return
            val trace = aggregator ?: return
            trace.flush(clock()).forEach { log(activeSession, it) }
            writeSummaryLocked(activeSession, trace)
        }
    }

    private fun endSessionLocked(reason: String) {
        val activeSession = sessionId?.takeIf { it == PhoneDebugCapture.activeSessionId() }
        val trace = aggregator
        if (activeSession != null && trace != null) {
            trace.flush(clock()).forEach { log(activeSession, it) }
            writeSummaryLocked(activeSession, trace)
            log(activeSession, "event=compass_trace_stop reason=$reason")
        }
        aggregator = null
        sessionId = null
    }

    private fun writeSummaryLocked(
        activeSession: Long,
        trace: PhoneCompassTraceAggregator,
    ) {
        PhoneDebugCapture.updateSection("compass_trace", trace.summary(), expectedSessionId = activeSession)
    }

    private fun log(
        activeSession: Long,
        line: String,
    ) {
        PhoneDebugCapture.log(PHONE_COMPASS_TRACE_TAG, line, expectedSessionId = activeSession)
    }

    internal fun resetForTest() {
        synchronized(lock) {
            removeStopListener?.invoke()
            removeStopListener = null
            aggregator = null
            sessionId = null
            requestedFlow.value = false
            clock = SystemClock::elapsedRealtime
        }
    }
}
