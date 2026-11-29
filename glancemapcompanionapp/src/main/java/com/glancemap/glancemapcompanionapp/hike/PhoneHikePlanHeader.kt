package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Hiking
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.PhoneActivityProfile

internal data class PhoneHikeHeaderInfo(
    val departureLabel: String?,
    val finishLabel: String,
    /** Walking time shown between departure and arrival. */
    val durationLabel: String,
    /** Distance, climb, descent and time to sunset, each with its icon, on one small line. */
    val stats: List<PhoneHikeStat>,
    val activity: PhoneActivityProfile,
    /** Flat pace of the chosen activity, shown in the Hike / Bike menu. */
    val pace: String = "",
    val weatherLoaded: Boolean,
    val weatherLoading: Boolean,
    /** When the loaded forecasts were fetched, as a clock time under the weather icon. */
    val weatherUpdatedLabel: String? = null,
    /** True when an older saved forecast is shown because a fresh one could not be loaded. */
    val weatherStale: Boolean = false,
    /** Route title for the navigation icon's description, and whether that icon shows. */
    val routeTitle: String = "",
    val start: PhoneHikeStartState = PhoneHikeStartState.HIDDEN,
    val sendToWatch: PhoneHikeSendToWatchState = PhoneHikeSendToWatchState.HIDDEN,
)

/** The Activity header's navigation icon, which starts phone navigation like Start on a Library GPX. */
internal enum class PhoneHikeStartState {
    /** No start action, or this route is already being guided (the navigation panel takes over). */
    HIDDEN,
    READY,

    /** Another route is being guided or prepared. */
    BUSY,
    STARTING,
}

/** The Activity header's Send to Watch icon. */
internal enum class PhoneHikeSendToWatchState {
    /** The watch is off, or the tab does not show a Library GPX. */
    HIDDEN,
    READY,

    /** A mission day is being cut from its GPX for the watch. */
    PREPARING,
}

internal class PhoneHikeHeaderActions(
    val onDeparture: () -> Unit,
    val onArrival: () -> Unit,
    /** Loads route weather; true forces a refresh of saved forecasts. */
    val onWeather: (Boolean) -> Unit,
    val onActivity: (PhoneActivityProfile) -> Unit,
    val onStart: () -> Unit = {},
    val onSendToWatch: () -> Unit = {},
)

/**
 * One row with departure, walking time and arrival (either time can be set; the other follows), the pacing menu,
 * and the route-weather button, then one small line of route numbers ending with the phone-navigation and Send to
 * Watch icons. The tab above already names the route.
 */
@Suppress("FunctionNaming")
@Composable
internal fun PhoneHikePlanHeader(
    info: PhoneHikeHeaderInfo,
    actions: PhoneHikeHeaderActions,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (info.departureLabel == null) {
                FilledTonalButton(
                    onClick = actions.onDeparture,
                    modifier = Modifier.weight(1f).testTag("hike-departure"),
                ) {
                    Icon(Icons.Default.Schedule, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.hike_set_departure_cta),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                PhoneHikeTimeSpan(
                    PhoneHikeTimeSpanLabels(info.departureLabel, info.durationLabel, info.finishLabel),
                    onDeparture = actions.onDeparture,
                    onArrival = actions.onArrival,
                )
                Spacer(Modifier.weight(1f))
            }
            ActivityMenu(info.activity, info.pace, actions.onActivity)
            WeatherButton(info, actions.onWeather)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { PhoneHikeStatsLine(info.stats) }
            StartButton(info, actions.onStart)
            SendToWatchButton(info.sendToWatch, actions.onSendToWatch)
        }
    }
}

@Suppress("FunctionNaming")
@Composable
private fun WeatherButton(
    info: PhoneHikeHeaderInfo,
    onWeather: (Boolean) -> Unit,
) {
    when {
        // Every state keeps the same 48 dp plain slot, so the row looks the same before and after loading.
        info.weatherLoading ->
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            }
        info.weatherLoaded ->
            IconButton(onClick = { onWeather(true) }, modifier = Modifier.size(48.dp).testTag("hike-refresh-weather")) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    // A cloud with a small refresh arrow, so it reads as "refresh weather", not a generic reload.
                    Box(Modifier.size(22.dp)) {
                        Icon(Icons.Default.Cloud, stringResource(R.string.hike_refresh_weather), Modifier.size(22.dp))
                        Icon(
                            Icons.Default.Refresh,
                            null,
                            Modifier
                                .size(11.dp)
                                .align(Alignment.BottomEnd)
                                .background(MaterialTheme.colorScheme.surface, CircleShape),
                        )
                    }
                    info.weatherUpdatedLabel?.let { WeatherUpdatedLabel(it, info.weatherStale) }
                }
            }
        else ->
            IconButton(onClick = { onWeather(false) }, modifier = Modifier.size(48.dp).testTag("hike-load-weather")) {
                Icon(Icons.Default.Cloud, stringResource(R.string.hike_load_weather), Modifier.size(22.dp))
            }
    }
}

/** When the forecasts were fetched, under the weather icon; in the error colour when an older one is shown. */
@Suppress("FunctionNaming")
@Composable
private fun WeatherUpdatedLabel(
    label: String,
    stale: Boolean,
) {
    val description =
        stringResource(if (stale) R.string.hike_forecast_stale else R.string.hike_forecast_updated, label)
    Text(
        label,
        style = MaterialTheme.typography.labelSmall,
        color = if (stale) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        modifier = Modifier.testTag("hike-weather-updated").semantics { contentDescription = description },
    )
}

/**
 * Same tonal navigation icon as Start on a Library GPX row. Hidden while any route is guided or being prepared, whose
 * card then shows its own Pause and Stop.
 */
@Suppress("FunctionNaming")
@Composable
private fun StartButton(
    info: PhoneHikeHeaderInfo,
    onStart: () -> Unit,
) {
    if (info.start != PhoneHikeStartState.READY && info.start != PhoneHikeStartState.STARTING) return
    val starting = info.start == PhoneHikeStartState.STARTING
    val description =
        stringResource(
            if (starting) R.string.phone_guidance_starting_cd else R.string.phone_guidance_start_cd,
            info.routeTitle,
        )
    FilledTonalIconButton(
        onClick = onStart,
        enabled = !starting,
        modifier = Modifier.size(40.dp).testTag("hike-start-guidance").semantics { contentDescription = description },
    ) {
        if (starting) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        } else {
            Icon(Icons.Default.Navigation, contentDescription = null, modifier = Modifier.size(20.dp))
        }
    }
}

/** Sends what the tab shows to the watch: the whole GPX, or the mission day cut from it. */
@Suppress("FunctionNaming")
@Composable
private fun SendToWatchButton(
    state: PhoneHikeSendToWatchState,
    onSendToWatch: () -> Unit,
) {
    if (state == PhoneHikeSendToWatchState.HIDDEN) return
    val preparing = state == PhoneHikeSendToWatchState.PREPARING
    val description = stringResource(R.string.transfer_title_send_to_watch)
    FilledTonalIconButton(
        onClick = onSendToWatch,
        enabled = !preparing,
        modifier = Modifier.size(40.dp).testTag("hike-send-to-watch").semantics { contentDescription = description },
    ) {
        if (preparing) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        } else {
            Icon(Icons.Default.Watch, contentDescription = null, modifier = Modifier.size(20.dp))
        }
    }
}

/** The pacing the times are based on, as one icon that opens a Hike / Bike choice. */
@Suppress("FunctionNaming")
@Composable
private fun ActivityMenu(
    activity: PhoneActivityProfile,
    pace: String,
    onActivity: (PhoneActivityProfile) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val icon = { profile: PhoneActivityProfile ->
        if (profile == PhoneActivityProfile.BIKE) Icons.AutoMirrored.Filled.DirectionsBike else Icons.Default.Hiking
    }
    val label = { profile: PhoneActivityProfile ->
        if (profile == PhoneActivityProfile.BIKE) R.string.hike_activity_bike else R.string.hike_activity_hike
    }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.size(40.dp).testTag("hike-activity")) {
            Icon(icon(activity), stringResource(label(activity)))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            PhoneActivityProfile.entries.forEach { profile ->
                DropdownMenuItem(
                    text = {
                        val name = stringResource(label(profile))
                        // Only the chosen activity's pace is known; the menu replaces it in the header line.
                        Text(
                            if (profile == activity && pace.isNotEmpty()) {
                                stringResource(R.string.hike_activity_with_pace, name, pace)
                            } else {
                                name
                            },
                        )
                    },
                    leadingIcon = { Icon(icon(profile), null) },
                    trailingIcon = { if (profile == activity) Icon(Icons.Default.Check, null) },
                    onClick = {
                        open = false
                        onActivity(profile)
                    },
                    modifier = Modifier.testTag("hike-activity-${profile.storageValue}"),
                )
            }
        }
    }
}
