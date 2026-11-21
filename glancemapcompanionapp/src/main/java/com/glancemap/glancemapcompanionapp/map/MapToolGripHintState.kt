package com.glancemap.glancemapcompanionapp.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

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

/** Sits above the bar, next to the start grip it explains. */
@Composable
internal fun mapToolGripHintCard(onDismiss: () -> Unit) {
    Surface(
        modifier =
            Modifier
                .padding(start = 8.dp, end = 8.dp, bottom = 8.dp)
                .widthIn(max = 300.dp)
                .testTag("map-tool-grip-hint"),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
    ) {
        Column(
            modifier = Modifier.padding(start = 16.dp, top = 12.dp, end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.map_tool_grip_hint),
                modifier = Modifier.padding(end = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                Text(
                    text = stringResource(R.string.map_tool_grip_hint_dismiss),
                    color = MaterialTheme.colorScheme.inversePrimary,
                )
            }
        }
    }
}
