package com.glancemap.glancemapcompanionapp.filepicker

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material.icons.filled.WatchOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.activehike.WatchRecStatus
import com.glancemap.glancemapcompanionapp.activehike.liveStatusText
import com.glancemap.glancemapcompanionapp.activehike.rememberWatchRecStatus
import com.glancemap.glancemapcompanionapp.activehike.toLiveTimeText
import com.glancemap.glancemapcompanionapp.map.PhoneGeneralSettingsPreferences
import com.glancemap.glancemapcompanionapp.map.formatRecordingDistance
import com.glancemap.shared.transfer.ActiveHikeSnapshot

/** Watch card: the on/off switch, then its two screens while a watch is in use. */
@Composable
internal fun companionWatchMenu(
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
        companionDrawerRow(
            label = stringResource(R.string.map_navigation_watch),
            icon = if (state.watchEnabled) Icons.Filled.Watch else Icons.Filled.WatchOff,
            action = DrawerRowAction.Toggle(state.watchEnabled, actions.onWatchEnabledChanged),
            modifier = Modifier.testTag("menu_watch_enabled"),
        )
        if (state.watchEnabled) {
            companionDrawerRow(
                label = stringResource(R.string.transfer_title_send_to_watch),
                icon = Icons.Filled.Upload,
                compact = true,
                showChevron = true,
                action =
                    DrawerRowAction.Navigate(state.activeArea == CompanionHomeArea.SEND_TO_WATCH) {
                        actions.onNavigate(CompanionHomeArea.SEND_TO_WATCH)
                    },
            )
            watchRecRow(state, actions)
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

/** Opens the Watch REC screen and shows what the watch last reported. */
@Composable
private fun watchRecRow(
    state: CompanionMenuState,
    actions: CompanionMenuActions,
) {
    val snapshot = state.watchSnapshot
    val status = rememberWatchRecStatus(snapshot)
    companionDrawerRow(
        label = stringResource(R.string.menu_live_hike),
        icon = Icons.Filled.RadioButtonChecked,
        iconTint = MaterialTheme.colorScheme.error.takeIf { status == WatchRecStatus.RECORDING },
        compact = true,
        supportingText = snapshot?.menuStatusText(status),
        showChevron = true,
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
