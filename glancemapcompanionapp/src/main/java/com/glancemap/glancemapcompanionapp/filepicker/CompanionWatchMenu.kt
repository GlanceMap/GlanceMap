package com.glancemap.glancemapcompanionapp.filepicker

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material.icons.filled.WatchOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.livehike.WatchRecStatus
import com.glancemap.glancemapcompanionapp.livehike.liveStatusText
import com.glancemap.glancemapcompanionapp.livehike.rememberWatchRecStatus
import com.glancemap.glancemapcompanionapp.livehike.toLiveTimeText
import com.glancemap.glancemapcompanionapp.map.recording.formatRecordingDistance
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettingsPreferences
import com.glancemap.shared.transfer.ActiveHikeSnapshot

/** The Android robot's official colour; the robot is credited in licenses/DATA_AND_ASSET_ATTRIBUTION.md. */
private val androidGreen = Color(0xFF34A853)

/**
 * Watch card: the on/off switch, then its two screens while a watch is in use. The switch names Wear OS, so that
 * owners of other watches do not expect theirs to work.
 */
@Composable
internal fun CompanionWatchMenu(
    state: CompanionMenuState,
    actions: CompanionMenuActions,
) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp)
                .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                .padding(vertical = 2.dp),
    ) {
        CompanionDrawerRow(
            label = stringResource(R.string.map_navigation_watch),
            icon = if (state.watchEnabled) Icons.Filled.Watch else Icons.Filled.WatchOff,
            supportingText =
                DrawerSupportingText(stringResource(R.string.menu_watch_wear_os), Icons.Filled.Android, androidGreen),
            action = DrawerRowAction.Toggle(state.watchEnabled, actions.onWatchEnabledChanged),
            modifier = Modifier.testTag("menu_watch_enabled"),
        )
        if (state.watchEnabled) {
            CompanionDrawerRow(
                label = stringResource(R.string.transfer_title_send_to_watch),
                icon = Icons.Filled.Upload,
                action =
                    DrawerRowAction.Navigate(state.activeArea == CompanionHomeArea.SEND_TO_WATCH) {
                        actions.onNavigate(CompanionHomeArea.SEND_TO_WATCH)
                    },
            )
            WatchRecRow(state, actions)
        } else {
            Text(
                text = stringResource(R.string.menu_watch_off_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 44.dp, end = 10.dp, bottom = 8.dp),
            )
        }
    }
}

/** Opens the Live Watch screen and shows what the watch last reported. */
@Composable
private fun WatchRecRow(
    state: CompanionMenuState,
    actions: CompanionMenuActions,
) {
    val snapshot = state.watchSnapshot
    val status = rememberWatchRecStatus(snapshot)
    CompanionDrawerRow(
        label = stringResource(R.string.menu_live_hike),
        icon = Icons.Filled.RadioButtonChecked,
        iconTint = MaterialTheme.colorScheme.error.takeIf { status == WatchRecStatus.RECORDING },
        supportingText = snapshot?.menuStatusText(status)?.let { DrawerSupportingText(it) },
        action =
            DrawerRowAction.Navigate(state.activeArea == CompanionHomeArea.LIVE_HIKE) {
                actions.onNavigate(CompanionHomeArea.LIVE_HIKE)
            },
    )
}

@Composable
private fun ActiveHikeSnapshot.menuStatusText(status: WatchRecStatus): String? {
    val context = LocalContext.current
    val isMetric = remember(this) { PhoneGeneralSettingsPreferences(context).load().isMetric }
    return when (status) {
        WatchRecStatus.NONE -> null
        WatchRecStatus.STALE ->
            stringResource(R.string.live_hike_watch_update_value, recordedAtEpochMillis.toLiveTimeText())
        WatchRecStatus.RECORDING ->
            listOfNotNull(
                liveStatusText(),
                distanceFromStartMeters?.let { formatRecordingDistance(context, it, isMetric) },
            ).joinToString(" · ")
        WatchRecStatus.ACTIVE -> liveStatusText()
    }
}
