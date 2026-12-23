package com.glancemap.glancemapcompanionapp.map.measure

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.layers.rememberPhoneLayerPreferences
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapCardStyle
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapFloatingCard
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapHintHeader
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapHintRow
import com.glancemap.glancemapcompanionapp.map.popups.phoneMapResultCardPlacement

/** Reads and saves "hint seen" in the Layers preferences, so the map screen needs no new state for it. */
@Composable
internal fun BoxScope.PhoneMapMeasureHint(
    enabled: Boolean,
    hasMeasurement: Boolean,
) {
    val preferences = rememberPhoneLayerPreferences()
    PhoneMapMeasureHint(
        enabled = enabled,
        hasMeasurement = hasMeasurement,
        hintSeen = preferences.state.measureHintSeen,
        onHintSeen = preferences::markMeasureHintSeen,
    )
}

/**
 * Explains the measure gestures the first time Measure is turned on, in a card below the top map controls. The
 * map stays usable, so the gesture can be tried right away. Got it or the first measurement marks it seen for good.
 */
@Composable
internal fun BoxScope.PhoneMapMeasureHint(
    enabled: Boolean,
    hasMeasurement: Boolean,
    hintSeen: Boolean,
    onHintSeen: () -> Unit,
) {
    LaunchedEffect(enabled, hasMeasurement, hintSeen) {
        if (enabled && hasMeasurement && !hintSeen) onHintSeen()
    }
    if (!enabled || hintSeen || hasMeasurement) return
    PhoneMapFloatingCard(
        alignment = Alignment.TopCenter,
        modifier = Modifier.phoneMapResultCardPlacement().testTag("map-measure-hint"),
        style = PhoneMapCardStyle(verticalSpacing = 8, contentPadding = 12),
    ) {
        PhoneMapHintHeader(R.string.map_measure_hint_title, R.string.map_measure_hint_got_it, onHintSeen) {
            Icon(
                Icons.Filled.Straighten,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        PhoneMapHintRow(R.string.map_measure_hint_hold, R.string.map_measure_hint_hold_detail) {
            MeasureHintRowIcon(Icons.Filled.TouchApp)
        }
        PhoneMapHintRow(R.string.map_measure_hint_drag, R.string.map_measure_hint_drag_detail) {
            MeasureHintRowIcon(Icons.Filled.OpenWith)
        }
        PhoneMapHintRow(R.string.map_measure_hint_card, R.string.map_measure_hint_card_detail) {
            MeasureHintRowIcon(Icons.Filled.KeyboardArrowDown)
        }
    }
}

@Composable
private fun MeasureHintRowIcon(icon: ImageVector) {
    Icon(
        icon,
        contentDescription = null,
        modifier = Modifier.size(20.dp),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
