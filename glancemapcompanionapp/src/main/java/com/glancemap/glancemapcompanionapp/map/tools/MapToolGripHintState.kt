package com.glancemap.glancemapcompanionapp.map.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapHintHeader
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapHintRow
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettingsPreferences

/** The one-time hint explaining the toolbar resize grip; dismissing it hides it for good. */
@Stable
internal class MapToolGripHintState(
    private val preferences: PhoneMapSettingsPreferences,
) {
    var visible by mutableStateOf(!preferences.toolPanelGripHintSeen())
        private set

    fun dismiss() {
        visible = false
        preferences.markToolPanelGripHintSeen()
    }
}

@Composable
internal fun rememberMapToolGripHint(): MapToolGripHintState {
    val context = LocalContext.current
    return remember(context) { MapToolGripHintState(PhoneMapSettingsPreferences(context.applicationContext)) }
}

/**
 * Sits above the bar a panel is docked to, in the map popup card style: the grip as its icon,
 * then one row each for tapping the start grip, tapping the end grip and dragging either one.
 */
@Composable
internal fun MapToolGripHintCard(onDismiss: () -> Unit) {
    Surface(
        modifier =
            Modifier
                .padding(start = 12.dp, end = 12.dp, bottom = 8.dp)
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .testTag("map-tool-grip-hint"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 6.dp,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PhoneMapHintHeader(R.string.map_tool_grip_hint_title, R.string.map_tool_grip_hint_dismiss, onDismiss) {
                MapToolBarGripMark(arrowUp = true)
            }
            PhoneMapHintRow(R.string.map_tool_grip_hint_tap_left, R.string.map_tool_grip_hint_tap_left_detail) {
                MapToolBarGripMark(arrowUp = true, dotRows = 2)
            }
            PhoneMapHintRow(R.string.map_tool_grip_hint_tap_right, R.string.map_tool_grip_hint_tap_right_detail) {
                MapToolBarGripMark(arrowUp = false, arrowBelow = true)
            }
            PhoneMapHintRow(R.string.map_tool_grip_hint_drag, R.string.map_tool_grip_hint_drag_detail) {
                Icon(
                    imageVector = Icons.Filled.TouchApp,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
