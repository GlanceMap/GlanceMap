package com.glancemap.glancemapcompanionapp.map.guidance

import androidx.annotation.StringRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.hike.other
import com.glancemap.glancemapcompanionapp.hike.phoneActivityIcon
import com.glancemap.glancemapcompanionapp.hike.phoneActivityLabel
import com.glancemap.glancemapcompanionapp.layout.phoneChoiceColors
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapPickedStartState
import com.glancemap.glancemapcompanionapp.map.overlays.PhoneMapStartPointRow
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPopupAction

/**
 * The one row of live-route controls under the stats: start source, Hike | Bike, lock, start over and save.
 * While the next route is found, the start-over arrow spins in place of a status line and the others are off,
 * so the card keeps one height in every state.
 */
@Composable
internal fun LiveRouteActionRow(
    state: PhoneLiveRouteUi,
    startPoint: PhoneMapPickedStartState?,
    saveAction: PhoneMapPopupAction?,
    calculating: Boolean,
) {
    // Picking needs its hint and Cancel; it takes the row until the map is tapped.
    if (startPoint?.picking == true) {
        PhoneMapStartPointRow(startPoint, startPoint.control(gpsAvailable = true))
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        startPoint?.let { LiveRouteStartSource(it) }
        LiveRouteActivityButton(state, enabled = !calculating)
        LiveRouteLockButton(state, enabled = !calculating)
        LiveRouteStartOverButton(
            calculating = calculating,
            onClick = {
                // A fresh route from GPS to the pointer: drop the locked route and any picked start.
                if (state.isLocked) state.toggleLock?.invoke()
                startPoint?.useGps()
            },
        )
        saveAction?.let { action ->
            Button(
                onClick = action.onClick,
                enabled = action.enabled && !calculating,
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier.weight(1f).height(ACTION_HEIGHT),
            ) {
                Text(
                    text = action.label,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** One side of the Point | GPS start switch. */
private data class LiveRouteStartSegment(
    val selected: Boolean,
    @param:StringRes val description: Int,
    val icon: ImageVector,
    val onClick: () -> Unit,
)

/**
 * Point or GPS as the route's start: Point picks a new point on the map, GPS goes back to the fix. Icons only, so
 * Save keeps its words on a 360 dp wide phone.
 */
@Composable
private fun LiveRouteStartSource(startPoint: PhoneMapPickedStartState) {
    val picked = startPoint.point != null
    val segments =
        listOf(
            LiveRouteStartSegment(
                selected = picked,
                description = R.string.map_start_point_pick,
                icon = Icons.Filled.Place,
                onClick = startPoint::startPicking,
            ),
            LiveRouteStartSegment(
                selected = !picked,
                description = R.string.map_start_point_use_gps,
                icon = Icons.Filled.MyLocation,
                onClick = startPoint::useGps,
            ),
        )
    SingleChoiceSegmentedButtonRow(Modifier.size(START_SOURCE_WIDTH, ACTION_HEIGHT)) {
        segments.forEachIndexed { index, segment ->
            val spoken = stringResource(segment.description)
            SegmentedButton(
                selected = segment.selected,
                onClick = segment.onClick,
                shape = SegmentedButtonDefaults.itemShape(index, segments.size),
                colors = phoneChoiceColors(),
                contentPadding = PaddingValues(),
                icon = {},
                modifier = Modifier.semantics { contentDescription = spoken },
            ) {
                Icon(segment.icon, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** Shows whether the route is for a hike or a ride; a tap finds it again for the other. */
@Composable
private fun LiveRouteActivityButton(
    state: PhoneLiveRouteUi,
    enabled: Boolean,
) {
    val onActivity = state.onActivity
    val other = state.activity.other
    OutlinedIconButton(
        onClick = { onActivity?.invoke(other) },
        enabled = enabled && onActivity != null,
        modifier = Modifier.size(ACTION_HEIGHT).testTag("live-route-activity"),
    ) {
        val names = listOf(state.activity, other).map { stringResource(phoneActivityLabel(it)) }
        val description = stringResource(R.string.hike_activity_switch, names.first(), names.last())
        Icon(phoneActivityIcon(state.activity), description, Modifier.size(18.dp))
    }
}

@Composable
private fun LiveRouteLockButton(
    state: PhoneLiveRouteUi,
    enabled: Boolean,
) {
    val toggle = state.toggleLock ?: {}
    val canToggle = enabled && state.toggleLock != null
    if (state.isLocked) {
        FilledTonalIconButton(onClick = toggle, enabled = canToggle, modifier = Modifier.size(ACTION_HEIGHT)) {
            Icon(Icons.Filled.LockOpen, stringResource(R.string.map_live_route_unlock), Modifier.size(18.dp))
        }
    } else {
        OutlinedIconButton(onClick = toggle, enabled = canToggle, modifier = Modifier.size(ACTION_HEIGHT)) {
            Icon(Icons.Filled.Lock, stringResource(R.string.map_live_route_lock), Modifier.size(18.dp))
        }
    }
}

/** Starts over from GPS; while a route is found it spins as the card's loading sign. */
@Composable
private fun LiveRouteStartOverButton(
    calculating: Boolean,
    onClick: () -> Unit,
) {
    val description =
        stringResource(if (calculating) R.string.map_live_route_calculating else R.string.map_live_route_start_over)
    OutlinedIconButton(onClick = onClick, enabled = !calculating, modifier = Modifier.size(ACTION_HEIGHT)) {
        val angle =
            if (calculating) {
                val spin by rememberInfiniteTransition(label = "live-route-spin").animateFloat(
                    initialValue = 0f,
                    targetValue = FULL_TURN_DEGREES,
                    animationSpec = infiniteRepeatable(tween(SPIN_MILLIS, easing = LinearEasing), RepeatMode.Restart),
                    label = "live-route-spin-angle",
                )
                spin
            } else {
                0f
            }
        Icon(
            imageVector = Icons.Filled.Refresh,
            contentDescription = description,
            tint = if (calculating) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(18.dp).rotate(angle),
        )
    }
}

private val ACTION_HEIGHT = 36.dp
private val START_SOURCE_WIDTH = 88.dp
private const val FULL_TURN_DEGREES = 360f
private const val SPIN_MILLIS = 1_000
