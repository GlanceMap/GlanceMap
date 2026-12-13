package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

internal data class PhoneHikeHeaderInfo(
    val departureLabel: String?,
    val finishLabel: String,
    /** Days after the departure's day that the arrival falls on, shown as a superscript "+1". */
    val finishDayOffset: Int = 0,
    /** Walking time shown between departure and arrival. */
    val durationLabel: String,
    val weatherLoaded: Boolean,
    val weatherLoading: Boolean,
    /** Weather is for a planned day and time, so with no departure set the cloud opens the departure picker. */
    val hasDeparture: Boolean = true,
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
    /** On a trip day: back to the Trip tab with all its days; null elsewhere. */
    val onAllDays: (() -> Unit)? = null,
)

/** The navigation icon's and the Hike / Bike switch's widths, which the cursor card's Add button matches. */
internal val PHONE_HIKE_START_WIDTH = 40.dp
internal val PHONE_HIKE_SWITCH_WIDTH = 44.dp
private val HEADER_SPACING = 2.dp

/** Add is as wide as the navigation icon and the Hike / Bike switch together, so the two rows line up. */
internal fun phoneHikeAddWidth(start: PhoneHikeStartState) =
    if (start == PhoneHikeStartState.READY || start == PhoneHikeStartState.STARTING) {
        PHONE_HIKE_START_WIDTH + HEADER_SPACING + PHONE_HIKE_SWITCH_WIDTH
    } else {
        PHONE_HIKE_SWITCH_WIDTH
    }

/**
 * One row: departure, walking time and arrival (either time can be set; the other follows) taking the width left,
 * then the phone-navigation icon and the Hike / Bike switch [menu]. The weather refresh sits in the cursor card below.
 * A trip day has the same row with a back arrow to its trip in front. The tab above already names the route or the
 * day; the route numbers sit under the
 * profile and Send to Watch at the bottom, so the half-open panel reaches the graph.
 */
@Composable
internal fun PhoneHikePlanHeader(
    info: PhoneHikeHeaderInfo,
    actions: PhoneHikeHeaderActions,
    menu: @Composable () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(HEADER_SPACING), verticalAlignment = Alignment.CenterVertically) {
        actions.onAllDays?.let { AllDaysButton(it) }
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
            // The span takes what the buttons leave, so a long date never pushes them off the row.
            Box(Modifier.weight(1f)) {
                PhoneHikeTimeSpan(
                    PhoneHikeTimeSpanLabels(
                        info.departureLabel,
                        info.durationLabel,
                        info.finishLabel,
                        info.finishDayOffset,
                    ),
                    onDeparture = actions.onDeparture,
                    onArrival = actions.onArrival,
                )
            }
        }
        StartButton(info, actions.onStart)
        menu()
    }
}

/** Back to the trip with all its days; it reopens the Trip tab even after the hiker closed it. */
@Composable
private fun AllDaysButton(onAllDays: () -> Unit) {
    IconButton(
        onClick = onAllDays,
        modifier = Modifier.size(width = 32.dp, height = 48.dp).testTag("hike-trip-back"),
    ) {
        Icon(
            Icons.AutoMirrored.Filled.ArrowBack,
            stringResource(R.string.hike_trip_all_days),
            Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
    }
}

/**
 * The weather refresh at the cursor card's right: ⟳ with the forecast's age under it ("22:42" or "Sat 22:42"), as wide
 * as that label needs so it is never cropped. Loading shows a spinner; with no forecast yet it loads one, or with no
 * departure set opens the departure picker, since weather is for a planned day and time.
 */
@Composable
internal fun PhoneHikeWeatherRefresh(
    info: PhoneHikeHeaderInfo,
    onWeather: (Boolean) -> Unit,
    onDeparture: () -> Unit,
) {
    val loaded = info.weatherLoaded
    val description =
        stringResource(
            when {
                loaded -> R.string.hike_refresh_weather
                info.hasDeparture -> R.string.hike_load_weather
                else -> R.string.hike_set_departure_weather
            },
        )
    val tag = if (loaded) "hike-refresh-weather" else "hike-load-weather"
    Column(
        Modifier
            .heightIn(min = 48.dp)
            .widthIn(min = 40.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = !info.weatherLoading, role = Role.Button) {
                when {
                    loaded -> onWeather(true)
                    info.hasDeparture -> onWeather(false)
                    else -> onDeparture()
                }
            }.padding(horizontal = 4.dp)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (info.weatherLoading) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
        } else {
            Icon(
                Icons.Default.Refresh,
                description,
                Modifier.size(20.dp),
                tint =
                    if (loaded || info.hasDeparture) LocalContentColor.current else MaterialTheme.colorScheme.outline,
            )
        }
        if (loaded) info.weatherUpdatedLabel?.let { WeatherUpdatedLabel(it, info.weatherStale) }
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
        modifier =
            Modifier
                .size(PHONE_HIKE_START_WIDTH)
                .testTag("hike-start-guidance")
                .semantics { contentDescription = description },
    ) {
        if (starting) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        } else {
            Icon(Icons.Default.Navigation, contentDescription = null, modifier = Modifier.size(20.dp))
        }
    }
}
