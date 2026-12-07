package com.glancemap.glancemapcompanionapp.map.measure

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.layers.rememberPhoneLayerPreferences
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPopupAction
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPromptCard
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPromptPosition
import com.glancemap.glancemapcompanionapp.map.tools.icon

/** Reads and saves "hint seen" in the Layers preferences, so the map screen needs no new state for it. */
@Composable
internal fun BoxScope.PhoneMapMeasureHint(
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
 * Explains the two-finger measure gesture the first time Measure is turned on. Got it, Cancel or
 * placing the first measurement marks it seen for good; Cancel also turns Measure off again.
 */
@Composable
internal fun BoxScope.PhoneMapMeasureHint(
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
    PhoneMapPromptCard(
        title = stringResource(R.string.map_measure_hint_title),
        hint = stringResource(R.string.map_measure_hint),
        onCancel = {
            onHintSeen()
            onTurnOff()
        },
        primaryAction =
            PhoneMapPopupAction(
                label = stringResource(R.string.map_measure_hint_got_it),
                onClick = onHintSeen,
            ),
        icon = Icons.Filled.Straighten,
        position = PhoneMapPromptPosition.TOP_COMPACT,
    )
}
