package com.glancemap.glancemapcompanionapp.map

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R

/**
 * Explains the two-finger measure gesture each time Measure is turned on, until the first
 * measurement is placed or the hint is dismissed. Cancel turns Measure off again.
 */
@Composable
internal fun BoxScope.phoneMapMeasureHint(
    enabled: Boolean,
    hasMeasurement: Boolean,
    onTurnOff: () -> Unit,
) {
    // Keyed on enabled, so turning Measure off and on again shows the hint again.
    var dismissed by rememberSaveable(enabled) { mutableStateOf(false) }
    LaunchedEffect(hasMeasurement) {
        if (hasMeasurement) dismissed = true
    }
    if (!enabled || dismissed || hasMeasurement) return
    PhoneMapPromptCard(
        title = stringResource(R.string.map_measure_hint_title),
        hint = stringResource(R.string.map_measure_hint),
        onCancel = onTurnOff,
        primaryAction =
            PhoneMapPopupAction(
                label = stringResource(R.string.map_measure_hint_got_it),
                onClick = { dismissed = true },
            ),
        icon = Icons.Filled.Straighten,
        compactTop = true,
    )
}
