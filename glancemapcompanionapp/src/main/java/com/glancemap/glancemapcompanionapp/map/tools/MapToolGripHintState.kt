package com.glancemap.glancemapcompanionapp.map.tools

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier =
                        Modifier
                            .size(GRIP_HINT_ICON_SIZE.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) { MapToolBarGripMark(arrowUp = true) }
                Text(
                    text = stringResource(R.string.map_tool_grip_hint_title),
                    modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                FilledTonalButton(onClick = onDismiss, modifier = Modifier.height(36.dp)) {
                    Text(stringResource(R.string.map_tool_grip_hint_dismiss))
                }
            }
            MapToolGripHintRow(R.string.map_tool_grip_hint_tap_left, R.string.map_tool_grip_hint_tap_left_detail) {
                MapToolBarGripMark(arrowUp = true, dotRows = 2)
            }
            MapToolGripHintRow(R.string.map_tool_grip_hint_tap_right, R.string.map_tool_grip_hint_tap_right_detail) {
                MapToolBarGripMark(arrowUp = false, arrowBelow = true)
            }
            MapToolGripHintRow(R.string.map_tool_grip_hint_drag, R.string.map_tool_grip_hint_drag_detail) {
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

/** One gesture: its grip drawn as on the bar, the gesture in bold and what it does. */
@Composable
private fun MapToolGripHintRow(
    @StringRes gesture: Int,
    @StringRes effect: Int,
    icon: @Composable () -> Unit,
) {
    val gestureText = stringResource(gesture)
    val effectText = stringResource(effect)
    Row(
        modifier = Modifier.semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(GRIP_HINT_ICON_SIZE.dp), contentAlignment = Alignment.Center) { icon() }
        Text(
            text =
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(gestureText) }
                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)) {
                        append(" · ")
                        append(effectText)
                    }
                },
            modifier = Modifier.padding(start = 10.dp),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

private const val GRIP_HINT_ICON_SIZE = 36
