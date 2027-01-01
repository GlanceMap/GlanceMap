package com.glancemap.glancemapwearos.presentation.features.navigate

import com.glancemap.glancemapwearos.core.service.diagnostics.RecordingScreenOffDiagnostics
import com.glancemap.glancemapwearos.data.repository.SettingsRepository
import com.glancemap.glancemapwearos.presentation.features.navigate.guidance.GpxGuidanceSession
import com.glancemap.glancemapwearos.presentation.features.navigate.guidance.TurnByTurnGuidanceState
import com.glancemap.glancemapwearos.presentation.features.navigate.guidance.bearingDegrees
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.geo.firstIndexAtLeast
import com.glancemap.trailcore.guidance.TrailGuidanceProjection
import com.glancemap.trailcore.guidance.buildCumulativeDistances
import com.glancemap.trailcore.guidance.projectLocationToRoute
import org.mapsforge.core.model.LatLong
import java.util.Locale
import kotlin.math.abs
import com.glancemap.trailcore.guidance.REVERSE_SUGGESTION_DISTANCE_MARGIN_METERS as CORE_REVERSE_SUGGESTION_DISTANCE_MARGIN_METERS
import com.glancemap.trailcore.guidance.REVERSE_SUGGESTION_MAX_DISTANCE_METERS as CORE_REVERSE_SUGGESTION_MAX_DISTANCE_METERS
import com.glancemap.trailcore.guidance.START_HERE_MAX_ACCURACY_METERS as CORE_START_HERE_MAX_ACCURACY_METERS
import com.glancemap.trailcore.guidance.START_HERE_MIN_PROGRESS_METERS as CORE_START_HERE_MIN_PROGRESS_METERS
import com.glancemap.trailcore.guidance.START_HERE_MIN_REMAINING_METERS as CORE_START_HERE_MIN_REMAINING_METERS
import com.glancemap.trailcore.guidance.START_HERE_STABLE_SAMPLE_COUNT as CORE_START_HERE_STABLE_SAMPLE_COUNT

internal fun shouldUpdateZoomReferenceLatitude(
    currentLatitude: Double,
    nextLatitude: Double,
): Boolean =
    !currentLatitude.isFinite() ||
        abs(currentLatitude - nextLatitude) >= MAP_ZOOM_LATITUDE_UPDATE_THRESHOLD_DEGREES

internal fun buildTurnByTurnTelemetryMessage(
    state: TurnByTurnGuidanceState,
    trackId: String?,
    reversed: Boolean?,
    startReached: Boolean?,
    guideBackToRouteActive: Boolean,
    showGuideBackPrompt: Boolean,
    pendingStartDecision: GuidanceStartDecision?,
    paused: Boolean,
    routeStartBehavior: String,
    reverseSuggestionMode: String,
    offRouteThresholdMeters: Int,
    hapticsEnabled: Boolean,
    voiceGuidanceEnabled: Boolean,
    turnAlertsMode: String,
    offRouteAlertsEnabled: Boolean,
    guidanceGpsInAmbient: Boolean,
    activityProfile: String = SettingsRepository.DEFAULT_ACTIVITY_PROFILE,
    resolvedGpsIntervalMs: Long = SettingsRepository.DEFAULT_GPS_INTERVAL_MS,
    resolvedEtaFlatSpeedMps: Float = SettingsRepository.DEFAULT_GPX_FLAT_SPEED_MPS,
    resolvedTurnAlertMaxDistanceMeters: Double =
        turnAlertMaxDistanceMeters(SettingsRepository.DEFAULT_ACTIVITY_PROFILE),
): String {
    val instruction = state.nextInstruction
    return buildString {
        append("active=${state.active}")
        append(" paused=$paused")
        append(" mode=${state.mode}")
        append(" track=${trackId.telemetryTrackName()}")
        append(" reversed=${reversed ?: "na"}")
        append(" startReached=${startReached ?: "na"}")
        append(" next=${instruction?.command ?: "na"}")
        append(" nextSource=${instruction?.source ?: "na"}")
        append(" nextIndex=${instruction?.trackPointIndex ?: "na"}")
        append(" following=${state.followingInstruction?.command ?: "na"}")
        append(" distToInstructionM=${state.distanceToInstructionMeters.telemetryDistance()}")
        append(" distToFollowingM=${state.distanceToFollowingInstructionMeters.telemetryDistance()}")
        append(" distToStartM=${state.distanceToStartMeters.telemetryDistance()}")
        append(" distToRouteM=${state.distanceToRouteMeters.telemetryDistance()}")
        append(" remainingM=${state.distanceRemainingMeters.telemetryDistance()}")
        append(" progressPct=${state.routeProgressFraction.telemetryPercent()}")
        append(" etaSeconds=${state.estimatedRemainingSeconds ?: "na"}")
        append(" offRoute=${state.offRoute}")
        append(" guideBackActive=$guideBackToRouteActive")
        append(" guideBackPrompt=$showGuideBackPrompt")
        append(" startDecision=${pendingStartDecision ?: "none"}")
        append(" routeStartBehavior=$routeStartBehavior")
        append(" reverseSuggestion=$reverseSuggestionMode")
        append(" offRouteThresholdM=$offRouteThresholdMeters")
        append(" haptics=$hapticsEnabled")
        append(" voice=$voiceGuidanceEnabled")
        append(" turnAlerts=$turnAlertsMode")
        append(" offRouteAlerts=$offRouteAlertsEnabled")
        append(" guidanceGpsAmbient=$guidanceGpsInAmbient")
        append(" activityProfile=$activityProfile")
        append(" resolvedGpsIntervalMs=$resolvedGpsIntervalMs")
        append(" resolvedEtaFlatSpeedMps=${resolvedEtaFlatSpeedMps.telemetrySpeed()}")
        append(" resolvedTurnAlertMaxM=${resolvedTurnAlertMaxDistanceMeters.telemetryDistance()}")
    }
}

internal fun nearestGuidanceRoutePoint(
    session: GpxGuidanceSession?,
    currentLocation: LatLong?,
): LatLong? {
    if (session == null || currentLocation == null) return null
    val points = session.trailSession.routeLocations
    val projection =
        projectLocationToRoute(
            points = points,
            cumulativeDistancesMeters = session.cumulativeDistancesMeters,
            location = GeoPoint(currentLocation.latitude, currentLocation.longitude),
        ) ?: return null
    RecordingScreenOffDiagnostics.recordTbtProjection(points.lastIndex)
    return projectedLatLongOnRoute(points = points, projection = projection)
}

/** The routed way back to the GPX, measured once when it arrives rather than on every GPS fix. */
internal class GuideBackRoute(
    route: List<LatLong>,
) {
    val points: List<GeoPoint> = route.map { GeoPoint(it.latitude, it.longitude) }
    val cumulativeDistancesMeters: List<Double> = buildCumulativeDistances(points)
}

internal fun buildBrouterGuideBackState(
    baseState: TurnByTurnGuidanceState,
    active: Boolean,
    route: GuideBackRoute,
    currentLocation: LatLong?,
): TurnByTurnGuidanceState {
    val points = route.points
    val cumulative = route.cumulativeDistancesMeters
    val projection =
        currentLocation?.takeIf { active }?.let { location ->
            projectLocationToRoute(
                points = points,
                cumulativeDistancesMeters = cumulative,
                location = GeoPoint(location.latitude, location.longitude),
            )
        }
    if (currentLocation == null || projection == null) return baseState
    RecordingScreenOffDiagnostics.recordTbtProjection(points.lastIndex)
    val targetDistance =
        (projection.distanceFromStartMeters + GUIDE_BACK_ROUTE_BEARING_LOOKAHEAD_METERS)
            .coerceAtMost(cumulative.last())
    val targetIndex = cumulative.firstIndexAtLeast(targetDistance).coerceAtMost(points.lastIndex)
    val target = LatLong(points[targetIndex].latitude, points[targetIndex].longitude)
    return baseState.copy(
        distanceToRouteMeters = (cumulative.last() - projection.distanceFromStartMeters).coerceAtLeast(0.0),
        bearingToRouteDegrees = bearingDegrees(currentLocation, target).toFloat(),
    )
}

private fun projectedLatLongOnRoute(
    points: List<GeoPoint>,
    projection: TrailGuidanceProjection,
): LatLong? {
    val start = points.getOrNull(projection.segmentIndex) ?: return null
    val end = points.getOrNull(projection.segmentIndex + 1) ?: start
    val clampedT = projection.t.coerceIn(0.0, 1.0)
    return LatLong(
        start.latitude + (end.latitude - start.latitude) * clampedT,
        start.longitude + (end.longitude - start.longitude) * clampedT,
    )
}

internal fun String?.telemetryTrackName(): String =
    this
        ?.substringAfterLast('/')
        ?.take(MAX_TELEMETRY_TRACK_NAME_CHARS)
        ?: "none"

internal fun Double?.telemetryDistance(): String = this?.let { String.format(Locale.US, "%.1f", it) } ?: "na"

internal fun Float.telemetrySpeed(): String = String.format(Locale.US, "%.2f", this)

internal fun Float?.telemetryPercent(): String = this?.let { String.format(Locale.US, "%.1f", it.coerceIn(0f, 1f) * 100f) } ?: "na"

internal fun Double.roundTelemetryMeters(): Int? = if (isFinite()) toInt() else null

internal fun Float.roundTelemetryPercent(): Int? = if (isFinite()) (coerceIn(0f, 1f) * 100f).toInt() else null

internal enum class GuidanceStartDecision {
    START_HERE,
    REVERSE_ROUTE,
}

internal const val START_HERE_MIN_PROGRESS_METERS = CORE_START_HERE_MIN_PROGRESS_METERS
internal const val START_HERE_MIN_REMAINING_METERS = CORE_START_HERE_MIN_REMAINING_METERS
internal const val START_HERE_STABLE_SAMPLE_COUNT = CORE_START_HERE_STABLE_SAMPLE_COUNT
internal const val START_HERE_MAX_ACCURACY_METERS = CORE_START_HERE_MAX_ACCURACY_METERS
internal const val REVERSE_SUGGESTION_DISTANCE_MARGIN_METERS = CORE_REVERSE_SUGGESTION_DISTANCE_MARGIN_METERS
internal const val REVERSE_SUGGESTION_MAX_DISTANCE_METERS = CORE_REVERSE_SUGGESTION_MAX_DISTANCE_METERS
private const val MAX_TELEMETRY_TRACK_NAME_CHARS = 48
private const val GUIDE_BACK_ROUTE_BEARING_LOOKAHEAD_METERS = 20.0
private const val MAP_ZOOM_LATITUDE_UPDATE_THRESHOLD_DEGREES = 0.25
