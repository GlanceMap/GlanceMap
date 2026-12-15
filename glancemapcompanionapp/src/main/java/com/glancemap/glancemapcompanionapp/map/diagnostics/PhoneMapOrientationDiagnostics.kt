package com.glancemap.glancemapcompanionapp.map.diagnostics

import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.map.compass.PhoneCompassState
import com.glancemap.glancemapcompanionapp.map.compass.normalizePhoneHeadingDegrees
import com.glancemap.glancemapcompanionapp.map.compass.shortestPhoneHeadingDelta
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapNorthReferenceMode
import kotlin.math.abs
import kotlin.math.roundToInt

internal data class PhoneCompassAttitude(
    val displayRotationDegrees: Int,
    val pitchDegrees: Float? = null,
    val rollDegrees: Float? = null,
)

internal data class PhoneCompassOrientationSample(
    val sampleElapsedMs: Long?,
    val rawHeadingDegrees: Float?,
    val northAdjustedHeadingDegrees: Float?,
    val state: PhoneCompassState,
    val attitude: PhoneCompassAttitude,
    val northReference: PhoneMapNorthReferenceMode,
)

/** Source/draw observations, rather than the requested marker heading or a claim about displayed pixels. */
internal data class PhoneMapOrientationMarker(
    val screenDegrees: Float? = null,
    val observedVia: String = "unavailable",
    val animationEnabled: Boolean? = null,
    val sampleElapsedMs: Long? = null,
)

internal data class PhoneMapOrientationRenderSample(
    val renderer: String,
    val mapMode: PhoneMapMode,
    val requestedMapDegrees: Float?,
    val actualMapDegrees: Float?,
    val marker: PhoneMapOrientationMarker,
    val cameraControl: String,
)

/**
 * Per mounted renderer: a line when the orientation state changes (control, follow, orientation, pipeline,
 * accuracy, renderable, calibration, interference, north reference, display rotation, or a map or marker
 * error crossing [ORIENTATION_ERROR_LOG_DEGREES]), or when the heading or map bearing moved at least
 * [ORIENTATION_HEADING_LOG_DEGREES] since the last line, at most two a second; otherwise a summary every
 * [ORIENTATION_SUMMARY_MS]. Each line carries every field, so the latest angles and ages are always there.
 */
internal class PhoneMapOrientationDiagnostics {
    private var sessionId: Long? = null
    private var lastLoggedAtMs: Long? = null
    private var last: PhoneMapOrientationLogKey? = null

    @Suppress("ReturnCount") // Keeps the existing early exits unchanged.
    fun record(
        captureSessionId: Long,
        nowMs: Long,
        compass: PhoneCompassOrientationSample?,
        render: PhoneMapOrientationRenderSample,
    ) {
        if (PhoneDebugCapture.activeSessionId() != captureSessionId) return
        if (sessionId != captureSessionId) {
            sessionId = captureSessionId
            lastLoggedAtMs = null
            last = null
        }
        val elapsed = lastLoggedAtMs?.let { nowMs - it }
        if (elapsed != null && elapsed < ORIENTATION_MIN_INTERVAL_MS) return
        val key = PhoneMapOrientationLogKey.of(compass, render)
        val reason = orientationLogReason(last, key, elapsed) ?: return
        val message =
            "event=map_orientation reason=$reason ${orientationFields(compass, render)} " +
                "sensorAgeMs=${age(nowMs, compass?.sampleElapsedMs)} " +
                "markerAgeMs=${age(nowMs, render.marker.sampleElapsedMs)}"
        if (PhoneDebugCapture.log("PhoneMapOrientation", message, expectedSessionId = captureSessionId)) {
            lastLoggedAtMs = nowMs
            last = key
        }
    }
}

internal const val ORIENTATION_MIN_INTERVAL_MS = 500L
internal const val ORIENTATION_SUMMARY_MS = 10_000L
internal const val ORIENTATION_HEADING_LOG_DEGREES = 15f
internal const val ORIENTATION_ERROR_LOG_DEGREES = 10f

/** What decides whether a sample is worth a line: the discrete state, and the angles compared by threshold. */
internal data class PhoneMapOrientationLogKey(
    val state: String,
    val headingDegrees: Float?,
    val mapDegrees: Float?,
) {
    companion object {
        fun of(
            compass: PhoneCompassOrientationSample?,
            render: PhoneMapOrientationRenderSample,
        ): PhoneMapOrientationLogKey {
            val heading = compass?.state?.headingDegrees?.takeIf(Float::isFinite)
            val expectedScreen = angularDifference(heading, render.actualMapDegrees)
            val mapError = angularDifference(render.requestedMapDegrees, render.actualMapDegrees)
            val markerError = angularDifference(expectedScreen, render.marker.screenDegrees)
            val state =
                listOf(
                    render.renderer,
                    render.cameraControl,
                    render.mapMode.follow,
                    render.mapMode.orientation,
                    angle(render.mapMode.manualBearingDegrees),
                    compass?.state?.pipeline,
                    compass?.state?.accuracy,
                    compass?.state?.isRenderable,
                    compass?.state?.calibrationRecommended,
                    compass?.state?.magneticInterference,
                    compass?.northReference,
                    compass?.attitude?.displayRotationDegrees,
                    largeError(mapError),
                    largeError(markerError),
                    render.marker.observedVia,
                ).joinToString("|")
            return PhoneMapOrientationLogKey(state, heading, render.actualMapDegrees?.takeIf(Float::isFinite))
        }

        private fun largeError(error: Float?): String =
            when {
                error == null -> "unknown"
                abs(error) >= ORIENTATION_ERROR_LOG_DEGREES -> "large"
                else -> "small"
            }
    }
}

/** Why this sample is logged, or null to skip it; [elapsedMs] is null before the first line. */
internal fun orientationLogReason(
    last: PhoneMapOrientationLogKey?,
    current: PhoneMapOrientationLogKey,
    elapsedMs: Long?,
): String? =
    when {
        last == null || elapsedMs == null -> "first"
        last.state != current.state -> "state"
        movedEnough(last.headingDegrees, current.headingDegrees) -> "heading"
        movedEnough(last.mapDegrees, current.mapDegrees) -> "map"
        elapsedMs >= ORIENTATION_SUMMARY_MS -> "summary"
        else -> null
    }

private fun movedEnough(
    before: Float?,
    after: Float?,
): Boolean =
    if (before == null || after == null) {
        (before == null) != (after == null)
    } else {
        abs(angularDifference(before, after) ?: 0f) >= ORIENTATION_HEADING_LOG_DEGREES
    }

private fun orientationFields(
    compass: PhoneCompassOrientationSample?,
    render: PhoneMapOrientationRenderSample,
): String {
    val heading = compass?.state?.headingDegrees
    val expectedScreen = angularDifference(heading, render.actualMapDegrees)
    return buildString {
        append("renderer=${render.renderer} control=${render.cameraControl}")
        append(" follow=${render.mapMode.follow} orientation=${render.mapMode.orientation}")
        append(" manual=${angle(render.mapMode.manualBearingDegrees)}")
        append(" pipeline=${compass?.state?.pipeline ?: "unknown"}")
        append(" accuracy=${compass?.state?.accuracy ?: "unknown"}")
        append(" renderable=${compass?.state?.isRenderable ?: false}")
        append(" calibration=${compass?.state?.calibrationRecommended ?: false}")
        append(" interference=${compass?.state?.magneticInterference ?: false}")
        append(" north=${compass?.northReference ?: "unknown"}")
        append(" raw=${angle(compass?.rawHeadingDegrees)} adjusted=${angle(compass?.northAdjustedHeadingDegrees)}")
        append(" smoothed=${angle(heading)}")
        append(" displayRotation=${compass?.attitude?.displayRotationDegrees ?: "unknown"}")
        append(" pitch=${angle(compass?.attitude?.pitchDegrees)} roll=${angle(compass?.attitude?.rollDegrees)}")
        append(" mapRequested=${angle(render.requestedMapDegrees)} mapActual=${angle(render.actualMapDegrees)}")
        append(" mapError=${angle(angularDifference(render.requestedMapDegrees, render.actualMapDegrees))}")
        append(
            " markerExpectedScreen=${angle(expectedScreen)} markerObservedScreen=${angle(render.marker.screenDegrees)}",
        )
        append(" markerError=${angle(angularDifference(expectedScreen, render.marker.screenDegrees))}")
        append(" markerObservation=${render.marker.observedVia}")
        append(" markerAnimation=${render.marker.animationEnabled ?: "unknown"}")
    }
}

private fun angularDifference(
    target: Float?,
    actual: Float?,
): Float? =
    if (target?.isFinite() == true && actual?.isFinite() == true) {
        shortestPhoneHeadingDelta(normalizePhoneHeadingDegrees(target), normalizePhoneHeadingDegrees(actual))
    } else {
        null
    }

private fun angle(value: Float?): String = value?.takeIf(Float::isFinite)?.roundToInt()?.toString() ?: "unknown"

private fun age(
    nowMs: Long,
    sampleMs: Long?,
): String = sampleMs?.let { (nowMs - it).coerceAtLeast(0L).toString() } ?: "unknown"
