package com.glancemap.glancemapwearos.presentation.features.navigate.activehike

import com.glancemap.glancemapwearos.AppContainer
import com.glancemap.glancemapwearos.presentation.features.recording.TraceRecordingUiState
import com.glancemap.glancemapwearos.presentation.features.recording.dashboard.RecordingDashboardStatisticsCache
import com.glancemap.shared.transfer.ActiveHikePhase
import com.glancemap.shared.transfer.ActiveHikeSnapshot

/** Guidance older than this yields to a running recording, which is measured without the map. */
private const val GUIDANCE_FRESH_MILLIS = 60_000L

/** The guidance session owned by the GPX view model; it exists without the map being shown. */
internal data class WatchGuidanceSessionState(
    val routeId: String,
    val routeTitle: String?,
    val paused: Boolean,
)

/** Current state for a phone request; reading it never starts a view model. */
internal fun AppContainer.currentActiveHikeSnapshot(
    nowEpochMillis: Long = System.currentTimeMillis(),
): ActiveHikeSnapshot? =
    resolveActiveHikeSnapshot(
        guidance = startedGuidanceSession(),
        latestGuidance = latestGuidanceSnapshot,
        recording = startedRecordingState(),
        nowEpochMillis = nowEpochMillis,
    )

/** Requests can overlap with each other, so this cache is locked while used. */
private val requestStatisticsCache = RecordingDashboardStatisticsCache()

/** Adds the dashboard to a reply; like the snapshot, it reads a recording only if one was started. */
internal fun AppContainer.withRequestDashboard(
    snapshot: ActiveHikeSnapshot,
    settings: WatchDashboardSettings,
): ActiveHikeSnapshot =
    synchronized(requestStatisticsCache) {
        snapshot.withWatchDashboard(settings, startedRecordingState(), requestStatisticsCache)
    }

/**
 * Answers a phone request without the map screen.
 *
 * Guidance progress is calculated only while the watch app is open, so it keeps the time it was
 * calculated at and the phone can tell that it is old. Returns null when guidance is running but
 * was never calculated, because neither progress nor "idle" would be true.
 */
internal fun resolveActiveHikeSnapshot(
    guidance: WatchGuidanceSessionState?,
    latestGuidance: ActiveHikeSnapshot?,
    recording: TraceRecordingUiState?,
    nowEpochMillis: Long,
): ActiveHikeSnapshot? {
    val recordingSnapshot = recording?.takeIf { it.active }?.toActiveHikeSnapshot(nowEpochMillis)
    val idleOrRecording = recordingSnapshot ?: emptySnapshot(ActiveHikePhase.IDLE, nowEpochMillis)
    val routeGuidance = latestGuidance?.takeIf { it.routeId == guidance?.routeId }
    return when {
        guidance == null -> idleOrRecording
        guidance.paused ->
            routeGuidance?.copy(phase = ActiveHikePhase.PAUSED, recordedAtEpochMillis = nowEpochMillis)
                ?: emptySnapshot(ActiveHikePhase.PAUSED, nowEpochMillis, guidance)
        routeGuidance.isFresh(nowEpochMillis) -> routeGuidance
        else -> recordingSnapshot ?: routeGuidance
    }
}

private fun ActiveHikeSnapshot?.isFresh(nowEpochMillis: Long): Boolean {
    val recordedAt = this?.recordedAtEpochMillis ?: return false
    return nowEpochMillis - recordedAt <= GUIDANCE_FRESH_MILLIS
}

private fun emptySnapshot(
    phase: ActiveHikePhase,
    nowEpochMillis: Long,
    guidance: WatchGuidanceSessionState? = null,
): ActiveHikeSnapshot =
    ActiveHikeSnapshot(
        phase = phase,
        routeId = guidance?.routeId?.takeIf(String::isNotBlank),
        routeTitle = guidance?.routeTitle?.takeIf(String::isNotBlank),
        distanceFromStartMeters = null,
        distanceRemainingMeters = null,
        progressFraction = null,
        estimatedRemainingSeconds = null,
        remainingAscentMeters = null,
        remainingDescentMeters = null,
        offRoute = false,
        recordedAtEpochMillis = nowEpochMillis,
    )
