// The encoding helpers share one GPX format; preserve the watch entry points.
@file:Suppress("TooManyFunctions")

package com.glancemap.trailcore.recording

import java.io.StringWriter
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

fun encodeRecordedTraceAsGpx(
    title: String,
    points: List<RecordingPoint>,
    summary: RecordedTraceSummary? = null,
    captureMetadata: RecordingCaptureMetadata? = null,
    exporterVersion: String? = captureMetadata?.appVersion,
): ByteArray {
    val writer = StringWriter()
    writer.append("""<?xml version="1.0" encoding="UTF-8"?>""")
    val creator = exporterVersion?.takeIf { it.isNotBlank() }?.let { "GlanceMap $it" } ?: "GlanceMap"
    writer.append(
        """<gpx version="1.1" creator="${escapeXmlText(creator)}" xmlns="http://www.topografix.com/GPX/1/1" """ +
            """xmlns:gmap="$GLANCEMAP_GPX_EXTENSION_NAMESPACE" """ +
            """xmlns:gpxtpx="http://www.garmin.com/xmlschemas/TrackPointExtension/v1">""",
    )
    writer.textTag("metadata") {
        textTag("name", title)
        textTag("extensions") {
            textTag("gmap:activityType", "recording")
            textTag("gmap:exportedPointCount", points.size.toString())
            textTag("gmap:exportedSegmentCount", recordedTraceSegments(points).size.toString())
            textTag("gmap:recordingGeometry", "canonical_processed")
            summary?.let { writeRecordingSummaryExtensions(it) }
            captureMetadata?.extensionValues()?.forEach { (key, value) -> textTag("gmap:$key", value) }
        }
    }
    writer.textTag("trk") {
        textTag("name", title)
        captureMetadata?.let { metadata ->
            listOfNotNull(metadata.deviceManufacturer, metadata.deviceModel)
                .filter { it.isNotBlank() && !it.equals("unknown", ignoreCase = true) }
                .joinToString(" ")
                .takeIf { it.isNotBlank() }
                ?.let { textTag("src", it) }
        }
        summary?.activityProfile?.takeIf { it.isNotBlank() }?.let { textTag("type", it) }
        recordedTraceSegments(points).forEach { segment ->
            textTag("trkseg") {
                segment.forEach { point ->
                    writer.append("""<trkpt lat="${formatCoordinate(point.location.latitude)}" """)
                    writer.append("""lon="${formatCoordinate(point.location.longitude)}">""")
                    point.elevationMeters?.let { elevation ->
                        writer.textTag("ele", formatElevation(elevation))
                    }
                    writer.textTag("time", DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(point.timeMillis)))
                    writer.writePointExtensions(point)
                    writer.append("</trkpt>")
                }
            }
        }
    }
    writer.append("</gpx>")
    return writer.toString().toByteArray(Charsets.UTF_8)
}

fun recordedTraceSegments(points: List<RecordingPoint>): List<List<RecordingPoint>> =
    buildList {
        var currentSegment = mutableListOf<RecordingPoint>()
        points.forEach { point ->
            if (startsRecordedTraceSegment(currentSegment.lastOrNull(), point)) {
                add(currentSegment)
                currentSegment = mutableListOf()
            }
            currentSegment += point
        }
        if (currentSegment.isNotEmpty()) {
            add(currentSegment)
        }
    }

fun startsRecordedTraceSegment(
    previous: RecordingPoint?,
    point: RecordingPoint,
): Boolean = previous != null && point.startsNewSegment && !shouldVisuallyBridgeRecordedPause(previous, point)

fun shouldVisuallyBridgeRecordedPause(
    previous: RecordingPoint,
    resumed: RecordingPoint,
): Boolean {
    if (
        resumed.segmentStartReason != RecordingSegmentStartReason.MANUAL_PAUSE &&
        resumed.segmentStartReason != RecordingSegmentStartReason.AUTO_PAUSE
    ) {
        return false
    }
    val beforeAccuracy = previous.accuracyMeters?.takeIf { it.isFinite() && it >= 0f }?.toDouble()
    val afterAccuracy = resumed.accuracyMeters?.takeIf { it.isFinite() && it >= 0f }?.toDouble()
    val combinedAccuracy = if (beforeAccuracy != null && afterAccuracy != null) beforeAccuracy + afterAccuracy else null
    val thresholdMeters =
        combinedAccuracy
            ?.let { maxOf(RECORDING_PAUSE_BRIDGE_MIN_METERS, it).coerceAtMost(RECORDING_PAUSE_BRIDGE_MAX_METERS) }
            ?: RECORDING_PAUSE_BRIDGE_MIN_METERS
    val restartThresholdMeters =
        if (resumed.segmentStartReason == RecordingSegmentStartReason.AUTO_PAUSE) {
            autoPauseRestartAllowanceMeters(resumed.speedMps, combinedAccuracy)
        } else {
            0.0
        }
    val joinLimitMeters = maxOf(thresholdMeters, restartThresholdMeters)
    return recordingHaversineMeters(previous.location, resumed.location) <= joinLimitMeters
}

/**
 * An automatic pause is only noticed to have ended after the user has moved off again: sparse
 * paused fixes and the resume confirmation take roughly half a minute. The restart fix's reported
 * speed over that window bounds how far away it can plausibly be, so a bike leaving a red light
 * (2026-11-17: 102 m at 5.3 m/s) stays one track while a walking restart keeps roughly today's
 * 30–60 m limit. Manual pauses do not use this allowance.
 */
private fun autoPauseRestartAllowanceMeters(
    restartSpeedMps: Float?,
    combinedAccuracyMeters: Double?,
): Double {
    val speed =
        restartSpeedMps
            ?.takeIf { it.isFinite() && it > 0f }
            ?.toDouble()
            ?.coerceAtMost(RECORDING_AUTO_PAUSE_RESTART_MAX_SPEED_MPS)
            ?: return 0.0
    val accuracy =
        (combinedAccuracyMeters ?: RECORDING_PAUSE_BRIDGE_MIN_METERS).coerceAtMost(RECORDING_PAUSE_BRIDGE_MAX_METERS)
    return speed * RECORDING_AUTO_PAUSE_RESTART_WINDOW_SECONDS * RECORDING_AUTO_PAUSE_RESTART_SPEED_MARGIN + accuracy
}

private const val RECORDING_PAUSE_BRIDGE_MIN_METERS = 30.0
private const val RECORDING_AUTO_PAUSE_RESTART_WINDOW_SECONDS = 30.0
private const val RECORDING_AUTO_PAUSE_RESTART_SPEED_MARGIN = 1.35
private const val RECORDING_AUTO_PAUSE_RESTART_MAX_SPEED_MPS = 12.0
private const val RECORDING_PAUSE_BRIDGE_MAX_METERS = 60.0

data class RecordedTraceSummary(
    val activityProfile: String?,
    val durationSeconds: Double,
    val totalDurationSeconds: Double,
    val distanceMeters: Double,
    val elevationGainMeters: Double,
    val elevationLossMeters: Double,
    val currentElevationMeters: Double?,
    val currentSpeedMps: Float?,
    val averageSpeedMps: Double?,
    val fastestSpeedMps: Double?,
    val fastestSpeedMethod: String? = null,
    val gpsAccuracyMeters: Float?,
    val pointCount: Int,
    val gpsActiveDurationSeconds: Double,
    val recordingGapCount: Int,
    val recordingMaxGapSeconds: Double,
    val caloriesGrossKcal: Double,
    val caloriesActiveKcal: Double,
    val caloriesRestingKcal: Double,
    val calorieModel: String?,
    val cyclingMechanicalKj: Double,
    val cyclingPowerSampleSegments: Int,
    val cyclingPhysicsSegments: Int,
    val heartRateBpm: Int?,
    val averageHeartRateBpm: Int?,
    val maxHeartRateBpm: Int?,
    val stepCount: Int?,
    val cadenceSpm: Int?,
    val averageCadenceSpm: Int?,
    val maxCadenceSpm: Int?,
    val powerWatts: Int?,
    val averagePowerWatts: Int?,
    val maxPowerWatts: Int?,
    val barometricPressureHpa: Double?,
    val recordingTrackSmoothingMode: String? = null,
    val recordingDistanceSource: String? = null,
    val recordingTrackFilterVersion: Int? = null,
    val recordingElevationFilterVersion: Int? = null,
    val smartElevationPressurePointCount: Long? = null,
    val smartElevationDemAnchorPointCount: Long? = null,
    val smartElevationGpsFallbackPointCount: Long? = null,
    val cadenceAverageMethod: String? = null,
    val recordingLocationCallbackCount: Int? = null,
    val recordingQualityRejectedFixCount: Int? = null,
    val recordingQualityHeldFixCount: Int? = null,
    val recordingMotionSuppressedFixCount: Int? = null,
    val recordingCountersScope: String? = null,
    val heartRateCoveredSeconds: Double? = null,
)

private fun StringWriter.writeRecordingSummaryExtensions(summary: RecordedTraceSummary) {
    writeRecordingMotionSummary(summary)
    writeRecordingEnergySummary(summary)
    writeRecordingSensorSummary(summary)
    summary.recordingLocationCallbackCount?.takeIf { it >= 0 }?.let {
        textTag("gmap:recordingLocationCallbackCount", it.toString())
    }
    summary.recordingQualityRejectedFixCount?.takeIf { it >= 0 }?.let {
        textTag("gmap:recordingQualityRejectedFixCount", it.toString())
    }
    summary.recordingQualityHeldFixCount?.takeIf { it >= 0 }?.let {
        textTag("gmap:recordingQualityHeldFixCount", it.toString())
    }
    summary.recordingMotionSuppressedFixCount?.takeIf { it >= 0 }?.let {
        textTag("gmap:recordingMotionSuppressedFixCount", it.toString())
    }
    summary.recordingCountersScope?.takeIf { it.isNotBlank() }?.let { textTag("gmap:recordingCountersScope", it) }
}

// Optional fields directly mirror the stable GPX summary schema; extracting them risks omissions.
@Suppress("CyclomaticComplexMethod")
private fun StringWriter.writeRecordingMotionSummary(summary: RecordedTraceSummary) {
    summary.activityProfile?.takeIf { it.isNotBlank() }?.let {
        textTag("gmap:activityProfile", it)
    }
    summary.recordingTrackSmoothingMode?.takeIf { it.isNotBlank() }?.let {
        textTag("gmap:recordingTrackSmoothingMode", it)
    }
    summary.recordingDistanceSource?.takeIf { it.isNotBlank() }?.let {
        textTag("gmap:recordingDistanceSource", it)
    }
    summary.recordingTrackFilterVersion?.takeIf { it > 0 }?.let {
        textTag("gmap:recordingTrackFilterVersion", it.toString())
    }
    writeRecordingElevationSummary(summary)
    textTag("gmap:durationSeconds", formatDouble(summary.durationSeconds))
    textTag("gmap:totalDurationSeconds", formatDouble(summary.totalDurationSeconds))
    textTag("gmap:distanceMeters", formatDouble(summary.distanceMeters))
    textTag("gmap:elevationGainMeters", formatDouble(summary.elevationGainMeters))
    textTag("gmap:elevationLossMeters", formatDouble(summary.elevationLossMeters))
    summary.currentElevationMeters?.takeIf { it.isFinite() }?.let {
        textTag("gmap:currentElevationMeters", formatDouble(it))
    }
    summary.currentSpeedMps?.takeIf { it.isFinite() && it >= 0f }?.let {
        textTag("gmap:currentSpeedMps", formatFloat(it))
    }
    summary.averageSpeedMps?.takeIf { it.isFinite() && it >= 0.0 }?.let {
        textTag("gmap:averageSpeedMps", formatDouble(it))
    }
    summary.fastestSpeedMps?.takeIf { it.isFinite() && it >= 0.0 }?.let {
        textTag("gmap:fastestSpeedMps", formatDouble(it))
    }
    summary.fastestSpeedMethod?.takeIf { it.isNotBlank() }?.let {
        textTag("gmap:fastestSpeedMethod", it)
    }
    summary.gpsAccuracyMeters?.takeIf { it.isFinite() && it >= 0f }?.let {
        textTag("gmap:gpsAccuracyMeters", formatFloat(it))
    }
    textTag("gmap:pointCount", summary.pointCount.coerceAtLeast(0).toString())
    textTag("gmap:gpsActiveDurationSeconds", formatDouble(summary.gpsActiveDurationSeconds))
    textTag("gmap:recordingGapCount", summary.recordingGapCount.coerceAtLeast(0).toString())
    textTag("gmap:recordingMaxGapSeconds", formatDouble(summary.recordingMaxGapSeconds))
}

private fun StringWriter.writeRecordingElevationSummary(summary: RecordedTraceSummary) {
    summary.recordingElevationFilterVersion?.takeIf { it > 0 }?.let {
        textTag("gmap:recordingElevationFilterVersion", it.toString())
    }
    summary.smartElevationPressurePointCount?.takeIf { it >= 0L }?.let {
        textTag("gmap:smartElevationPressurePointCount", it.toString())
    }
    summary.smartElevationDemAnchorPointCount?.takeIf { it >= 0L }?.let {
        textTag("gmap:smartElevationDemAnchorPointCount", it.toString())
    }
    summary.smartElevationGpsFallbackPointCount?.takeIf { it >= 0L }?.let {
        textTag("gmap:smartElevationGpsFallbackPointCount", it.toString())
    }
}

private fun StringWriter.writeRecordingEnergySummary(summary: RecordedTraceSummary) {
    textTag("gmap:caloriesGrossKcal", formatDouble(summary.caloriesGrossKcal))
    textTag("gmap:caloriesActiveKcal", formatDouble(summary.caloriesActiveKcal))
    textTag("gmap:caloriesRestingKcal", formatDouble(summary.caloriesRestingKcal))
    summary.calorieModel?.takeIf { it.isNotBlank() }?.let {
        textTag("gmap:calorieModel", it)
    }
    summary.cyclingMechanicalKj.takeIf { it.isFinite() && it > 0.0 }?.let {
        textTag("gmap:cyclingMechanicalKj", formatDouble(it))
    }
    summary.cyclingPowerSampleSegments.takeIf { it > 0 }?.let {
        textTag("gmap:cyclingPowerSampleSegments", it.toString())
    }
    summary.cyclingPhysicsSegments.takeIf { it > 0 }?.let {
        textTag("gmap:cyclingPhysicsSegments", it.toString())
    }
}

private fun StringWriter.writeRecordingSensorSummary(summary: RecordedTraceSummary) {
    summary.heartRateBpm?.takeIf { it > 0 }?.let {
        textTag("gmap:heartRateBpm", it.toString())
    }
    summary.averageHeartRateBpm?.takeIf { it > 0 }?.let {
        textTag("gmap:averageHeartRateBpm", it.toString())
    }
    writeHeartRateCoverage(summary.heartRateCoveredSeconds)
    summary.maxHeartRateBpm?.takeIf { it > 0 }?.let {
        textTag("gmap:maxHeartRateBpm", it.toString())
    }
    summary.stepCount?.takeIf { it >= 0 }?.let {
        textTag("gmap:stepCount", it.toString())
    }
    summary.cadenceSpm?.takeIf { it > 0 }?.let {
        textTag("gmap:cadenceSpm", it.toString())
    }
    summary.averageCadenceSpm?.takeIf { it >= 0 }?.let {
        textTag("gmap:averageCadenceSpm", it.toString())
    }
    summary.cadenceAverageMethod?.takeIf { it.isNotBlank() }?.let {
        textTag("gmap:cadenceAverageMethod", it)
    }
    summary.maxCadenceSpm?.takeIf { it > 0 }?.let {
        textTag("gmap:maxCadenceSpm", it.toString())
    }
    summary.powerWatts?.takeIf { it >= 0 }?.let {
        textTag("gmap:powerWatts", it.toString())
    }
    summary.averagePowerWatts?.takeIf { it >= 0 }?.let {
        textTag("gmap:averagePowerWatts", it.toString())
    }
    summary.maxPowerWatts?.takeIf { it >= 0 }?.let {
        textTag("gmap:maxPowerWatts", it.toString())
    }
    summary.barometricPressureHpa?.takeIf { it.isFinite() && it > 0.0 }?.let {
        textTag("gmap:pressureHpa", formatDouble(it))
    }
}

private fun StringWriter.writeHeartRateCoverage(coveredSeconds: Double?) {
    coveredSeconds?.takeIf { it.isFinite() && it >= 0.0 }?.let {
        textTag("gmap:heartRateCoveredSeconds", formatDouble(it))
        textTag("gmap:heartRateAverageMethod", "active_time_weighted_v1")
    }
}

// Optional fields directly mirror the stable per-point GPX schema; keep their ordering together.
@Suppress("LongMethod", "CyclomaticComplexMethod")
private fun StringWriter.writePointExtensions(point: RecordingPoint) {
    val accuracyMeters = point.accuracyMeters?.takeIf { it.isFinite() && it >= 0f }
    val effectiveAccuracyMeters = point.effectiveAccuracyMeters?.takeIf { it.isFinite() && it >= 0f }
    val accuracyInterpretation =
        point.accuracyInterpretation.takeIf {
            (accuracyMeters != null || effectiveAccuracyMeters != null) && it.isNotBlank()
        }
    val speedMps = point.speedMps?.takeIf { it.isFinite() && it >= 0f }
    val elevationSource = point.elevationSource?.takeIf { it.isNotBlank() }
    val heartRateBpm = point.heartRateBpm?.takeIf { it > 0 }
    val stepCount = point.stepCount?.takeIf { it >= 0 }
    val cadenceSpm = point.cadenceSpm?.takeIf { it > 0 }
    val powerWatts = point.powerWatts?.takeIf { it >= 0 }
    val pressureHpa = point.barometricPressureHpa?.takeIf { it.isFinite() && it > 0.0 }
    val segmentStartReason =
        point.segmentStartReason
            ?.takeIf { it.isNotBlank() }
    val extensionValues =
        listOf(
            accuracyMeters,
            effectiveAccuracyMeters,
            accuracyInterpretation,
            speedMps,
            elevationSource,
            heartRateBpm,
            stepCount,
            cadenceSpm,
            powerWatts,
            pressureHpa,
            segmentStartReason,
            point.locationProvider,
            point.locationSourceMode,
            point.gpsVerticalAccuracyMeters,
            point.gpsSpeedAccuracyMps,
            point.locationAgeMillis,
            point.gapDistanceMeters,
            point.gnssSatellitesUsed,
            point.gnssUsedCn0AvgDbHz,
            point.rawLocation,
        )
    if (extensionValues.all { it == null }) {
        return
    }

    textTag("extensions") {
        accuracyMeters?.let {
            textTag("gmap:accuracyMeters", formatFloat(it))
        }
        effectiveAccuracyMeters?.let {
            textTag("gmap:effectiveAccuracyMeters", formatFloat(it))
        }
        accuracyInterpretation?.let {
            textTag("gmap:accuracyInterpretation", it)
        }
        speedMps?.let {
            textTag("gmap:speedMps", formatFloat(it))
        }
        elevationSource?.let {
            textTag("gmap:elevationSource", it)
        }
        heartRateBpm?.let {
            textTag("gmap:heartRateBpm", it.toString())
            if (it in 1..255) textTag("gpxtpx:TrackPointExtension") { textTag("gpxtpx:hr", it.toString()) }
        }
        stepCount?.let {
            textTag("gmap:stepCount", it.toString())
        }
        cadenceSpm?.let {
            textTag("gmap:cadenceSpm", it.toString())
        }
        powerWatts?.let {
            textTag("gmap:powerWatts", it.toString())
        }
        pressureHpa?.let {
            textTag("gmap:pressureHpa", formatDouble(it))
        }
        segmentStartReason?.let {
            textTag("gmap:segmentStartReason", it)
        }
        point.gapDistanceMeters?.takeIf { it.isFinite() && it >= 0.0 }?.let {
            textTag("gmap:gapDistanceMeters", formatDouble(it))
        }
        point.rawLocation?.let { raw ->
            textTag("gmap:rawLatitude", formatCoordinate(raw.latitude))
            textTag("gmap:rawLongitude", formatCoordinate(raw.longitude))
        }
        point.locationProvider?.takeIf { it.isNotBlank() }?.let { textTag("gmap:locationProvider", it) }
        point.locationSourceMode?.takeIf { it.isNotBlank() }?.let { textTag("gmap:locationSourceMode", it) }
        point.gpsVerticalAccuracyMeters
            ?.takeIf { it.isFinite() && it >= 0f }
            ?.let { textTag("gmap:gpsVerticalAccuracyMeters", formatFloat(it)) }
        point.gpsSpeedAccuracyMps
            ?.takeIf { it.isFinite() && it >= 0f }
            ?.let { textTag("gmap:gpsSpeedAccuracyMps", formatFloat(it)) }
        point.locationAgeMillis?.takeIf { it >= 0L }?.let { textTag("gmap:locationAgeMillis", it.toString()) }
        point.gnssSatellitesUsed?.takeIf { it > 0 }?.let { textTag("gmap:gnssSatellitesUsed", it.toString()) }
        point.gnssUsedCn0AvgDbHz?.takeIf { it.isFinite() && it > 0f }?.let {
            textTag("gmap:gnssUsedCn0AvgDbHz", formatFloat(it))
        }
    }
}

private fun StringWriter.textTag(
    tagName: String,
    value: String,
) {
    append("<")
    append(tagName)
    append(">")
    append(escapeXmlText(value))
    append("</")
    append(tagName)
    append(">")
}

private fun StringWriter.textTag(
    tagName: String,
    content: StringWriter.() -> Unit,
) {
    append("<")
    append(tagName)
    append(">")
    content()
    append("</")
    append(tagName)
    append(">")
}

fun buildRecordingFileName(
    startedAtMillis: Long,
    endedAtMillis: Long,
): String = buildRecordingFileNameFromTitle(buildRecordingTitle(startedAtMillis, endedAtMillis))

fun buildRecordingFileNameFromTitle(title: String): String = "${sanitizeRecordingFileStem(title)}.gpx"

fun buildRecordingTitle(
    startedAtMillis: Long,
    endedAtMillis: Long,
): String =
    "${RECORDING_TITLE_DATE_FORMAT.format(Instant.ofEpochMilli(startedAtMillis))} " +
        "${RECORDING_TITLE_TIME_FORMAT.format(Instant.ofEpochMilli(startedAtMillis))} " +
        RECORDING_TITLE_TIME_FORMAT.format(Instant.ofEpochMilli(endedAtMillis))

private fun formatCoordinate(value: Double): String = String.format(Locale.US, "%.8f", value)

private fun formatElevation(value: Double): String = String.format(Locale.US, "%.1f", value)

private fun formatFloat(value: Float): String = String.format(Locale.US, "%.2f", value)

private fun formatDouble(value: Double): String = String.format(Locale.US, "%.2f", value)

private fun escapeXmlText(value: String): String =
    buildString(value.length) {
        value.forEach { char ->
            when (char) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(char)
            }
        }
    }

private fun sanitizeRecordingFileStem(input: String): String =
    input
        .replace(Regex("\\.gpx$", RegexOption.IGNORE_CASE), "")
        .replace(Regex("[^\\p{L}\\p{M}\\p{N}._-]+"), "-")
        .limitedToGpxFileStem()
        .trim('-')
        .ifBlank { "Recording" }

private val RECORDING_TITLE_TIME_FORMAT: DateTimeFormatter =
    DateTimeFormatter
        .ofPattern("HH:mm")
        .withZone(java.time.ZoneId.systemDefault())

private val RECORDING_TITLE_DATE_FORMAT: DateTimeFormatter =
    DateTimeFormatter
        .ofPattern("yyyy-MM-dd")
        .withZone(java.time.ZoneId.systemDefault())

private const val GLANCEMAP_GPX_EXTENSION_NAMESPACE = "https://glancemap.app/gpx/extensions/1"
