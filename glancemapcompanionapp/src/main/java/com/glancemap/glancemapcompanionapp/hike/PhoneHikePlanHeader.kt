package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Hiking
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.PhoneActivityProfile

internal data class PhoneHikeHeaderInfo(
    val title: String,
    val isToday: Boolean,
    val departureLabel: String?,
    val finishLabel: String,
    val distanceLabel: String,
    val durationLabel: String,
    val activity: PhoneActivityProfile,
    val paceLabel: String,
    val weatherLoaded: Boolean,
    val weatherLoading: Boolean,
)

internal class PhoneHikeHeaderActions(
    val onDeparture: () -> Unit,
    val onArrival: () -> Unit,
    /** Loads route weather; true forces a refresh of saved forecasts. */
    val onWeather: (Boolean) -> Unit,
    val onActivity: (PhoneActivityProfile) -> Unit,
)

/**
 * Route title, departure and arrival (either one can be set; the other follows the walking time),
 * the route-weather button, and the pacing the times are based on.
 */
@Suppress("FunctionNaming")
@Composable
internal fun PhoneHikePlanHeader(
    info: PhoneHikeHeaderInfo,
    actions: PhoneHikeHeaderActions,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        TitleRow(info)
        if (info.departureLabel == null) {
            FilledTonalButton(
                onClick = actions.onDeparture,
                modifier = Modifier.fillMaxWidth().testTag("hike-departure"),
            ) {
                Icon(Icons.Default.Schedule, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.hike_set_departure_cta))
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                TimeChip(
                    info.departureLabel,
                    Icons.Default.PlayArrow,
                    stringResource(R.string.hike_depart_chip, info.departureLabel),
                    "hike-departure",
                    actions.onDeparture,
                )
                TimeChip(
                    info.finishLabel,
                    Icons.Default.Flag,
                    stringResource(R.string.hike_arrive_chip, info.finishLabel),
                    "hike-arrival",
                    actions.onArrival,
                )
                Spacer(Modifier.weight(1f))
                WeatherButton(info, actions.onWeather)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                listOf(info.distanceLabel, info.durationLabel, info.paceLabel).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            ActivityChip(PhoneActivityProfile.HIKE, Icons.Default.Hiking, R.string.hike_activity_hike, info, actions)
            ActivityChip(
                PhoneActivityProfile.BIKE,
                Icons.AutoMirrored.Filled.DirectionsBike,
                R.string.hike_activity_bike,
                info,
                actions,
            )
        }
    }
}

@Suppress("FunctionNaming")
@Composable
private fun TitleRow(info: PhoneHikeHeaderInfo) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            info.title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (info.isToday) {
            Spacer(Modifier.width(8.dp))
            Icon(Icons.Default.Star, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.tertiary)
            Text(
                stringResource(R.string.hike_today_badge),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.tertiary,
                maxLines = 1,
            )
        }
    }
}

@Suppress("FunctionNaming")
@Composable
private fun TimeChip(
    time: String,
    icon: ImageVector,
    description: String,
    tag: String,
    onClick: () -> Unit,
) {
    AssistChip(
        onClick = onClick,
        label = { Text(time) },
        leadingIcon = { Icon(icon, null, Modifier.size(16.dp)) },
        modifier = Modifier.testTag(tag).semantics { contentDescription = description },
    )
}

@Suppress("FunctionNaming")
@Composable
private fun WeatherButton(
    info: PhoneHikeHeaderInfo,
    onWeather: (Boolean) -> Unit,
) {
    when {
        info.weatherLoading ->
            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            }
        info.weatherLoaded ->
            OutlinedIconButton(onClick = { onWeather(true) }, modifier = Modifier.testTag("hike-refresh-weather")) {
                Icon(Icons.Default.Refresh, stringResource(R.string.hike_refresh))
            }
        else ->
            FilledTonalButton(onClick = { onWeather(false) }, modifier = Modifier.testTag("hike-load-weather")) {
                Icon(Icons.Default.Cloud, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.hike_weather_button))
            }
    }
}

@Suppress("FunctionNaming")
@Composable
private fun ActivityChip(
    profile: PhoneActivityProfile,
    icon: ImageVector,
    label: Int,
    info: PhoneHikeHeaderInfo,
    actions: PhoneHikeHeaderActions,
) {
    FilterChip(
        selected = info.activity == profile,
        onClick = { actions.onActivity(profile) },
        label = { Text(stringResource(label)) },
        leadingIcon = { Icon(icon, null, Modifier.size(16.dp)) },
        modifier = Modifier.testTag("hike-activity-${profile.storageValue}"),
    )
}
