package com.glancemap.glancemapcompanionapp.map.tools

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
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
 * Sits above the bar a panel is docked to, in the map popup card style. No title row: tapping the start grip and
 * the end grip share one row, each on its grip's side; dragging either one is centred under them, then Got it.
 * The title stays as the card's spoken name.
 */
@Composable
internal fun MapToolGripHintCard(onDismiss: () -> Unit) {
    val title = stringResource(R.string.map_tool_grip_hint_title)
    Surface(
        modifier =
            Modifier
                .padding(start = 12.dp, end = 12.dp, bottom = 8.dp)
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .testTag("map-tool-grip-hint")
                .semantics { paneTitle = title },
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 6.dp,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
                GripTap(
                    R.string.map_tool_grip_hint_tap_left,
                    R.string.map_tool_grip_hint_tap_left_detail,
                    atEnd = false,
                    modifier = Modifier.weight(1f),
                ) { MapToolBarGripMark(arrowUp = true, dotRows = 2) }
                VerticalDivider(Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                GripTap(
                    R.string.map_tool_grip_hint_tap_right,
                    R.string.map_tool_grip_hint_tap_right_detail,
                    atEnd = true,
                    modifier = Modifier.weight(1f),
                ) { MapToolBarGripMark(arrowUp = false, arrowBelow = true) }
            }
            HorizontalDivider()
            PhoneMapHintRow(R.string.map_tool_grip_hint_drag, R.string.map_tool_grip_hint_drag_detail) {
                Icon(
                    imageVector = Icons.Filled.TouchApp,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FilledTonalButton(onClick = onDismiss, modifier = Modifier.height(36.dp)) {
                Text(stringResource(R.string.map_tool_grip_hint_dismiss))
            }
        }
    }
}

/** One grip's tap, on that grip's side of the card: the grip, the gesture in bold, and what it does under it. */
@Composable
private fun GripTap(
    @StringRes gesture: Int,
    @StringRes effect: Int,
    atEnd: Boolean,
    modifier: Modifier,
    grip: @Composable () -> Unit,
) {
    val align = if (atEnd) TextAlign.End else TextAlign.Start
    Row(
        modifier = modifier.semantics(mergeDescendants = true) {},
        horizontalArrangement = if (atEnd) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!atEnd) grip()
        Column(Modifier.padding(horizontal = 8.dp).weight(1f, fill = false)) {
            Text(
                stringResource(gesture),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                textAlign = align,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                stringResource(effect),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = align,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (atEnd) grip()
    }
}
