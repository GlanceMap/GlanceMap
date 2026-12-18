package com.glancemap.glancemapwearos.core.service.diagnostics

import com.glancemap.glancemapwearos.core.service.diagnostics.DiagnosticsExporter.AcceptedFixSummaries
import com.glancemap.glancemapwearos.core.service.diagnostics.DiagnosticsExporter.AcceptedFixSummary
import com.glancemap.glancemapwearos.core.service.diagnostics.DiagnosticsExporter.CompassTelemetryInsights
import com.glancemap.glancemapwearos.core.service.diagnostics.DiagnosticsExporter.GnssInsights
import com.glancemap.glancemapwearos.core.service.diagnostics.DiagnosticsExporter.ObservedFixQualitySummary
import java.io.BufferedWriter
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs

private val telemetryLineTimestampFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS")

internal enum class LocationRequestMode {
    BURST,
    STATIONARY_BOUND,
    STATIONARY_BACKGROUND,
    OTHERWISE,
}

internal data class ModeSample(
    val atEpochMs: Long,
    val mode: LocationRequestMode,
)

internal enum class RequestBackendMode {
    AUTO_FUSED,
    PASSIVE_EXTERNAL,
    WATCH_GPS,
}

internal data class BackendSample(
    val atEpochMs: Long,
    val backend: RequestBackendMode,
)

internal data class TelemetryWindow(
    val lines: List<String>,
    val firstAtMs: Long?,
    val lastAtMs: Long?,
)

internal data class ModeDurations(
    val burstMs: Long,
    val stationaryBoundMs: Long,
    val stationaryBackgroundMs: Long,
    val otherwiseMs: Long,
    val coverageMs: Long,
)

internal data class BackendDurations(
    val autoFusedMs: Long,
    val passiveExternalMs: Long,
    val watchGpsMs: Long,
    val coverageMs: Long,
    val switchCount: Int,
)

internal fun resolveCaptureWindowEndEpochMs(
    captureSession: DebugTelemetry.CaptureSessionSnapshot,
    exportNowEpochMs: Long,
): Long? =
    captureSession.endedAtMs
        ?: if (captureSession.active) exportNowEpochMs else null

internal fun toTelemetryWindow(
    lines: List<String>,
    startEpochMs: Long?,
    endEpochMs: Long?,
): TelemetryWindow {
    if (lines.isEmpty()) {
        return TelemetryWindow(lines = emptyList(), firstAtMs = null, lastAtMs = null)
    }
    if (startEpochMs == null) {
        return TelemetryWindow(
            lines = lines,
            firstAtMs = parseTelemetryLineEpochMs(lines.first()),
            lastAtMs = parseTelemetryLineEpochMs(lines.last()),
        )
    }

    val filtered =
        lines.filter { line ->
            val ts = parseTelemetryLineEpochMs(line) ?: return@filter false
            val afterStart = ts >= startEpochMs
            val beforeEnd = endEpochMs?.let { ts <= it } ?: true
            afterStart && beforeEnd
        }

    val firstAtMs = filtered.firstOrNull()?.let(::parseTelemetryLineEpochMs)
    val lastAtMs = filtered.lastOrNull()?.let(::parseTelemetryLineEpochMs)
    return TelemetryWindow(lines = filtered, firstAtMs = firstAtMs, lastAtMs = lastAtMs)
}

@Suppress("CyclomaticComplexMethod", "LongMethod")
internal fun deriveCompassTelemetryInsights(lines: List<String>): CompassTelemetryInsights {
    if (lines.isEmpty()) return CompassTelemetryInsights()

    var managerStartCount = 0
    var managerStopScheduledCount = 0
    var managerStopRequestedCount = 0
    var rotationSettleSessionStartCount = 0
    var rotationSettleHoldCount = 0
    var rotationSettleUnlockCount = 0
    var rotationSettleReleaseCount = 0
    val rotationSettleHoldReasons = linkedMapOf<String, Int>()
    val rotationSettleUnlockReasons = linkedMapOf<String, Int>()
    val rotationSettleReleaseReasons = linkedMapOf<String, Int>()
    var rotationSettleHoldMaxHeadingDeltaDeg: Float? = null
    var rotationSettleWakeHoldDurationMaxMs: Long? = null
    var rotationSettleReleaseHeadingDeltaMaxDeg: Float? = null
    var rotationSettleFirstVisibleReleaseStepMaxDeg: Float? = null
    var headingSampleCount = 0
    var largeJumpPendingCount = 0
    var largeJumpAcceptedCount = 0
    var staleSampleCount = 0
    var largeJumpWithinManagerStart500MsCount = 0
    var sampleAfterStopScheduledCount = 0
    var sampleAfterStopRequestedCount = 0
    var startupSummaryCount = 0
    var startupHeadingSpanMaxDeg: Float? = null
    var startupMaxJumpMaxDeg: Float? = null
    var startupVisibleHeadingJumpMaxDeg: Float? = null
    var startupVisibleMapRotationJumpMaxDeg: Float? = null
    var startupSourceHandoffCount = 0
    var startupSourceHandoffMaxJumpDeg: Float? = null
    var startupStable3Count = 0
    var startupStable5Count = 0
    var fusedFirstUsableCount = 0
    var fusedFirstUsableLatencyMaxMs: Long? = null
    var fusedReadyCount = 0
    var fusedReadyLatencyMaxMs: Long? = null
    var fusedWarmupRelockCount = 0
    var fusedWarmupRelockStepMaxDeg: Float? = null
    var fusedReadyAfterRelockCount = 0
    var fusedFallbackActivationCount = 0
    var continuityStartCount = 0
    var continuityCompleteCount = 0
    var continuityCancelCount = 0
    var continuityInitialOffsetMaxDeg: Float? = null
    var continuityDurationMaxMs: Long? = null
    var headingLooksWrongReportCount = 0
    var fusedPerfEventCount = 0
    var fusedPerfCallbackCount = 0
    var fusedPerfConfirmedCount = 0
    var fusedPerfUnusableCount = 0
    var fusedPerfHeadingPublishCount = 0
    var fusedPerfCallbackHzMax: Float? = null
    var fusedPerfPublishHzMax: Float? = null
    var renderPerfEventCount = 0
    var renderPerfFrameCount = 0
    var renderPerfTargetUpdateCount = 0
    var renderPerfHeadingRenderCount = 0
    var renderPerfRotationAppliedCount = 0
    var renderPerfRotationSkippedCount = 0
    var renderPerfRotationThrottledCount = 0
    var renderPerfMarkerUpdateCount = 0
    var renderPerfRedrawCount = 0
    var renderPerfFrameHzMax: Float? = null
    var renderPerfRenderHzMax: Float? = null
    var lastManagerStartAtMs: Long? = null
    var lastStopScheduledAtMs: Long? = null
    var lastStopRequestedAtMs: Long? = null

    lines.forEach { line ->
        if ("[CompassTelemetry]" !in line) return@forEach

        val lineEpochMs = parseTelemetryLineEpochMs(line)
        val managerStart = "manager start" in line
        val managerStopScheduled = "manager stop scheduled" in line
        val managerStopRequested = "manager stop requested" in line
        val headingSample =
            " heading raw=" in line ||
                "google_fused sample heading=" in line
        val largeJump = "large_jump" in line

        if (managerStart) {
            managerStartCount += 1
            lastManagerStartAtMs = lineEpochMs
            lastStopScheduledAtMs = null
            lastStopRequestedAtMs = null
        }
        if (managerStopScheduled) {
            managerStopScheduledCount += 1
            lastStopScheduledAtMs = lineEpochMs
        }
        if (managerStopRequested) {
            managerStopRequestedCount += 1
            lastStopRequestedAtMs = lineEpochMs
        }
        if ("rotation_settle stage=start" in line) {
            rotationSettleSessionStartCount += 1
        }
        if ("rotation_settle stage=hold" in line) {
            rotationSettleHoldCount += 1
            val reason = extractTokenValue(line, "reason=") ?: "unknown"
            rotationSettleHoldReasons[reason] = (rotationSettleHoldReasons[reason] ?: 0) + 1
            parseFloatToken(line, "headingDeltaDeg=")?.let { value ->
                val magnitude = abs(value)
                rotationSettleHoldMaxHeadingDeltaDeg =
                    maxOf(rotationSettleHoldMaxHeadingDeltaDeg ?: magnitude, magnitude)
            }
        }
        if ("rotation_settle stage=unlock" in line) {
            rotationSettleUnlockCount += 1
            val reason = extractTokenValue(line, "reason=") ?: "unknown"
            rotationSettleUnlockReasons[reason] = (rotationSettleUnlockReasons[reason] ?: 0) + 1
        }
        if ("rotation_settle stage=release" in line) {
            rotationSettleReleaseCount += 1
            val reason = extractTokenValue(line, "wakeReleaseReason=") ?: "unknown"
            rotationSettleReleaseReasons[reason] = (rotationSettleReleaseReasons[reason] ?: 0) + 1
            parseLongToken(line, "wakeHoldDurationMs=")?.let { value ->
                rotationSettleWakeHoldDurationMaxMs =
                    maxOf(rotationSettleWakeHoldDurationMaxMs ?: value, value)
            }
            parseFloatToken(line, "wakeReleaseHeadingDeltaDeg=")?.let { value ->
                val magnitude = abs(value)
                rotationSettleReleaseHeadingDeltaMaxDeg =
                    maxOf(rotationSettleReleaseHeadingDeltaMaxDeg ?: magnitude, magnitude)
            }
            parseFloatToken(line, "firstVisibleReleaseStepDeg=")?.let { value ->
                val magnitude = abs(value)
                rotationSettleFirstVisibleReleaseStepMaxDeg =
                    maxOf(rotationSettleFirstVisibleReleaseStepMaxDeg ?: magnitude, magnitude)
            }
        }
        if (headingSample) {
            headingSampleCount += 1
            if (lastStopScheduledAtMs != null) {
                sampleAfterStopScheduledCount += 1
            }
            if (lastStopRequestedAtMs != null) {
                sampleAfterStopRequestedCount += 1
            }
        }
        if ("large_jump pending" in line) {
            largeJumpPendingCount += 1
        }
        if ("large_jump accepted" in line) {
            largeJumpAcceptedCount += 1
        }
        if ("google_fused sample_stale ageMs=" in line) {
            staleSampleCount += 1
        }
        if ("wake_session stage=startup_summary" in line) {
            startupSummaryCount += 1
            parseFloatToken(line, "headingSpanDeg=")?.let { value ->
                startupHeadingSpanMaxDeg = maxOf(startupHeadingSpanMaxDeg ?: value, value)
            }
            parseFloatToken(line, "maxJumpDeg=")?.let { value ->
                startupMaxJumpMaxDeg = maxOf(startupMaxJumpMaxDeg ?: value, value)
            }
            parseFloatToken(line, "visibleHeadingMaxJumpDeg=")?.let { value ->
                startupVisibleHeadingJumpMaxDeg =
                    maxOf(startupVisibleHeadingJumpMaxDeg ?: value, value)
            }
            parseFloatToken(line, "visibleMapRotationMaxJumpDeg=")?.let { value ->
                startupVisibleMapRotationJumpMaxDeg =
                    maxOf(startupVisibleMapRotationJumpMaxDeg ?: value, value)
            }
            startupSourceHandoffCount += parseIntToken(line, "sourceHandoffs=") ?: 0
            parseFloatToken(line, "sourceHandoffMaxJumpDeg=")?.let { value ->
                startupSourceHandoffMaxJumpDeg =
                    maxOf(startupSourceHandoffMaxJumpDeg ?: value, value)
            }
            if (extractTokenValue(line, "stable3Ms=") != "na") startupStable3Count += 1
            if (extractTokenValue(line, "stable5Ms=") != "na") startupStable5Count += 1
        }
        if ("google_fused first_usable" in line) {
            fusedFirstUsableCount += 1
            parseLongToken(line, "latencyMs=")?.let { value ->
                fusedFirstUsableLatencyMaxMs = maxOf(fusedFirstUsableLatencyMaxMs ?: value, value)
            }
        }
        if ("google_fused state transition=active_fused" in line) {
            fusedReadyCount += 1
            parseLongToken(line, "latencyMs=")?.let { value ->
                fusedReadyLatencyMaxMs = maxOf(fusedReadyLatencyMaxMs ?: value, value)
            }
            if ((parseIntToken(line, "relockResets=") ?: 0) > 0) {
                fusedReadyAfterRelockCount += 1
            }
        }
        if ("google_fused warmup_relock" in line) {
            fusedWarmupRelockCount += 1
            parseFloatToken(line, "stepDeg=")?.let { value ->
                fusedWarmupRelockStepMaxDeg =
                    maxOf(fusedWarmupRelockStepMaxDeg ?: value, value)
            }
        }
        if ("google_fused state transition=active_fallback" in line) {
            fusedFallbackActivationCount += 1
        }
        if ("map_heading_continuity stage=start" in line) {
            continuityStartCount += 1
            parseFloatToken(line, "offsetDeg=")?.let { value ->
                val magnitude = abs(value)
                continuityInitialOffsetMaxDeg =
                    maxOf(continuityInitialOffsetMaxDeg ?: magnitude, magnitude)
            }
        }
        if ("map_heading_continuity stage=complete" in line) {
            continuityCompleteCount += 1
            parseLongToken(line, "durationMs=")?.let { value ->
                continuityDurationMaxMs = maxOf(continuityDurationMaxMs ?: value, value)
            }
        }
        if ("map_heading_continuity stage=cancel" in line) {
            continuityCancelCount += 1
            parseLongToken(line, "durationMs=")?.let { value ->
                continuityDurationMaxMs = maxOf(continuityDurationMaxMs ?: value, value)
            }
        }
        if ("user_report heading_looks_wrong" in line) {
            headingLooksWrongReportCount += 1
        }
        if ("google_fused perf" in line) {
            fusedPerfEventCount += 1
            fusedPerfCallbackCount += parseIntToken(line, "callbacks=") ?: 0
            fusedPerfConfirmedCount += parseIntToken(line, "confirmed=") ?: 0
            fusedPerfUnusableCount += parseIntToken(line, "unusable=") ?: 0
            fusedPerfHeadingPublishCount += parseIntToken(line, "headingPublishes=") ?: 0
            parseFloatToken(line, "callbackHz=")?.let { value ->
                fusedPerfCallbackHzMax = maxOf(fusedPerfCallbackHzMax ?: value, value)
            }
            parseFloatToken(line, "publishHz=")?.let { value ->
                fusedPerfPublishHzMax = maxOf(fusedPerfPublishHzMax ?: value, value)
            }
        }
        if ("compass_render perf" in line) {
            renderPerfEventCount += 1
            renderPerfFrameCount += parseIntToken(line, "frames=") ?: 0
            renderPerfTargetUpdateCount += parseIntToken(line, "targetUpdates=") ?: 0
            renderPerfHeadingRenderCount += parseIntToken(line, "headingRenders=") ?: 0
            renderPerfRotationAppliedCount += parseIntToken(line, "rotationApplied=") ?: 0
            renderPerfRotationSkippedCount += parseIntToken(line, "rotationSkipped=") ?: 0
            renderPerfRotationThrottledCount += parseIntToken(line, "rotationThrottled=") ?: 0
            renderPerfMarkerUpdateCount += parseIntToken(line, "markerUpdates=") ?: 0
            renderPerfRedrawCount += parseIntToken(line, "redraws=") ?: 0
            parseFloatToken(line, "frameHz=")?.let { value ->
                renderPerfFrameHzMax = maxOf(renderPerfFrameHzMax ?: value, value)
            }
            parseFloatToken(line, "renderHz=")?.let { value ->
                renderPerfRenderHzMax = maxOf(renderPerfRenderHzMax ?: value, value)
            }
        }
        if (largeJump && lineEpochMs != null) {
            val startAtMs = lastManagerStartAtMs
            if (startAtMs != null && lineEpochMs - startAtMs in 0L..500L) {
                largeJumpWithinManagerStart500MsCount += 1
            }
        }
    }

    return CompassTelemetryInsights(
        managerStartCount = managerStartCount,
        managerStopScheduledCount = managerStopScheduledCount,
        managerStopRequestedCount = managerStopRequestedCount,
        rotationSettleSessionStartCount = rotationSettleSessionStartCount,
        rotationSettleHoldCount = rotationSettleHoldCount,
        rotationSettleUnlockCount = rotationSettleUnlockCount,
        rotationSettleReleaseCount = rotationSettleReleaseCount,
        rotationSettleHoldReasons =
            rotationSettleHoldReasons.entries
                .joinToString(",") { "${it.key}:${it.value}" }
                .ifBlank { "none" },
        rotationSettleUnlockReasons =
            rotationSettleUnlockReasons.entries
                .joinToString(",") { "${it.key}:${it.value}" }
                .ifBlank { "none" },
        rotationSettleReleaseReasons =
            rotationSettleReleaseReasons.entries
                .joinToString(",") { "${it.key}:${it.value}" }
                .ifBlank { "none" },
        rotationSettleHoldMaxHeadingDeltaDeg = rotationSettleHoldMaxHeadingDeltaDeg,
        rotationSettleWakeHoldDurationMaxMs = rotationSettleWakeHoldDurationMaxMs,
        rotationSettleReleaseHeadingDeltaMaxDeg = rotationSettleReleaseHeadingDeltaMaxDeg,
        rotationSettleFirstVisibleReleaseStepMaxDeg = rotationSettleFirstVisibleReleaseStepMaxDeg,
        headingSampleCount = headingSampleCount,
        headingDiagnosticSampleCount = headingSampleCount,
        largeJumpPendingCount = largeJumpPendingCount,
        largeJumpAcceptedCount = largeJumpAcceptedCount,
        staleSampleCount = staleSampleCount,
        largeJumpWithinManagerStart500MsCount = largeJumpWithinManagerStart500MsCount,
        sampleAfterStopScheduledCount = sampleAfterStopScheduledCount,
        sampleAfterStopRequestedCount = sampleAfterStopRequestedCount,
        startupSummaryCount = startupSummaryCount,
        startupHeadingSpanMaxDeg = startupHeadingSpanMaxDeg,
        startupMaxJumpMaxDeg = startupMaxJumpMaxDeg,
        startupVisibleHeadingJumpMaxDeg = startupVisibleHeadingJumpMaxDeg,
        startupVisibleMapRotationJumpMaxDeg = startupVisibleMapRotationJumpMaxDeg,
        startupSourceHandoffCount = startupSourceHandoffCount,
        startupSourceHandoffMaxJumpDeg = startupSourceHandoffMaxJumpDeg,
        startupStable3Count = startupStable3Count,
        startupStable5Count = startupStable5Count,
        fusedFirstUsableCount = fusedFirstUsableCount,
        fusedFirstUsableLatencyMaxMs = fusedFirstUsableLatencyMaxMs,
        fusedReadyCount = fusedReadyCount,
        fusedReadyLatencyMaxMs = fusedReadyLatencyMaxMs,
        fusedWarmupRelockCount = fusedWarmupRelockCount,
        fusedWarmupRelockStepMaxDeg = fusedWarmupRelockStepMaxDeg,
        fusedReadyAfterRelockCount = fusedReadyAfterRelockCount,
        fusedFallbackActivationCount = fusedFallbackActivationCount,
        continuityStartCount = continuityStartCount,
        continuityCompleteCount = continuityCompleteCount,
        continuityCancelCount = continuityCancelCount,
        continuityInitialOffsetMaxDeg = continuityInitialOffsetMaxDeg,
        continuityDurationMaxMs = continuityDurationMaxMs,
        headingLooksWrongReportCount = headingLooksWrongReportCount,
        fusedPerfEventCount = fusedPerfEventCount,
        fusedPerfCallbackCount = fusedPerfCallbackCount,
        fusedPerfConfirmedCount = fusedPerfConfirmedCount,
        fusedPerfUnusableCount = fusedPerfUnusableCount,
        fusedPerfHeadingPublishCount = fusedPerfHeadingPublishCount,
        fusedPerfCallbackHzMax = fusedPerfCallbackHzMax,
        fusedPerfPublishHzMax = fusedPerfPublishHzMax,
        renderPerfEventCount = renderPerfEventCount,
        renderPerfFrameCount = renderPerfFrameCount,
        renderPerfTargetUpdateCount = renderPerfTargetUpdateCount,
        renderPerfHeadingRenderCount = renderPerfHeadingRenderCount,
        renderPerfRotationAppliedCount = renderPerfRotationAppliedCount,
        renderPerfRotationSkippedCount = renderPerfRotationSkippedCount,
        renderPerfRotationThrottledCount = renderPerfRotationThrottledCount,
        renderPerfMarkerUpdateCount = renderPerfMarkerUpdateCount,
        renderPerfRedrawCount = renderPerfRedrawCount,
        renderPerfFrameHzMax = renderPerfFrameHzMax,
        renderPerfRenderHzMax = renderPerfRenderHzMax,
    )
}

internal fun parseRequestMode(line: String): LocationRequestMode? {
    if ("requestUpdates applied:" !in line && "reason=gps_request_applied" !in line) return null

    val mode = extractTokenValue(line, "mode=")?.uppercase()
    if (mode != null) {
        return when (mode) {
            "BURST" -> LocationRequestMode.BURST
            "PASSIVE" -> LocationRequestMode.STATIONARY_BACKGROUND
            "INTERACTIVE" -> LocationRequestMode.OTHERWISE
            else -> null
        }
    }

    val burst = extractTokenValue(line, "burst=")?.toBooleanStrictOrNull() ?: false
    if (burst) return LocationRequestMode.BURST

    val state = extractTokenValue(line, "state=")
    val bound = extractTokenValue(line, "bound=")?.toBooleanStrictOrNull() ?: false
    return if (state == "STATIONARY" && bound) {
        LocationRequestMode.STATIONARY_BOUND
    } else if (state == "STATIONARY") {
        LocationRequestMode.STATIONARY_BACKGROUND
    } else {
        LocationRequestMode.OTHERWISE
    }
}

internal fun isRequestStopLine(line: String): Boolean {
    if ("requestUpdates cleared:" in line || "reason=gps_request_cleared" in line) return true
    if ("tracking: enabled=false" in line) return true
    if ("runtimeState:" !in line) return false

    val trackingEnabled = parseBooleanToken(line, "trackingEnabled=")
    if (trackingEnabled == false) return true

    val screenState = extractTokenValue(line, "screenState=")
    val backgroundGpsEnabled = parseBooleanToken(line, "backgroundGpsEnabled=")
    return screenState in setOf("SCREEN_OFF", "AMBIENT") && backgroundGpsEnabled == false
}

internal fun parseLegacyTrackingEnabled(line: String): Boolean? =
    when {
        "tracking: enabled=true" in line -> true
        "tracking: enabled=false" in line -> false
        else -> null
    }

internal fun parseBackendMode(token: String?): RequestBackendMode? =
    when (token?.lowercase()) {
        "auto_fused" -> RequestBackendMode.AUTO_FUSED
        "passive_external" -> RequestBackendMode.PASSIVE_EXTERNAL
        "watch_gps" -> RequestBackendMode.WATCH_GPS
        else -> null
    }

internal fun parseTelemetryLineEpochMs(line: String): Long? {
    val separatorIndex = line.indexOf(" [")
    if (separatorIndex <= 0) return null
    val timestampText = line.substring(0, separatorIndex).trim()
    return runCatching {
        val localDateTime = LocalDateTime.parse(timestampText, telemetryLineTimestampFormatter)
        localDateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }.getOrNull()
}

internal fun extractTokenValue(
    line: String,
    key: String,
): String? {
    val index = line.indexOf(key)
    if (index < 0) return null
    val start = index + key.length
    if (start >= line.length) return null
    val end = line.indexOf(' ', start).let { if (it < 0) line.length else it }
    return line.substring(start, end).trim()
}

internal fun parseBooleanToken(
    line: String,
    key: String,
): Boolean? = extractTokenValue(line, key)?.toBooleanStrictOrNull()

internal fun parseIntToken(
    line: String,
    key: String,
): Int? = extractTokenValue(line, key)?.toIntOrNull()

internal fun parseFloatToken(
    line: String,
    key: String,
): Float? = extractTokenValue(line, key)?.toFloatOrNull()

internal fun parseLongToken(
    line: String,
    key: String,
): Long? = extractTokenValue(line, key)?.toLongOrNull()

internal fun writeAcceptedFixQualitySection(
    writer: BufferedWriter,
    prefix: String,
    summary: AcceptedFixSummary,
    quality: ObservedFixQualitySummary,
) {
    writer.appendLine("${prefix}AcceptedFixCount=${summary.acceptedFixCount}")
    writer.appendLine("${prefix}CallbackFixCount=${summary.callbackFixCount}")
    writer.appendLine("${prefix}ImmediateFixCount=${summary.immediateFixCount}")
    writer.appendLine("${prefix}ProviderGpsCount=${summary.providerGpsCount}")
    writer.appendLine("${prefix}ProviderFusedCount=${summary.providerFusedCount}")
    writer.appendLine("${prefix}ReportedAccuracyMedianM=${TelemetryFormatters.decimalOrNa(summary.reportedAccuracyMedianM, 1)}")
    writer.appendLine("${prefix}ReportedAccuracyP90M=${TelemetryFormatters.decimalOrNa(summary.reportedAccuracyP90M, 1)}")
    writer.appendLine("${prefix}ReportedAccuracyMinM=${TelemetryFormatters.decimalOrNa(summary.reportedAccuracyMinM, 1)}")
    writer.appendLine("${prefix}ReportedAccuracyMaxM=${TelemetryFormatters.decimalOrNa(summary.reportedAccuracyMaxM, 1)}")
    writer.appendLine("${prefix}ReportedAccuracyDistinctCount=${summary.reportedAccuracyDistinctCount}")
    writer.appendLine("${prefix}ReportedAccuracyAllSame=${summary.reportedAccuracyAllSame}")
    writer.appendLine("${prefix}AcceptedFixAgeMedianMs=${summary.ageMedianMs?.toString() ?: "na"}")
    writer.appendLine("${prefix}AcceptedFixAgeP90Ms=${summary.ageP90Ms?.toString() ?: "na"}")
    writer.appendLine("${prefix}AcceptedFixAgeMaxMs=${summary.ageMaxMs?.toString() ?: "na"}")
    writer.appendLine("${prefix}ReportedAccuracyReliability=${quality.reportedAccuracyReliability}")
    writer.appendLine("${prefix}ObservedFixQuality=${quality.quality}")
    writer.appendLine("${prefix}ObservedFixQualityConfidence=${quality.confidence}")
    writer.appendLine("${prefix}ObservedFixQualityReason=${quality.reason}")
}

internal fun deriveAcceptedFixSummariesFromLines(lines: List<String>): AcceptedFixSummaries =
    AcceptedFixSummaries(
        overall = summarizeAcceptedFixes(lines = lines, originFilter = null),
        autoFused = summarizeAcceptedFixes(lines = lines, originFilter = "auto_fused"),
        watchGps = summarizeAcceptedFixes(lines = lines, originFilter = "watch_gps"),
    )

private fun summarizeAcceptedFixes(
    lines: List<String>,
    originFilter: String?,
): AcceptedFixSummary {
    val relevantLines =
        lines.filter { line ->
            "fixAccepted: source=" in line &&
                (originFilter == null || extractTokenValue(line, "origin=") == originFilter)
        }
    if (relevantLines.isEmpty()) return AcceptedFixSummary()

    val accuracies = mutableListOf<Float>()
    val ages = mutableListOf<Long>()
    var callbackFixCount = 0
    var immediateFixCount = 0
    var providerGpsCount = 0
    var providerFusedCount = 0

    relevantLines.forEach { line ->
        when (extractTokenValue(line, "source=")) {
            "callback" -> callbackFixCount += 1
            "immediate" -> immediateFixCount += 1
        }
        when (extractTokenValue(line, "provider=")?.lowercase()) {
            "gps" -> providerGpsCount += 1
            "fused" -> providerFusedCount += 1
        }
        extractTokenValue(line, "accuracyM=")?.toFloatOrNull()?.takeIf { it.isFinite() }?.let { accuracies += it }
        extractTokenValue(line, "ageMs=")?.toLongOrNull()?.takeIf { it >= 0L }?.let { ages += it }
    }

    val sortedAccuracies = accuracies.sorted()
    val sortedAges = ages.sorted()
    return AcceptedFixSummary(
        acceptedFixCount = relevantLines.size,
        callbackFixCount = callbackFixCount,
        immediateFixCount = immediateFixCount,
        providerGpsCount = providerGpsCount,
        providerFusedCount = providerFusedCount,
        reportedAccuracyMedianM = percentileFloat(sortedAccuracies, 0.5),
        reportedAccuracyP90M = percentileFloat(sortedAccuracies, 0.9),
        reportedAccuracyMinM = sortedAccuracies.firstOrNull(),
        reportedAccuracyMaxM = sortedAccuracies.lastOrNull(),
        reportedAccuracyDistinctCount = sortedAccuracies.distinct().size,
        reportedAccuracyAllSame = sortedAccuracies.isNotEmpty() && sortedAccuracies.first() == sortedAccuracies.last(),
        ageMedianMs = percentileLong(sortedAges, 0.5),
        ageP90Ms = percentileLong(sortedAges, 0.9),
        ageMaxMs = sortedAges.lastOrNull(),
    )
}

internal fun inferObservedFixQualityFromSummary(
    summary: AcceptedFixSummary,
    origin: String?,
    gnssInsights: GnssInsights,
): ObservedFixQualitySummary {
    if (summary.acceptedFixCount <= 0) {
        return ObservedFixQualitySummary()
    }

    val reportedAccuracyReliability =
        when {
            origin == "watch_gps" &&
                summary.reportedAccuracyAllSame &&
                summary.reportedAccuracyMedianM == 125f -> "suspect_constant_watch_gps"
            summary.reportedAccuracyAllSame && summary.acceptedFixCount >= 3 -> "suspect_constant"
            summary.reportedAccuracyDistinctCount <= 1 -> "low_variation"
            else -> "variable"
        }

    var score = 0
    summary.ageP90Ms?.let { ageP90 ->
        when {
            ageP90 <= 100L -> score += 2
            ageP90 <= 250L -> score += 1
        }
    }
    summary.ageMaxMs?.let { ageMax ->
        when {
            ageMax <= 250L -> score += 2
            ageMax <= 1_000L -> score += 1
        }
    }
    if (summary.acceptedFixCount >= 5) {
        score += 1
    }

    if (origin == "watch_gps") {
        when {
            gnssInsights.statusSampleCount >= 3 &&
                gnssInsights.usedInFixAvg >= 12.0 &&
                (gnssInsights.cn0AvgDbHz ?: 0.0) >= 20.0 -> score += 2
            gnssInsights.firstFixCount > 0 && gnssInsights.usedInFixAvg >= 6.0 -> score += 1
        }
    }

    val quality =
        when {
            score >= 6 -> "good"
            score >= 3 -> "moderate"
            else -> "weak"
        }
    val confidence =
        when {
            origin == "watch_gps" && summary.acceptedFixCount >= 5 && gnssInsights.statusSampleCount >= 3 -> "high"
            summary.acceptedFixCount >= 3 -> "medium"
            else -> "low"
        }

    return ObservedFixQualitySummary(
        quality = quality,
        confidence = confidence,
        reportedAccuracyReliability = reportedAccuracyReliability,
        reason =
            buildObservedFixQualityReason(
                summary = summary,
                origin = origin,
                gnssInsights = gnssInsights,
                reportedAccuracyReliability = reportedAccuracyReliability,
            ),
    )
}

private fun buildObservedFixQualityReason(
    summary: AcceptedFixSummary,
    origin: String?,
    gnssInsights: GnssInsights,
    reportedAccuracyReliability: String,
): String {
    val freshness =
        buildString {
            append("fresh accepted fixes")
            summary.ageP90Ms?.let { append(" p90AgeMs=").append(it) }
            summary.ageMaxMs?.let { append(" maxAgeMs=").append(it) }
        }
    if (origin != "watch_gps") {
        return freshness
    }
    val gnssSupport =
        buildString {
            append("gnss usedInFixAvg=").append(TelemetryFormatters.decimal(gnssInsights.usedInFixAvg, 1))
            append(" cn0AvgDbHz=").append(TelemetryFormatters.decimalOrNa(gnssInsights.cn0AvgDbHz, 1))
            append(" firstFixCount=").append(gnssInsights.firstFixCount)
        }
    return if (reportedAccuracyReliability == "suspect_constant_watch_gps") {
        "$freshness with $gnssSupport despite constant reported accuracy"
    } else {
        "$freshness with $gnssSupport"
    }
}

private fun percentileFloat(
    sortedValues: List<Float>,
    fraction: Double,
): Float? {
    if (sortedValues.isEmpty()) return null
    val index = ((sortedValues.lastIndex) * fraction).toInt().coerceIn(0, sortedValues.lastIndex)
    return sortedValues[index]
}

private fun percentileLong(
    sortedValues: List<Long>,
    fraction: Double,
): Long? {
    if (sortedValues.isEmpty()) return null
    val index = ((sortedValues.lastIndex) * fraction).toInt().coerceIn(0, sortedValues.lastIndex)
    return sortedValues[index]
}

internal fun deriveGnssInsights(lines: List<String>): GnssInsights {
    if (lines.isEmpty()) return GnssInsights()

    var statusSampleCount = 0
    var startedCount = 0
    var stoppedCount = 0
    var firstFixCount = 0
    var collectorRegisteredCount = 0
    var collectorUnregisteredCount = 0
    var collectorInactiveCount = 0
    var collectorPolicyDisabledCount = 0
    var usedZeroWithFreshLocationCount = 0
    var signalsWithoutFreshLocationCount = 0

    var firstFixTtffTotalMs = 0L
    var firstFixTtffMinMs = Int.MAX_VALUE
    var firstFixTtffMaxMs = 0

    var satellitesTotal = 0L
    var satellitesMax = 0
    var usedInFixTotal = 0L
    var usedInFixMax = 0
    var signalSatellitesTotal = 0L
    var signalSatellitesMax = 0
    var almanacSatellitesTotal = 0L
    var almanacSatellitesMax = 0
    var ephemerisSatellitesTotal = 0L
    var ephemerisSatellitesMax = 0
    var noRadioSignalStatusCount = 0
    var signalsNoEphemerisStatusCount = 0
    var ephemerisNoFixStatusCount = 0
    var satellitesUsedStatusCount = 0
    var acquisitionSignalDetectedCount = 0
    var acquisitionEphemerisAvailableCount = 0
    var acquisitionSatellitesUsedCount = 0

    var cn0SampleCount = 0
    var cn0Total = 0.0
    var cn0Max: Float? = null
    var carrierFrequencyStatusCount = 0
    var l1ObservedStatusCount = 0
    var l5ObservedStatusCount = 0
    var dualBandObservedStatusCount = 0
    var l1SatelliteMax = 0
    var l5SatelliteMax = 0

    lines.forEach { line ->
        when {
            " event=started" in line -> startedCount += 1
            " event=stopped" in line -> stoppedCount += 1
            " event=collector_registered" in line -> collectorRegisteredCount += 1
            " event=collector_unregistered" in line -> collectorUnregisteredCount += 1
            " event=collector_inactive" in line -> collectorInactiveCount += 1
            " event=collector_policy_disabled" in line -> collectorPolicyDisabledCount += 1
            " event=status_location_disagreement kind=used_zero_with_fresh_location" in line ->
                usedZeroWithFreshLocationCount += 1
            " event=status_location_disagreement kind=signals_without_fresh_location" in line ->
                signalsWithoutFreshLocationCount += 1
            " event=acquisition_signal_detected" in line -> acquisitionSignalDetectedCount += 1
            " event=acquisition_ephemeris_available" in line -> acquisitionEphemerisAvailableCount += 1
            " event=acquisition_satellites_used" in line -> acquisitionSatellitesUsedCount += 1
            " event=first_fix" in line -> {
                firstFixCount += 1
                val ttffMs = parseIntToken(line, "ttffMs=")
                if (ttffMs != null && ttffMs >= 0) {
                    firstFixTtffTotalMs += ttffMs.toLong()
                    if (ttffMs < firstFixTtffMinMs) firstFixTtffMinMs = ttffMs
                    if (ttffMs > firstFixTtffMaxMs) firstFixTtffMaxMs = ttffMs
                }
            }
            " status " in line || line.endsWith(" status") -> {
                val sats = parseIntToken(line, "sats=") ?: 0
                val used = parseIntToken(line, "used=") ?: 0
                statusSampleCount += 1
                satellitesTotal += sats.toLong()
                usedInFixTotal += used.toLong()
                if (sats > satellitesMax) satellitesMax = sats
                if (used > usedInFixMax) usedInFixMax = used
                val signalSatellites = parseIntToken(line, "signal=") ?: 0
                val almanacSatellites = parseIntToken(line, "almanac=") ?: 0
                val ephemerisSatellites = parseIntToken(line, "ephemeris=") ?: 0
                signalSatellitesTotal += signalSatellites.toLong()
                almanacSatellitesTotal += almanacSatellites.toLong()
                ephemerisSatellitesTotal += ephemerisSatellites.toLong()
                if (signalSatellites > signalSatellitesMax) signalSatellitesMax = signalSatellites
                if (almanacSatellites > almanacSatellitesMax) almanacSatellitesMax = almanacSatellites
                if (ephemerisSatellites > ephemerisSatellitesMax) ephemerisSatellitesMax = ephemerisSatellites
                when (extractTokenValue(line, "acquisition=")) {
                    "no_radio_signal" -> noRadioSignalStatusCount += 1
                    "signals_no_ephemeris" -> signalsNoEphemerisStatusCount += 1
                    "ephemeris_no_fix" -> ephemerisNoFixStatusCount += 1
                    "satellites_used" -> satellitesUsedStatusCount += 1
                }

                val cn0Avg = parseFloatToken(line, "cn0Avg=")
                if (cn0Avg != null && cn0Avg.isFinite()) {
                    cn0SampleCount += 1
                    cn0Total += cn0Avg.toDouble()
                }
                val cn0LineMax = parseFloatToken(line, "cn0Max=")
                if (cn0LineMax != null && cn0LineMax.isFinite()) {
                    cn0Max = maxOf(cn0Max ?: cn0LineMax, cn0LineMax)
                }
                val carrierSatellites = parseIntToken(line, "carrier=") ?: 0
                if (carrierSatellites > 0) {
                    carrierFrequencyStatusCount += 1
                }
                val l1Satellites = parseIntToken(line, "l1=") ?: 0
                if (l1Satellites > 0) {
                    l1ObservedStatusCount += 1
                }
                if (l1Satellites > l1SatelliteMax) {
                    l1SatelliteMax = l1Satellites
                }
                val l5Satellites = parseIntToken(line, "l5=") ?: 0
                if (l5Satellites > 0) {
                    l5ObservedStatusCount += 1
                }
                if (l5Satellites > l5SatelliteMax) {
                    l5SatelliteMax = l5Satellites
                }
                if (parseBooleanToken(line, "dual=") == true) {
                    dualBandObservedStatusCount += 1
                }
            }
        }
    }

    val firstFixTtffAvgMs =
        if (firstFixCount > 0) {
            (firstFixTtffTotalMs / firstFixCount).coerceAtLeast(0L)
        } else {
            0L
        }
    val satellitesAvg =
        if (statusSampleCount > 0) {
            satellitesTotal.toDouble() / statusSampleCount.toDouble()
        } else {
            0.0
        }
    val usedInFixAvg =
        if (statusSampleCount > 0) {
            usedInFixTotal.toDouble() / statusSampleCount.toDouble()
        } else {
            0.0
        }
    val signalSatellitesAvg =
        if (statusSampleCount > 0) {
            signalSatellitesTotal.toDouble() / statusSampleCount.toDouble()
        } else {
            0.0
        }
    val almanacSatellitesAvg =
        if (statusSampleCount > 0) {
            almanacSatellitesTotal.toDouble() / statusSampleCount.toDouble()
        } else {
            0.0
        }
    val ephemerisSatellitesAvg =
        if (statusSampleCount > 0) {
            ephemerisSatellitesTotal.toDouble() / statusSampleCount.toDouble()
        } else {
            0.0
        }
    val cn0AvgDbHz =
        if (cn0SampleCount > 0) {
            cn0Total / cn0SampleCount.toDouble()
        } else {
            null
        }

    return GnssInsights(
        statusSampleCount = statusSampleCount,
        startedCount = startedCount,
        stoppedCount = stoppedCount,
        firstFixCount = firstFixCount,
        firstFixTtffAvgMs = firstFixTtffAvgMs,
        firstFixTtffMinMs =
            if (firstFixCount > 0 && firstFixTtffMinMs != Int.MAX_VALUE) {
                firstFixTtffMinMs
            } else {
                0
            },
        firstFixTtffMaxMs = if (firstFixCount > 0) firstFixTtffMaxMs else 0,
        satellitesAvg = satellitesAvg,
        satellitesMax = satellitesMax,
        usedInFixAvg = usedInFixAvg,
        usedInFixMax = usedInFixMax,
        signalSatellitesAvg = signalSatellitesAvg,
        signalSatellitesMax = signalSatellitesMax,
        almanacSatellitesAvg = almanacSatellitesAvg,
        almanacSatellitesMax = almanacSatellitesMax,
        ephemerisSatellitesAvg = ephemerisSatellitesAvg,
        ephemerisSatellitesMax = ephemerisSatellitesMax,
        noRadioSignalStatusCount = noRadioSignalStatusCount,
        signalsNoEphemerisStatusCount = signalsNoEphemerisStatusCount,
        ephemerisNoFixStatusCount = ephemerisNoFixStatusCount,
        satellitesUsedStatusCount = satellitesUsedStatusCount,
        acquisitionSignalDetectedCount = acquisitionSignalDetectedCount,
        acquisitionEphemerisAvailableCount = acquisitionEphemerisAvailableCount,
        acquisitionSatellitesUsedCount = acquisitionSatellitesUsedCount,
        cn0AvgDbHz = cn0AvgDbHz,
        cn0MaxDbHz = cn0Max,
        carrierFrequencyStatusCount = carrierFrequencyStatusCount,
        l1ObservedStatusCount = l1ObservedStatusCount,
        l5ObservedStatusCount = l5ObservedStatusCount,
        dualBandObservedStatusCount = dualBandObservedStatusCount,
        l1SatelliteMax = l1SatelliteMax,
        l5SatelliteMax = l5SatelliteMax,
        collectorRegisteredCount = collectorRegisteredCount,
        collectorUnregisteredCount = collectorUnregisteredCount,
        collectorInactiveCount = collectorInactiveCount,
        collectorPolicyDisabledCount = collectorPolicyDisabledCount,
        usedZeroWithFreshLocationCount = usedZeroWithFreshLocationCount,
        signalsWithoutFreshLocationCount = signalsWithoutFreshLocationCount,
    )
}

internal fun accumulateModeDurations(
    samples: List<ModeSample>,
    requestStopSamples: List<Long>,
    captureWindowEndEpochMs: Long?,
): ModeDurations {
    if (samples.isEmpty()) {
        return ModeDurations(
            burstMs = 0L,
            stationaryBoundMs = 0L,
            stationaryBackgroundMs = 0L,
            otherwiseMs = 0L,
            coverageMs = 0L,
        )
    }

    var burstMs = 0L
    var stationaryBoundMs = 0L
    var stationaryBackgroundMs = 0L
    var otherwiseMs = 0L
    val sortedStopSamples = requestStopSamples.sorted()

    for (index in samples.indices) {
        val current = samples[index]
        val nextSampleAtMs =
            if (index < samples.lastIndex) {
                samples[index + 1].atEpochMs
            } else {
                captureWindowEndEpochMs ?: current.atEpochMs
            }
        val nextAtMs =
            firstRequestStopBetween(
                sortedStopSamples = sortedStopSamples,
                currentAtMs = current.atEpochMs,
                nextSampleAtMs = nextSampleAtMs,
            ) ?: nextSampleAtMs
        val deltaMs = (nextAtMs - current.atEpochMs).coerceAtLeast(0L)
        when (current.mode) {
            LocationRequestMode.BURST -> burstMs += deltaMs
            LocationRequestMode.STATIONARY_BOUND -> stationaryBoundMs += deltaMs
            LocationRequestMode.STATIONARY_BACKGROUND -> stationaryBackgroundMs += deltaMs
            LocationRequestMode.OTHERWISE -> otherwiseMs += deltaMs
        }
    }

    return ModeDurations(
        burstMs = burstMs,
        stationaryBoundMs = stationaryBoundMs,
        stationaryBackgroundMs = stationaryBackgroundMs,
        otherwiseMs = otherwiseMs,
        coverageMs = burstMs + stationaryBoundMs + stationaryBackgroundMs + otherwiseMs,
    )
}

internal fun accumulateBackendDurations(
    samples: List<BackendSample>,
    requestStopSamples: List<Long>,
    captureWindowEndEpochMs: Long?,
): BackendDurations {
    if (samples.isEmpty()) {
        return BackendDurations(
            autoFusedMs = 0L,
            passiveExternalMs = 0L,
            watchGpsMs = 0L,
            coverageMs = 0L,
            switchCount = 0,
        )
    }

    var autoFusedMs = 0L
    var passiveExternalMs = 0L
    var watchGpsMs = 0L
    var switchCount = 0
    val sortedStopSamples = requestStopSamples.sorted()

    for (index in samples.indices) {
        val current = samples[index]
        if (index > 0 && samples[index - 1].backend != current.backend) {
            switchCount += 1
        }
        val nextSampleAtMs =
            if (index < samples.lastIndex) {
                samples[index + 1].atEpochMs
            } else {
                captureWindowEndEpochMs ?: current.atEpochMs
            }
        val nextAtMs =
            firstRequestStopBetween(
                sortedStopSamples = sortedStopSamples,
                currentAtMs = current.atEpochMs,
                nextSampleAtMs = nextSampleAtMs,
            ) ?: nextSampleAtMs
        val deltaMs = (nextAtMs - current.atEpochMs).coerceAtLeast(0L)
        when (current.backend) {
            RequestBackendMode.AUTO_FUSED -> autoFusedMs += deltaMs
            RequestBackendMode.PASSIVE_EXTERNAL -> passiveExternalMs += deltaMs
            RequestBackendMode.WATCH_GPS -> watchGpsMs += deltaMs
        }
    }

    return BackendDurations(
        autoFusedMs = autoFusedMs,
        passiveExternalMs = passiveExternalMs,
        watchGpsMs = watchGpsMs,
        coverageMs = autoFusedMs + passiveExternalMs + watchGpsMs,
        switchCount = switchCount,
    )
}

private fun firstRequestStopBetween(
    sortedStopSamples: List<Long>,
    currentAtMs: Long,
    nextSampleAtMs: Long,
): Long? =
    sortedStopSamples.firstOrNull { stopAtMs ->
        stopAtMs > currentAtMs && stopAtMs < nextSampleAtMs
    }
