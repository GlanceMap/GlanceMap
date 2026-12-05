package com.glancemap.glancemapcompanionapp.map.recording

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.PhoneGeneralSettings
import com.glancemap.glancemapcompanionapp.map.PhoneRecordingSessionStore
import com.glancemap.glancemapcompanionapp.map.PhoneRecordingUiState
import com.glancemap.glancemapcompanionapp.map.tools.mapToolsMapSettingPicker
import com.glancemap.glancemapcompanionapp.routes.RecordedActivityStatistics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@Composable
internal fun phoneRecordingLiveStatisticsGrid(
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
    val steps by PhoneRecordingSessionStore.steps.collectAsState()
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
    val profile = if (recording.session.isActive) recording.activityProfile else settings.activityProfile
    val currentMetrics =
        remember(recording.pointsRevision, recording.points, settings.isMetric, configuration) {
            phoneRecordingCurrentMetrics(context, recording, settings.isMetric)
        }
    phoneRecordingDashboardGrid(metrics + currentMetrics, profile)
}

@Composable
private fun phoneRecordingDashboardGrid(
    metrics: List<PhoneActivityMetric>,
    profile: PhoneActivityProfile,
) {
    val context = LocalContext.current
    val dashboardPreferences = remember(context) { PhoneRecordingDashboardPreferences(context) }
    val dashboardRevision by PhoneRecordingDashboardChanges.revision.collectAsState()
    val pages = remember(profile, dashboardRevision) { dashboardPreferences.load(profile) }
    val metricsByLabel = metrics.associateBy { it.label }
    var selectedPage by remember(profile) { mutableIntStateOf(-1) }
    val currentPage = selectedPage.takeIf { it in pages.indices } ?: -1
    Column(
        Modifier.fillMaxWidth().testTag("recording-live-statistics"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        mapToolsMapSettingPicker(
            label = stringResource(R.string.phone_rec_dashboard),
            selectedLabel =
                if (currentPage < 0) {
                    stringResource(R.string.phone_rec_dashboard_all)
                } else {
                    stringResource(R.string.phone_rec_dashboard_page, currentPage + 1, pages.size)
                },
            options =
                listOf(-1 to stringResource(R.string.phone_rec_dashboard_all)) +
                    pages.indices.map { it to stringResource(R.string.phone_rec_dashboard_page, it + 1, pages.size) },
            onSelect = { selectedPage = it },
        )
        visiblePhoneDashboardPages(pages, currentPage).forEach { page ->
            val row =
                page.map { name ->
                    val label = PhoneDashboardMetric.entries.first { it.name == name }.label
                    metricsByLabel[label] ?: PhoneActivityMetric(label, "—")
                }
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { metric ->
                    Surface(
                        modifier = Modifier.weight(1f).fillMaxHeight().testTag("recording-metric-${metric.label}"),
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    ) {
                        Column(Modifier.padding(4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(stringResource(metric.label), style = MaterialTheme.typography.labelSmall)
                            Text(metric.value, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}
