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
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

internal data class PhoneHikeHeaderInfo(
    val departureLabel: String?,
    val finishLabel: String,
    /** Walking time shown between departure and arrival. */
    val durationLabel: String,
    val weatherLoaded: Boolean,
    val weatherLoading: Boolean,
    /** When the loaded forecasts were fetched, as a clock time under the weather icon. */
    val weatherUpdatedLabel: String? = null,
    /** True when an older saved forecast is shown because a fresh one could not be loaded. */
    val weatherStale: Boolean = false,
    /** Route title for the navigation icon's description, and whether that icon shows. */
    val routeTitle: String = "",
    val start: PhoneHikeStartState = PhoneHikeStartState.HIDDEN,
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

internal class PhoneHikeHeaderActions(
    val onDeparture: () -> Unit,
    val onArrival: () -> Unit,
    /** Loads route weather; true forces a refresh of saved forecasts. */
    val onWeather: (Boolean) -> Unit,
    val onStart: () -> Unit = {},
)

/**
 * One row: departure, walking time and arrival (either time can be set; the other follows), then the route-weather
 * button, the phone-navigation icon and the activity's three-dot [menu]. The tab above already names the route; the
 * route numbers sit under the profile and Send to Watch at the bottom, so the half-open panel reaches the graph.
 */
@Composable
internal fun PhoneHikePlanHeader(
    info: PhoneHikeHeaderInfo,
    actions: PhoneHikeHeaderActions,
    menu: @Composable () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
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
        WeatherButton(info, actions.onWeather)
        StartButton(info, actions.onStart)
        menu()
    }
}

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
