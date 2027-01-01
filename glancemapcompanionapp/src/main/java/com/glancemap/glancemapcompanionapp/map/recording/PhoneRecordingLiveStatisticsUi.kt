package com.glancemap.glancemapcompanionapp.map.recording

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.glancemapcompanionapp.routes.RecordedActivityStatistics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@Composable
internal fun PhoneRecordingLiveStatisticsGrid(
    recording: PhoneRecordingUiState,
    settings: PhoneGeneralSettings,
    nowMillis: Long,
) {
    var track by remember(recording.session.generation) { mutableStateOf(RecordedActivityStatistics()) }
    val requests =
        remember(recording.session.generation) {
            Channel<Pair<PhoneRecordingUiState, PhoneGeneralSettings>>(Channel.CONFLATED)
        }
    val calculationLock = remember { Mutex() }
    val statisticsCache = remember(recording.session.generation) { PhoneRecordingStatisticsCache() }
    DisposableEffect(requests) {
        onDispose { requests.close() }
    }
    LaunchedEffect(recording.session.generation, recording.pointsRevision, recording.activityProfile, settings) {
        requests.trySend(recording to settings)
    }
    LaunchedEffect(requests) {
        for ((snapshot, currentSettings) in requests) {
            track =
                withContext(Dispatchers.Default) {
                    calculationLock.withLock {
                        phoneRecordingTrackStatistics(snapshot, currentSettings, statisticsCache)
                    }
                }
        }
    }
    val steps by PhoneRecordingSessionStore.steps.collectAsStateWithLifecycle()
    val stepCount = steps.count.takeIf { steps.generation == recording.session.generation }
    val statistics = phoneRecordingLiveStatistics(recording, track, nowMillis, stepCount)
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val metrics =
        remember(statistics, settings.isMetric, configuration) {
            phoneActivityMetrics(context, statistics, settings.isMetric).filterNot {
                it.label in
                    setOf(R.string.activity_average_power, R.string.activity_max_power, R.string.activity_max_cadence)
            }
        }
    val profile = if (recording.session.isActive) recording.activityProfile else settings.recordingActivity
    val currentMetrics =
        remember(recording.pointsRevision, recording.points, settings.isMetric, configuration) {
            phoneRecordingCurrentMetrics(context, recording, settings.isMetric)
        }
    PhoneRecordingDashboardGrid(metrics + currentMetrics, profile)
}

@Composable
private fun PhoneRecordingDashboardGrid(
    metrics: List<PhoneActivityMetric>,
    profile: PhoneActivityProfile,
) {
    val context = LocalContext.current
    val dashboardPreferences = remember(context) { PhoneRecordingDashboardPreferences(context) }
    val dashboardRevision by PhoneRecordingDashboardChanges.revision.collectAsStateWithLifecycle()
    val pages = remember(profile, dashboardRevision) { dashboardPreferences.load(profile) }
    val showMode = remember(dashboardRevision) { dashboardPreferences.loadShowMode() }
    val metricsByLabel = metrics.associateBy { it.label }
    val rows =
        pages.map { page ->
            page.map { name ->
                val label = PhoneDashboardMetric.entries.first { it.name == name }.label
                metricsByLabel[label] ?: PhoneActivityMetric(label, "—")
            }
        }
    PhoneRecordingDashboardRows(rows, showMode, Modifier.fillMaxWidth().testTag("recording-live-statistics"))
}
