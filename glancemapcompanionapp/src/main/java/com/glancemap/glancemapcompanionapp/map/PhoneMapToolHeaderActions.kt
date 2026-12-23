package com.glancemap.glancemapcompanionapp.map

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Hiking
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.livetracking.LiveTrackingRecordingButton
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapFullscreenHeaderButton
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingPauseSource
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingSessionStore
import com.glancemap.glancemapcompanionapp.map.recording.phoneRecordingActiveColor
import com.glancemap.glancemapcompanionapp.map.recording.phoneRecordingChipStatus
import com.glancemap.glancemapcompanionapp.map.recording.phoneRecordingPausedColor
import com.glancemap.glancemapcompanionapp.map.recording.phoneRecordingPausedContentColor
import com.glancemap.glancemapcompanionapp.map.recording.phoneRecordingStopAction
import com.glancemap.glancemapcompanionapp.map.recording.rememberPhoneRecordingProfileSwitch
import com.glancemap.glancemapcompanionapp.map.recording.rememberPhoneRecordingStartAction
import com.glancemap.glancemapcompanionapp.map.recording.requestPhoneRecordingPauseOrResume
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.MapToolContentMode
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsPanelState
import com.glancemap.trailcore.recording.RecordingSessionLifecycleState
import com.glancemap.trailcore.recording.RecordingSessionPhase

internal data class PhoneMapToolHeaderActions(
    val onGeneralSettingsChanged: (PhoneGeneralSettings) -> Unit,
    val hikeHeaderAction: @Composable () -> Unit,
    val libraryHeaderContent: @Composable () -> Unit,
    /** Opens the legend inside the Layers panel. */
    val onMapLegend: () -> Unit,
    val onRouteToolSettings: () -> Unit,
    /** Enters full screen from the Layers header. */
    val onEnterFullscreen: () -> Unit = {},
    val onOpenLiveTracking: () -> Unit = {},
)

@Composable
internal fun PhoneMapToolHeader(
    tool: MapTool,
    state: MapToolsPanelState,
    contentMode: MapToolContentMode,
    actions: PhoneMapToolHeaderActions,
) {
    when (tool) {
        MapTool.REC ->
            PhoneRecordingHeaderActions(
                state.general.settings,
                actions.onGeneralSettingsChanged,
                actions.onOpenLiveTracking,
            )

        MapTool.HIKE -> actions.hikeHeaderAction()
        MapTool.LIBRARY -> {
            if (contentMode == MapToolContentMode.MAIN) actions.libraryHeaderContent()
        }

        MapTool.LAYER ->
            // Only on the Layers list, not on its settings or legend pages. Full screen sits left of Legend.
            if (contentMode == MapToolContentMode.MAIN) {
                PhoneMapFullscreenHeaderButton(onEnter = actions.onEnterFullscreen)
                PhoneMapLegendHeader(actions.onMapLegend)
            }

        MapTool.GPX_TOOLS ->
            IconButton(onClick = actions.onRouteToolSettings) {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = stringResource(R.string.map_tool_action_settings_content_description),
                )
            }

        else -> Unit
    }
}

@Composable
private fun PhoneMapLegendHeader(onMapLegend: () -> Unit) {
    IconButton(onClick = onMapLegend) {
        Icon(
            painter = painterResource(R.drawable.ic_map_legend),
            contentDescription = stringResource(R.string.map_legend_title),
        )
    }
}

/**
 * The REC header: a status chip, live tracking, then the activity (changeable before a recording starts), start or
 * pause, and stop. The gear after these is the scaffold's, opening General settings > REC settings.
 */
@Composable
internal fun PhoneRecordingHeaderActions(
    settings: PhoneGeneralSettings,
    onSettingsChanged: (PhoneGeneralSettings) -> Unit,
    onOpenLiveTracking: () -> Unit = {},
) {
    val context = LocalContext.current
    val recording by PhoneRecordingSessionStore.state.collectAsStateWithLifecycle()
    val switchProfile = rememberPhoneRecordingProfileSwitch({ settings }, onSettingsChanged)
    val start =
        rememberPhoneRecordingStartAction { granted ->
            if (!granted) Toast.makeText(context, R.string.phone_rec_status_permission, Toast.LENGTH_LONG).show()
        }
    val stop = phoneRecordingStopAction(recording)
    val active = recording.session.isActive
    val paused = recording.session.phase == RecordingSessionPhase.PAUSED
    val busy = recording.session.phase == RecordingSessionPhase.SAVING
    val profile = if (active) recording.activityProfile else settings.activityProfile
    val hiking = profile == PhoneActivityProfile.HIKE
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // On a narrow phone the status needs the room more than an activity that can no longer change.
        val iconOnlyActivity = active && maxWidth < 320.dp
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { PhoneRecordingStatusChip(recording.session) }
            LiveTrackingRecordingButton(recording = active, onOpenLiveTracking = onOpenLiveTracking)
            PhoneRecordingActivityChip(hiking = hiking, enabled = !active, iconOnly = iconOnlyActivity) {
                switchProfile(if (hiking) PhoneActivityProfile.BIKE else PhoneActivityProfile.HIKE)
            }
            PhoneRecordingStartPauseButton(active = active, paused = paused, enabled = !busy) {
                if (active) {
                    requestPhoneRecordingPauseOrResume(context, paused, PhoneRecordingPauseSource.BUTTON)
                } else {
                    start()
                }
            }
            IconButton(enabled = active && !busy, onClick = stop) {
                Icon(Icons.Filled.Stop, contentDescription = stringResource(R.string.phone_rec_stop))
            }
        }
    }
}

@Composable
private fun PhoneRecordingStartPauseButton(
    active: Boolean,
    paused: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val label =
        when {
            !active -> R.string.phone_rec_start
            paused -> R.string.phone_rec_resume
            else -> R.string.phone_rec_pause
        }
    IconButton(enabled = enabled, onClick = onClick) {
        Icon(
            imageVector = if (active && !paused) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            contentDescription = stringResource(label),
        )
    }
}

/** Hike or bike; it switches before a recording starts and only shows the activity during one. */
@Composable
private fun PhoneRecordingActivityChip(
    hiking: Boolean,
    enabled: Boolean,
    iconOnly: Boolean,
    onToggle: () -> Unit,
) {
    val label =
        stringResource(
            if (hiking) R.string.map_tools_settings_activity_hike else R.string.map_tools_settings_activity_bike,
        )
    AssistChip(
        onClick = onToggle,
        enabled = enabled,
        label = { if (!iconOnly) Text(label, maxLines = 1) },
        leadingIcon = {
            Icon(
                imageVector = if (hiking) Icons.Filled.Hiking else Icons.AutoMirrored.Filled.DirectionsBike,
                contentDescription = label.takeIf { iconOnly },
                modifier = Modifier.size(AssistChipDefaults.IconSize),
            )
        },
        modifier = Modifier.testTag("recording-activity"),
    )
}

/** "REC" before a recording, a red "● REC" while recording, and a yellow paused or auto-paused chip. */
@Composable
private fun PhoneRecordingStatusChip(session: RecordingSessionLifecycleState) {
    val title = stringResource(R.string.map_tool_rec_title)
    if (session.phase != RecordingSessionPhase.RECORDING && session.phase != RecordingSessionPhase.PAUSED) {
        Text(title, maxLines = 1)
        return
    }
    val paused = session.phase == RecordingSessionPhase.PAUSED
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (paused) phoneRecordingPausedColor else phoneRecordingActiveColor,
        contentColor = if (paused) phoneRecordingPausedContentColor else Color.White,
        modifier = Modifier.testTag("recording-status-chip"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = if (paused) Icons.Filled.Pause else Icons.Filled.FiberManualRecord,
                contentDescription = null,
                modifier = Modifier.size(if (paused) 14.dp else 10.dp),
            )
            Text(
                text = if (paused) stringResource(phoneRecordingChipStatus(session)) else title,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
