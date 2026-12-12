package com.glancemap.glancemapwearos.presentation.features.navigate.activehike

import android.util.Log
import com.glancemap.glancemapwearos.data.repository.SettingsRepository
import com.glancemap.glancemapwearos.data.repository.isRecordingDashboardMetricAllowedForProfile
import com.glancemap.glancemapwearos.presentation.features.recording.TraceRecordingUiState
import com.glancemap.glancemapwearos.presentation.features.recording.dashboard.RecordingDashboardStatisticsCache
import com.glancemap.glancemapwearos.presentation.features.recording.dashboard.buildRecordingDashboardSnapshot
import com.glancemap.glancemapwearos.presentation.features.recording.dashboard.recordingMetricDefinitions
import com.glancemap.glancemapwearos.presentation.features.recording.dashboard.recordingMetricPhoneValue
import com.glancemap.shared.transfer.ActiveHikeDashboard
import com.glancemap.shared.transfer.ActiveHikeRecordingState
import com.glancemap.shared.transfer.ActiveHikeSnapshot
import kotlinx.coroutines.flow.first

/** Tiles per watch dashboard page, for both the recording and the turn-by-turn dashboards. */
private const val DASHBOARD_PAGE_SIZE = 4

private const val TAG = "WatchActiveHike"

/** The dashboard pages as set up on the watch, and what the recording tiles need to be calculated. */
internal data class WatchDashboardSettings(
    val recordingSlots: List<String>,
    val guidanceSlots: List<String>,
    val userWeightKg: Float,
    val backpackWeightKg: Float,
    val bikeWeightKg: Float,
)

internal suspend fun SettingsRepository.watchDashboardSettings(): WatchDashboardSettings =
    WatchDashboardSettings(
        recordingSlots = recordingDashboardMetricSlots.first(),
        guidanceSlots = turnByTurnDashboardMetricSlots.first(),
        userWeightKg = userWeightKg.first(),
        backpackWeightKg = backpackWeightKg.first(),
        bikeWeightKg = bikeWeightKg.first(),
    )

/**
 * Adds the watch's dashboard pages, and while a recording runs (also during turn-by-turn navigation) the
 * value of every metric the watch records, so the phone can show them all, not only the dashboard's tiles.
 */
internal fun ActiveHikeSnapshot.withWatchDashboard(
    settings: WatchDashboardSettings,
    recording: TraceRecordingUiState?,
    statisticsCache: RecordingDashboardStatisticsCache,
    nowEpochMillis: Long = System.currentTimeMillis(),
): ActiveHikeSnapshot {
    val activeRecording = recording?.takeIf { it.active }
    val dashboard =
        runCatching {
            ActiveHikeDashboard(
                activityProfile = activeRecording?.activityProfile,
                recording =
                    activeRecording?.let {
                        if (it.paused) ActiveHikeRecordingState.PAUSED else ActiveHikeRecordingState.RUNNING
                    },
                recordingPages = settings.recordingSlots.chunked(DASHBOARD_PAGE_SIZE),
                guidancePages = settings.guidanceSlots.chunked(DASHBOARD_PAGE_SIZE),
                recordingValues =
                    activeRecording
                        ?.let { recordingValues(it, settings, statisticsCache, nowEpochMillis) }
                        .orEmpty(),
            )
        }.onFailure { error ->
            Log.w(TAG, "Leaving the dashboard out of the phone update: ${error.message}")
        }.getOrNull()
    return copy(dashboard = dashboard)
}

private fun recordingValues(
    recording: TraceRecordingUiState,
    settings: WatchDashboardSettings,
    statisticsCache: RecordingDashboardStatisticsCache,
    nowEpochMillis: Long,
) = buildRecordingDashboardSnapshot(
    state = recording,
    nowMillis = nowEpochMillis,
    userWeightKg = settings.userWeightKg,
    backpackWeightKg = settings.backpackWeightKg,
    bikeWeightKg = settings.bikeWeightKg,
    activityProfile = recording.activityProfile,
    recordedStatistics =
        statisticsCache.getOrBuild(
            points = recording.points,
            userWeightKg = settings.userWeightKg,
            backpackWeightKg = settings.backpackWeightKg,
            bikeWeightKg = settings.bikeWeightKg,
            activityProfile = recording.activityProfile,
        ),
).let { snapshot ->
    phoneRecordingMetricIds(settings.recordingSlots, recording.activityProfile)
        .associateWith { id -> recordingMetricPhoneValue(id, snapshot) }
}

/**
 * Every metric the watch records for this profile, not only the ones on its dashboard, so the phone can
 * show all of them. The dashboard's own ids come first; an id without a reading is sent with no value.
 */
internal fun phoneRecordingMetricIds(
    dashboardSlots: List<String>,
    activityProfile: String,
): List<String> =
    (dashboardSlots + recordingMetricDefinitions.map { it.id })
        .distinct()
        .filter { id -> isRecordingDashboardMetricAllowedForProfile(activityProfile, id) }
