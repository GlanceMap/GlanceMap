package com.glancemap.glancemapcompanionapp.map.measure

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.layers.rememberPhoneLayerPreferences
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPopupDialog

/** Reads and saves "hint seen" in the Layers preferences, so the map screen needs no new state for it. */
@Composable
internal fun PhoneMapMeasureHint(
    enabled: Boolean,
    hasMeasurement: Boolean,
    onTurnOff: () -> Unit,
) {
    val preferences = rememberPhoneLayerPreferences()
    PhoneMapMeasureHint(
        enabled = enabled,
        hasMeasurement = hasMeasurement,
        hintSeen = preferences.state.measureHintSeen,
        onHintSeen = preferences::markMeasureHintSeen,
        onTurnOff = onTurnOff,
    )
}

/**
 * Explains the two-finger measure gesture the first time Measure is turned on, in the standard
 * full-screen map popup. Got it, Cancel, close or placing the first measurement marks it seen for
 * good; Cancel and close also turn Measure off again.
 */
@Composable
internal fun PhoneMapMeasureHint(
    enabled: Boolean,
    hasMeasurement: Boolean,
    hintSeen: Boolean,
    onHintSeen: () -> Unit,
    onTurnOff: () -> Unit,
) {
    LaunchedEffect(enabled, hasMeasurement, hintSeen) {
        if (enabled && hasMeasurement && !hintSeen) onHintSeen()
    }
    if (!enabled || hintSeen || hasMeasurement) return
    val cancel = {
        onHintSeen()
        onTurnOff()
    }
    PhoneMapPopupDialog(
        title = stringResource(R.string.map_measure_hint_title),
        onDismiss = cancel,
        text = { Text(stringResource(R.string.map_measure_hint)) },
        confirmButton = {
            TextButton(onClick = onHintSeen) {
                Text(stringResource(R.string.map_measure_hint_got_it))
            }
        },
        dismissButton = {
            TextButton(onClick = cancel) {
                Text(stringResource(R.string.common_action_cancel))
            }
        },
    )
}
