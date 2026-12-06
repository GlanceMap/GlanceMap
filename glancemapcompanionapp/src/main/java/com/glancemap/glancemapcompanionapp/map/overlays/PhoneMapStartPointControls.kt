package com.glancemap.glancemapcompanionapp.map.overlays

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapPickedStartState
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapStartControl

/**
 * One row with the start-point state and its buttons: "Waiting GPS" with Pick point, the picking hint with
 * Cancel, or the picked start with Pick point and Use GPS. Live routing and live distance share it.
 */
@Composable
internal fun PhoneMapStartPointRow(
    state: PhoneMapPickedStartState,
    control: PhoneMapStartControl,
    modifier: Modifier = Modifier,
) {
    if (control == PhoneMapStartControl.NONE) return
    val message =
        when (control) {
            PhoneMapStartControl.PICK -> R.string.map_live_route_waiting_for_gps
            PhoneMapStartControl.PICKING -> R.string.map_start_point_picking
            else -> R.string.map_start_point_picked
        }
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(message),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        when (control) {
            PhoneMapStartControl.PICKING ->
                TextButton(onClick = state::cancelPicking) { Text(stringResource(R.string.map_start_point_cancel)) }
            PhoneMapStartControl.PICKED -> {
                TextButton(onClick = state::startPicking) { Text(stringResource(R.string.map_start_point_pick)) }
                TextButton(onClick = state::useGps) { Text(stringResource(R.string.map_start_point_use_gps)) }
            }
            else -> TextButton(onClick = state::startPicking) { Text(stringResource(R.string.map_start_point_pick)) }
        }
    }
}

/** The start-point row as a floating pill, for the live-distance chips. */
@Composable
internal fun PhoneMapStartPointPill(
    state: PhoneMapPickedStartState,
    control: PhoneMapStartControl,
) {
    if (control == PhoneMapStartControl.NONE) return
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 4.dp,
    ) {
        PhoneMapStartPointRow(state, control, Modifier.padding(start = 12.dp, end = 4.dp))
    }
}
