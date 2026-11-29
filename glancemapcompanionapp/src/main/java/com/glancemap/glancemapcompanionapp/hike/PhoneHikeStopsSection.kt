package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.PhoneClockFormat
import com.glancemap.glancemapcompanionapp.weather.weatherTemperature
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs

internal class PhoneHikeStopsState(
    val stops: List<PhoneHikeRouteWeatherStop>,
    val zone: ZoneId,
    val metric: Boolean,
    /** Planned time under the graph cursor while inspecting, else null. */
    val inspectedSeconds: Double?,
    /** "Next: …" line while a fresh position is on the route, or a note that it is unavailable. */
    val liveLine: String?,
    /** Arrival shown for a stop; live guidance replaces the planned time. */
    val arrival: (PhoneHikeRouteWeatherStop) -> Instant?,
)

internal enum class PhoneHikeStopAdd { CHECKPOINT, BREAK, CHECKPOINT_ON_MAP }

internal class PhoneHikeStopsActions(
    val onInspect: (Double) -> Unit,
    val onAdd: (PhoneHikeStopAdd) -> Unit,
    val onEdit: (PhoneHikeCheckpoint) -> Unit,
    val onDelete: (String) -> Unit,
    val onReturnToLive: () -> Unit,
    val onShare: () -> Unit,
)

/**
 * The plan as one list: start, checkpoints and breaks in route order, finish. Each row shows the arrival, the
 * distance, a planned stop and the forecast on arrival; tapping it moves the graph cursor there. The header adds
 * a checkpoint or break at the cursor (or on the map), shares the plan, and measures between two stops.
 */
@Suppress("FunctionNaming")
@Composable
internal fun PhoneHikeStopsSection(
    state: PhoneHikeStopsState,
    actions: PhoneHikeStopsActions,
    /** Distance where "at the cursor" adds a stop, so the menu can say where that is and how to move it. */
    cursorDistance: String? = null,
) {
    var comparing by rememberSaveable { mutableStateOf(false) }
    var compared by rememberSaveable { mutableStateOf(emptyList<Double>()) }
    val nearest = state.inspectedSeconds?.let { cursor -> state.stops.minByOrNull { abs(it.seconds - cursor) } }
    Column(Modifier.fillMaxWidth().testTag("hike-stops")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.hike_stops_title),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            if (state.inspectedSeconds != null) {
                HeaderIcon(Icons.Default.MyLocation, R.string.hike_return_live, false, actions.onReturnToLive)
            }
            if (state.stops.size > 2) {
                HeaderIcon(Icons.Default.Straighten, R.string.hike_compare_stops, comparing) {
                    comparing = !comparing
                    compared = emptyList()
                }
            }
            HeaderIcon(Icons.Default.Share, R.string.hike_share_plan, false, actions.onShare)
            AddMenu(cursorDistance, actions)
        }
        state.liveLine?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        if (comparing && compared.size < 2) {
            Text(
                stringResource(R.string.hike_compare_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("hike-stops-measure-hint"),
            )
        }
        if (comparing) LegLine(state.stops.filter { it.meters in compared }.sortedBy { it.meters }, state.metric)
        var number = 0
        state.stops.forEach { stop ->
            if (stop.kind == PhoneHikeStopKind.CHECKPOINT) number++
            HorizontalDivider()
            StopRow(
                stop = stop,
                number = number,
                state = state,
                highlighted = stop === nearest,
                compare =
                    if (comparing) {
                        (stop.meters in compared) to { checked: Boolean ->
                            compared = if (checked) (compared + stop.meters).takeLast(2) else compared - stop.meters
                        }
                    } else {
                        null
                    },
                actions = actions,
            )
        }
    }
}

/** Distance and walking time between the two stops ticked for measuring. */
@Suppress("FunctionNaming")
@Composable
private fun LegLine(
    pair: List<PhoneHikeRouteWeatherStop>,
    metric: Boolean,
) {
    if (pair.size != 2) return
    Text(
        stringResource(
            R.string.hike_checkpoint_leg,
            stopName(pair[0]),
            stopName(pair[1]),
            hikeDistance(pair[1].meters - pair[0].meters, metric),
            hikeDuration(pair[1].seconds - pair[0].seconds),
        ),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.testTag("hike-stops-leg"),
    )
}

@Suppress("FunctionNaming")
@Composable
private fun StopBadge(
    stop: PhoneHikeRouteWeatherStop,
    number: Int,
    compare: Pair<Boolean, (Boolean) -> Unit>?,
) {
    if (compare != null) {
        Checkbox(compare.first, compare.second, Modifier.size(28.dp))
        return
    }
    Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
        when (stop.kind) {
            PhoneHikeStopKind.START -> Icon(Icons.Default.PlayArrow, null, Modifier.size(18.dp))
            PhoneHikeStopKind.FINISH -> Icon(Icons.Default.Flag, null, Modifier.size(18.dp))
            PhoneHikeStopKind.CHECKPOINT ->
                Text(
                    number.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.tertiary,
                )
        }
    }
}

@Suppress("FunctionNaming", "LongParameterList")
@Composable
private fun StopRow(
    stop: PhoneHikeRouteWeatherStop,
    number: Int,
    state: PhoneHikeStopsState,
    highlighted: Boolean,
    compare: Pair<Boolean, (Boolean) -> Unit>?,
    actions: PhoneHikeStopsActions,
) {
    Row(
        Modifier.fillMaxWidth().clickable { actions.onInspect(stop.seconds) }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StopBadge(stop, number, compare)
        Spacer(Modifier.width(6.dp))
        Column(Modifier.weight(1f)) {
            Text(
                stopName(stop),
                style = MaterialTheme.typography.bodyMedium,
                color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOfNotNull(
                    state.arrival(stop)?.atZone(state.zone)?.format(PhoneClockFormat.time),
                    hikeDistance(stop.meters, state.metric),
                    stop.checkpoint?.stopMinutes?.takeIf { it > 0 }?.let {
                        stringResource(R.string.hike_stop_minutes, it)
                    },
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        stop.outlook?.let { outlook ->
            phoneHikeCondition(outlook.weatherCode)?.let {
                Icon(phoneHikeConditionIcon(it), null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
            }
            outlook.temperatureCelsius?.let {
                Text(
                    weatherTemperature(it),
                    Modifier.padding(start = 3.dp),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
        stop.checkpoint?.let { checkpoint ->
            IconButton(onClick = { actions.onEdit(checkpoint) }, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Default.Edit, stringResource(R.string.hike_edit_checkpoint), Modifier.size(18.dp))
            }
            IconButton(onClick = { actions.onDelete(checkpoint.id) }, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Default.Delete, stringResource(R.string.hike_delete_checkpoint), Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun stopName(stop: PhoneHikeRouteWeatherStop): String =
    stop.name ?: stringResource(
        if (stop.kind == PhoneHikeStopKind.START) R.string.hike_stop_start else R.string.hike_stop_finish,
    )

@Suppress("FunctionNaming")
@Composable
private fun HeaderIcon(
    icon: ImageVector,
    description: Int,
    active: Boolean,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, modifier = Modifier.size(38.dp)) {
        Icon(
            icon,
            stringResource(description),
            Modifier.size(20.dp),
            tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Suppress("FunctionNaming")
@Composable
private fun AddMenu(
    cursorDistance: String?,
    actions: PhoneHikeStopsActions,
) {
    var open by remember { mutableStateOf(false) }
    val choose = { action: () -> Unit ->
        open = false
        action()
    }
    Box {
        FilledTonalButton(onClick = { open = true }, modifier = Modifier.testTag("hike-stops-add")) {
            Icon(Icons.Default.Add, null, Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.hike_stops_add))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            // The cursor lives on the profile graph, so the menu says once where it is and how to move it.
            cursorDistance?.let {
                Text(
                    stringResource(R.string.hike_add_cursor_hint, it),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp).testTag("hike-add-cursor-hint"),
                )
                HorizontalDivider()
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.hike_add_checkpoint_here)) },
                leadingIcon = { Icon(Icons.Default.Place, null) },
                onClick = { choose { actions.onAdd(PhoneHikeStopAdd.CHECKPOINT) } },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.hike_add_break_here)) },
                leadingIcon = { Icon(Icons.Default.LocalCafe, null) },
                onClick = { choose { actions.onAdd(PhoneHikeStopAdd.BREAK) } },
                modifier = Modifier.testTag("hike-add-break"),
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.hike_checkpoint_map)) },
                leadingIcon = { Icon(Icons.Default.Map, null) },
                onClick = { choose { actions.onAdd(PhoneHikeStopAdd.CHECKPOINT_ON_MAP) } },
            )
        }
    }
}
