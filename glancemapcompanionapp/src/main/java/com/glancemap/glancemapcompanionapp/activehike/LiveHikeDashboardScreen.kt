@file:Suppress("CyclomaticComplexMethod", "LongMethod", "MaxLineLength", "ReturnCount", "TooManyFunctions")

package com.glancemap.glancemapcompanionapp.activehike

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.PhoneClockFormat
import com.glancemap.glancemapcompanionapp.map.PhoneGeneralSettingsPreferences
import com.glancemap.glancemapcompanionapp.map.recording.phoneActivityMetricTiles
import com.glancemap.glancemapcompanionapp.map.recording.phoneRecordingActiveColor
import com.glancemap.glancemapcompanionapp.map.recording.phoneRecordingPausedColor
import com.glancemap.glancemapcompanionapp.map.recording.phoneRecordingPausedContentColor
import com.glancemap.glancemapcompanionapp.routes.LiveHikeWeatherContext
import com.glancemap.glancemapcompanionapp.routes.MissionDayWeatherSampleUi
import com.glancemap.glancemapcompanionapp.routes.labelResource
import com.glancemap.glancemapcompanionapp.weather.weatherConditionText
import com.glancemap.glancemapcompanionapp.weather.weatherWind
import com.glancemap.shared.transfer.ActiveHikePhase
import com.glancemap.shared.transfer.ActiveHikeSnapshot
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToInt

private val headerButtonSize = 48.dp
private const val CLOCK_TICK_MILLIS = 1_000L
private const val SLOW_CONNECTION_AFTER_MILLIS = 15_000L
private const val JUST_NOW_SECONDS = 10L
private const val SECONDS_PER_MINUTE = 60L
private const val SECONDS_PER_HOUR = 3_600L

/** A recording the watch stopped, kept on Live Watch until [onClear]. */
class LiveWatchEndedRecording(
    val ended: PhoneEndedRecording,
    val onClear: () -> Unit,
)

@Suppress("LongParameterList") // Keeps the existing explicit inputs unchanged.
@Composable
fun LiveHikeDashboardScreen(
    update: PhoneActiveHikeSnapshot,
    endedRecording: LiveWatchEndedRecording?,
    weather: LiveHikeWeatherContext?,
    onLoadWeather: ((Boolean) -> Unit)?,
    onSyncEnabledChanged: (Boolean) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val isMetric = remember(context) { PhoneGeneralSettingsPreferences(context).load().isMetric }
    val now by rememberNowMillis()
    val ended = endedRecording?.ended
    val onClearEnded = endedRecording?.onClear ?: {}
    WatchRecScreen(onBack) {
        if (ended != null && update == ended.last) {
            // Nothing runs on the watch any more: only the recording it stopped is left to show.
            EndedRecordingSection(ended, isMetric, collapsible = false, onClear = onClearEnded)
        } else {
            LiveWatchSession(update, now, isMetric, weather, onLoadWeather)
            ended?.let { EndedRecordingSection(it, isMetric, collapsible = true, onClear = onClearEnded) }
        }
        WatchRecSyncRow(enabled = true, onEnabledChanged = onSyncEnabledChanged)
    }
}

@Composable
private fun ColumnScope.LiveWatchSession(
    update: PhoneActiveHikeSnapshot,
    now: Long,
    isMetric: Boolean,
    weather: LiveHikeWeatherContext?,
    onLoadWeather: ((Boolean) -> Unit)?,
) {
    val context = LocalContext.current
    val snapshot = update.snapshot
    val recording = snapshot.phase.isRecording()
    val dashboard = snapshot.dashboard
    // Navigation can run with a recording; older watch apps send no dashboard and no such recording.
    val navigating = !recording && snapshot.phase != ActiveHikePhase.IDLE
    val recordingShown = recording || dashboard?.recording != null
    WatchRecStatusBanner(snapshot, now)
    WatchConnectionIndicator(update, now)
    if (navigating) {
        if (recordingShown) WatchSectionTitle(stringResource(R.string.live_watch_navigation))
        RouteProgress(snapshot)
        if (dashboard == null) {
            phoneActivityMetricTiles(watchRouteMetrics(context, snapshot, isMetric))
        } else {
            WatchDashboardPages(watchGuidancePages(context, dashboard.guidancePages, snapshot, isMetric))
        }
    }
    if (recordingShown) {
        if (navigating) WatchSectionTitle(stringResource(R.string.live_hike_recording))
        if (dashboard == null) {
            phoneActivityMetricTiles(watchRecordingMetrics(context, snapshot, isMetric))
        } else {
            val values =
                tickedRecordingValues(
                    dashboard.recordingValues,
                    dashboard.recording,
                    elapsedSinceUpdateSeconds(update.receivedAtEpochMillis, now),
                )
            WatchDashboardPages(
                pages =
                    watchRecordingPages(
                        context,
                        dashboard.recordingPages,
                        values,
                        dashboard.activityProfile,
                        isMetric,
                    ),
                // Below navigation only the first page shows until asked, to keep the screen short.
                collapsible = navigating,
            )
        }
    }
    // A recording follows no route, so weather is shown only when a planned day matches it.
    if (!recording || weather != null) {
        LiveHikeWeatherCard(
            weather = weather,
            snapshot = snapshot,
            onLoadWeather = onLoadWeather,
        )
    }
}

/** The recording the watch stopped, as last reported, until the user clears it. */
@Composable
private fun ColumnScope.EndedRecordingSection(
    ended: PhoneEndedRecording,
    isMetric: Boolean,
    collapsible: Boolean,
    onClear: () -> Unit,
) {
    val context = LocalContext.current
    val snapshot = ended.last.snapshot
    val dashboard = snapshot.dashboard
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(
                text = stringResource(R.string.live_watch_recording_ended_at, ended.endedAtEpochMillis.toLiveTimeText()),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onClear) { Text(stringResource(R.string.live_watch_clear)) }
        }
    }
    if (dashboard == null) {
        phoneActivityMetricTiles(watchRecordingMetrics(context, snapshot, isMetric))
    } else {
        WatchDashboardPages(
            pages =
                watchRecordingPages(
                    context,
                    dashboard.recordingPages,
                    dashboard.recordingValues,
                    dashboard.activityProfile,
                    isMetric,
                ),
            collapsible = collapsible,
        )
    }
}

/**
 * Shown once the watch has not answered for a while, while it should be reporting: the phone keeps
 * asking, so this says it is waiting and when the last update arrived.
 */
@Composable
private fun WatchConnectionIndicator(
    update: PhoneActiveHikeSnapshot,
    now: Long,
) {
    val phase = update.snapshot.phase
    if (phase == ActiveHikePhase.IDLE || phase == ActiveHikePhase.FINISHED) return
    if (now - update.receivedAtEpochMillis < SLOW_CONNECTION_AFTER_MILLIS) return
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = 4.dp),
    ) {
        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
        Text(
            text =
                stringResource(
                    R.string.live_watch_waiting_last_sync,
                    update.receivedAtEpochMillis.toLiveTimeWithSecondsText(),
                ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

/** The phone's clock, ticking every second while the screen shows. */
@Composable
private fun rememberNowMillis() =
    produceState(System.currentTimeMillis()) {
        while (true) {
            delay(CLOCK_TICK_MILLIS)
            value = System.currentTimeMillis()
        }
    }

/** Same header as the app's other full-page screens, above content that scrolls when it does not fit. */
@Composable
private fun WatchRecScreen(
    onBack: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val textResources = LocalResources.current
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalIconButton(
                onClick = onBack,
                modifier = Modifier.size(headerButtonSize),
                colors =
                    IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = textResources.getString(R.string.common_back_to_home_content_description),
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(
                text = textResources.getString(R.string.menu_live_hike),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            // Keeps the title centred opposite the back button.
            Spacer(modifier = Modifier.size(headerButtonSize))
        }
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

/** Uses the phone recorder's red and yellow while the watch is reporting; older updates turn neutral. */
@Composable
private fun WatchRecStatusBanner(
    snapshot: ActiveHikeSnapshot,
    now: Long,
) {
    val textResources = LocalResources.current
    val colors = MaterialTheme.colorScheme
    val status = rememberWatchRecStatus(snapshot)
    val paused = snapshot.phase == ActiveHikePhase.RECORDING_PAUSED || snapshot.phase == ActiveHikePhase.PAUSED
    val (containerColor, contentColor) =
        when {
            status == WatchRecStatus.STALE -> colors.surfaceContainerHighest to colors.onSurfaceVariant
            snapshot.offRoute -> colors.errorContainer to colors.onErrorContainer
            status == WatchRecStatus.RECORDING -> phoneRecordingActiveColor to Color.White
            paused -> phoneRecordingPausedColor to phoneRecordingPausedContentColor
            else -> colors.primaryContainer to colors.onPrimaryContainer
        }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        contentColor = contentColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (snapshot.phase.isRecording() || snapshot.dashboard?.recording != null) {
                Icon(
                    Icons.Filled.FiberManualRecord,
                    contentDescription = null,
                    // Red marks a recording that runs during navigation, when the banner is not red itself.
                    tint = if (snapshot.phase.isRecording()) contentColor else phoneRecordingActiveColor,
                    modifier = Modifier.size(12.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(snapshot.bannerStatusText(), style = MaterialTheme.typography.titleMedium)
                val routeTitle = snapshot.routeTitle.takeUnless { snapshot.phase.isRecording() }
                if (routeTitle != null) {
                    Text(
                        text = routeTitle,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                text = watchUpdateText(snapshot.recordedAtEpochMillis, now),
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

/** A recording also names its activity, as the watch's Hike and Bike dashboards differ. */
@Composable
private fun ActiveHikeSnapshot.bannerStatusText(): String {
    val status = liveStatusText()
    if (!phase.isRecording()) return status
    val profile =
        when (dashboard?.activityProfile) {
            PhoneActivityProfile.HIKE.storageValue -> R.string.hike_activity_hike
            PhoneActivityProfile.BIKE.storageValue -> R.string.hike_activity_bike
            else -> return status
        }
    return LocalResources.current.getString(
        R.string.live_watch_status_with_profile,
        status,
        LocalResources.current.getString(profile),
    )
}

/** How long ago the watch reported; after an hour, the clock time of that update. */
@Composable
private fun watchUpdateText(
    recordedAtEpochMillis: Long,
    now: Long,
): String {
    val resources = LocalResources.current
    val ageSeconds = ((now - recordedAtEpochMillis) / 1_000L).coerceAtLeast(0L)
    return when {
        ageSeconds < JUST_NOW_SECONDS -> resources.getString(R.string.live_watch_updated_now)
        ageSeconds < SECONDS_PER_MINUTE ->
            resources.getString(R.string.live_watch_updated_seconds, ageSeconds.toInt())
        ageSeconds < SECONDS_PER_HOUR ->
            resources.getString(R.string.live_watch_updated_minutes, (ageSeconds / SECONDS_PER_MINUTE).toInt())
        else -> resources.getString(R.string.live_hike_watch_update_value, recordedAtEpochMillis.toLiveTimeText())
    }
}

@Composable
private fun WatchSectionTitle(label: String) {
    Text(
        text = label,
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(top = 4.dp),
    )
}

/** The watch's dashboard pages, two tiles per row as on the watch; page labels only when there are several. */
@Composable
private fun ColumnScope.WatchDashboardPages(
    pages: List<List<WatchDashboardTile>>,
    collapsible: Boolean = false,
) {
    if (pages.isEmpty()) return
    val resources = LocalResources.current
    var showAll by rememberSaveable { mutableStateOf(false) }
    val shown = if (collapsible && !showAll) pages.take(1) else pages
    shown.forEachIndexed { index, page ->
        if (pages.size > 1) {
            Text(
                text = resources.getString(R.string.live_watch_page, index + 1),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium,
            )
        }
        page.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { tile -> WatchDashboardTileView(tile, Modifier.weight(1f)) }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
    if (collapsible && pages.size > 1) {
        TextButton(onClick = { showAll = !showAll }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text(
                resources.getString(
                    if (showAll) R.string.live_watch_show_fewer_pages else R.string.live_watch_show_all_pages,
                ),
            )
        }
    }
}

@Composable
private fun WatchDashboardTileView(
    tile: WatchDashboardTile,
    modifier: Modifier,
) {
    val resources = LocalResources.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = resources.getString(tile.label),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (tile.bluetooth) {
                    Icon(
                        Icons.Filled.Bluetooth,
                        contentDescription = resources.getString(R.string.live_watch_bluetooth),
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
            Text(tile.value, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun RouteProgress(snapshot: ActiveHikeSnapshot) {
    val progress = snapshot.progressFraction ?: return
    val textResources = LocalResources.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LinearProgressIndicator(progress = { progress.toFloat() }, modifier = Modifier.fillMaxWidth())
        Text(
            text = textResources.getString(R.string.live_hike_value_of_route_complete, (progress * 100).roundToInt()),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

/** Controls whether the watch sends its progress; kept off the menu so the menu row only opens the screen. */
@Composable
private fun WatchRecSyncRow(
    enabled: Boolean,
    onEnabledChanged: (Boolean) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Row(
            modifier =
                Modifier
                    .toggleable(value = enabled, role = Role.Switch, onValueChange = onEnabledChanged)
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = LocalResources.current.getString(R.string.menu_live_hike_sync),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            Switch(checked = enabled, onCheckedChange = null)
        }
    }
}

@Composable
private fun LiveHikeWeatherCard(
    weather: LiveHikeWeatherContext?,
    snapshot: ActiveHikeSnapshot,
    onLoadWeather: ((Boolean) -> Unit)?,
) {
    val textResources = LocalResources.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = textResources.getString(R.string.live_hike_weather_along_the_hike),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelMedium,
            )
            when {
                weather == null -> {
                    Text(
                        text = textResources.getString(R.string.live_hike_no_selected_mission_plan_day_matches_this),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                weather.plannedDate == null -> {
                    Text(
                        text =
                            textResources.getString(
                                R.string.live_hike_add_a_date_to_value_in_mission,
                                weather.dayName,
                            ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                weather.plannedStartTime == null -> {
                    Text(
                        text = textResources.getString(R.string.live_hike_add_a_planned_start_time_in_mission),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    onLoadWeather?.let { load ->
                        TextButton(onClick = { load(false) }) {
                            Text(textResources.getString(R.string.live_hike_load_daily_forecast))
                        }
                    }
                }

                weather.isLoading -> {
                    Text(
                        text = textResources.getString(R.string.mission_profile_loading_planned_weather),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                weather.samples.isEmpty() -> {
                    Text(
                        text =
                            textResources.getString(
                                R.string.live_hike_prepare_weather_for_value_start_value_before,
                                weather.plannedDate,
                                weather.plannedStartTime,
                            ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    onLoadWeather?.let { load ->
                        TextButton(onClick = { load(false) }) {
                            Text(textResources.getString(R.string.live_hike_load_planned_weather))
                        }
                    }
                }

                else -> {
                    Text(
                        text =
                            textResources.getString(
                                R.string.live_hike_value_planned_start_value,
                                weather.plannedDate,
                                weather.plannedStartTime,
                            ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    nearestWeatherSample(weather.samples, snapshot)?.let { sample ->
                        Text(
                            text =
                                textResources.getString(
                                    R.string.live_hike_nearest_planned_point_value,
                                    textResources
                                        .getString(sample.target.position.labelResource())
                                        .lowercase(),
                                ),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    weather.samples.forEach { sample ->
                        LiveHikeWeatherSampleRow(sample)
                    }
                    weather.message?.let { message ->
                        Text(
                            text = message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    val fetchedAt = weather.samples.mapNotNull { sample -> sample.forecast?.fetchedAtEpochMillis }.maxOrNull()
                    fetchedAt?.let { updatedAt ->
                        Text(
                            text =
                                textResources.getString(
                                    R.string.mission_plan_updated_value,
                                    updatedAt.toLiveDateTimeText(),
                                ) +
                                    if (weather.samples.any(MissionDayWeatherSampleUi::isStale)) {
                                        textResources.getString(R.string.mission_plan_cached_unable_to_update)
                                    } else if (weather.samples.any(MissionDayWeatherSampleUi::isCached)) {
                                        textResources.getString(R.string.mission_plan_cached)
                                    } else {
                                        ""
                                    },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    onLoadWeather?.let { load ->
                        TextButton(onClick = { load(true) }) {
                            Text(textResources.getString(R.string.live_hike_refresh_planned_weather))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveHikeWeatherSampleRow(sample: MissionDayWeatherSampleUi) {
    val textResources = LocalResources.current
    val scheduled = sample.scheduledOutlook
    val daily = sample.dailyOutlook
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text =
                "${textResources.getString(sample.target.position.labelResource()).uppercase()} • " +
                    "${sample.scheduledTimeIso8601?.toLivePlannedTimeText() ?: "time unavailable"} • " +
                    sample.target.location.label,
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelMedium,
        )
        when {
            scheduled != null -> {
                Text(
                    text = weatherConditionText(textResources, scheduled.weatherCode),
                    style = MaterialTheme.typography.bodyMedium,
                )
                val metrics =
                    listOfNotNull(
                        scheduled.temperatureCelsius?.let { value -> "${value.roundToInt()}°C" },
                        scheduled.precipitationProbabilityPercent?.let { value ->
                            textResources.getString(R.string.mission_plan_rain_value, value.roundToInt())
                        },
                        scheduled.windGustKilometersPerHour?.let { value ->
                            textResources.getString(R.string.mission_plan_gusts_value, weatherWind(value))
                        },
                    )
                if (metrics.isNotEmpty()) {
                    Text(
                        text = metrics.joinToString("  •  "),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            daily != null -> {
                Text(
                    text =
                        textResources.getString(
                            R.string.mission_profile_daily_outlook_value,
                            weatherConditionText(textResources, daily.weatherCode),
                        ),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            else -> {
                Text(
                    text =
                        sample.message
                            ?: textResources.getString(
                                R.string.mission_profile_forecast_unavailable_at_this_gpx_location,
                            ),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

private fun nearestWeatherSample(
    samples: List<MissionDayWeatherSampleUi>,
    snapshot: ActiveHikeSnapshot,
): MissionDayWeatherSampleUi? {
    val routeDistance = samples.maxOfOrNull { sample -> sample.target.distanceFromDayStartMeters } ?: return null
    val activeDistance = snapshot.progressFraction?.times(routeDistance) ?: return samples.firstOrNull()
    return samples.minByOrNull { sample -> abs(sample.target.distanceFromDayStartMeters - activeDistance) }
}

@Composable
fun LiveHikeDashboardWaitingScreen(
    syncEnabled: Boolean,
    watchIdle: Boolean,
    onSyncEnabledChanged: (Boolean) -> Unit,
    onBack: () -> Unit,
) {
    val textResources = LocalResources.current
    WatchRecScreen(onBack) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text =
                        textResources.getString(
                            when {
                                !syncEnabled -> R.string.live_hike_live_hike_sync_is_off
                                watchIdle -> R.string.live_hike_no_active_hike
                                else -> R.string.live_hike_waiting_for_a_watch_update
                            },
                        ),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text =
                        if (syncEnabled) {
                            textResources.getString(R.string.live_hike_progress_will_appear_here_as_soon_as)
                        } else {
                            textResources.getString(R.string.live_hike_turn_it_on_to_receive_watch_progress)
                        },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        WatchRecSyncRow(enabled = syncEnabled, onEnabledChanged = onSyncEnabledChanged)
        if (syncEnabled) {
            Text(
                text = textResources.getString(R.string.live_hike_start_turn_by_turn_navigation_or_recording),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (!watchIdle) {
            Text(
                text = textResources.getString(R.string.live_hike_if_this_stays_empty_install_a_watch),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

private fun ActiveHikePhase.isRecording(): Boolean = this == ActiveHikePhase.RECORDING || this == ActiveHikePhase.RECORDING_PAUSED

@Composable
internal fun ActiveHikeSnapshot.liveStatusText(): String {
    val textResources = LocalResources.current
    return when {
        offRoute -> textResources.getString(R.string.live_hike_off_route_check_the_watch)
        phase == ActiveHikePhase.RECORDING_PAUSED -> textResources.getString(R.string.live_hike_recording_paused)
        phase == ActiveHikePhase.RECORDING -> textResources.getString(R.string.live_hike_recording)
        phase == ActiveHikePhase.PAUSED -> textResources.getString(R.string.live_hike_navigation_paused)
        phase == ActiveHikePhase.FOLLOWING_ROUTE -> textResources.getString(R.string.live_hike_on_route)
        phase == ActiveHikePhase.TO_START -> textResources.getString(R.string.live_hike_heading_to_the_start)
        phase == ActiveHikePhase.WAITING_FOR_LOCATION -> textResources.getString(R.string.live_hike_waiting_for_gps)
        phase == ActiveHikePhase.FINISHED -> textResources.getString(R.string.live_hike_route_complete)
        phase == ActiveHikePhase.IDLE -> textResources.getString(R.string.live_hike_no_active_hike)
        else -> textResources.getString(R.string.live_hike_active_hike)
    }
}

internal fun Long.toLiveTimeText(): String = PhoneClockFormat.time.format(toLocalDateTime())

/** The clock time with seconds, for the last sync, when a few seconds matter. */
private fun Long.toLiveTimeWithSecondsText(): String =
    DateTimeFormatter
        .ofPattern(if (PhoneClockFormat.is24Hour) "HH:mm:ss" else "h:mm:ss a")
        .format(toLocalDateTime())

private fun Long.toLiveDateTimeText(): String = PhoneClockFormat.shortDateTime(toLocalDateTime())

private fun Long.toLocalDateTime() = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault())

private fun String.toLivePlannedTimeText(): String = substringAfter('T', missingDelimiterValue = this).take(5)
