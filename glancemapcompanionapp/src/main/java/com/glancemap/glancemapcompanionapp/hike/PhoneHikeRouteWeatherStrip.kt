package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToInt

private val stripClock: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/**
 * One card per route weather sample, in route order, at its planned arrival. Tapping a card moves the
 * profile cursor there; the card nearest the cursor is outlined.
 */
@Suppress("FunctionNaming")
@Composable
internal fun PhoneHikeRouteWeatherStrip(
    stops: List<PhoneHikeRouteWeatherStop>,
    selectedSeconds: Double,
    zone: ZoneId,
    onSelect: (Double) -> Unit,
) {
    if (stops.isEmpty()) return
    val selected = stops.indices.minBy { abs(stops[it].seconds - selectedSeconds) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            stringResource(R.string.hike_route_weather_title),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LazyRow(
            Modifier.fillMaxWidth().testTag("hike-route-weather"),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            itemsIndexed(stops) { index, stop ->
                StopCard(stop, index == selected, zone) { onSelect(stop.seconds) }
            }
        }
    }
}

@Suppress("FunctionNaming")
@Composable
private fun StopCard(
    stop: PhoneHikeRouteWeatherStop,
    selected: Boolean,
    zone: ZoneId,
    onClick: () -> Unit,
) {
    OutlinedCard(
        onClick = onClick,
        border =
            if (selected) {
                BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
            } else {
                CardDefaults.outlinedCardBorder()
            },
        modifier = Modifier.width(84.dp).testTag("hike-route-weather-stop"),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                stop.name ?: stringResource(stop.kind.stopLabel()),
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                stop.arrival?.atZone(zone)?.format(stripClock) ?: "—",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val outlook = stop.outlook
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    phoneHikeCondition(outlook?.weatherCode)?.let(::phoneHikeConditionIcon) ?: Icons.Default.Cloud,
                    null,
                    Modifier.size(16.dp),
                    tint =
                        if (outlook == null) {
                            MaterialTheme.colorScheme.outline
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    outlook?.temperatureCelsius?.let { "${it.roundToInt()}°" } ?: "—",
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            Text(
                outlook?.precipitationProbabilityPercent?.let {
                    stringResource(R.string.hike_weather_rain_chance, it.roundToInt())
                } ?: " ",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun PhoneHikeStopKind.stopLabel(): Int =
    when (this) {
        PhoneHikeStopKind.START -> R.string.hike_stop_start
        PhoneHikeStopKind.CHECKPOINT -> R.string.hike_checkpoint
        PhoneHikeStopKind.MIDDLE -> R.string.hike_stop_middle
        PhoneHikeStopKind.FINISH -> R.string.hike_stop_finish
    }
