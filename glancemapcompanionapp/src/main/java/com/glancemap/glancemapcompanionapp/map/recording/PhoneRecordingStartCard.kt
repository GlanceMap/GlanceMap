package com.glancemap.glancemapcompanionapp.map.recording

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapCardHeader
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapCardStyle
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapFloatingCard
import com.glancemap.glancemapcompanionapp.map.popups.phoneMapResultCardPlacement
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings

/**
 * Record from the New menu: a card under the top controls with the activity (Hike or Bike), Settings, which opens
 * General settings > REC settings like the REC header's gear, and Start. Start and × close it; it stays open above
 * REC settings, so a recording can start from it, and Back from there returns to it.
 */
@Composable
internal fun BoxScope.PhoneRecordingStartCard(
    inputs: PhoneRecordingStartCardInputs,
    onOpenSettings: () -> Unit,
) {
    val recording by PhoneRecordingSessionStore.state.collectAsStateWithLifecycle()
    // A recording started some other way (the REC panel, the watch) makes the card pointless.
    if (!inputs.isOpen() || recording.session.isActive) return
    val context = LocalContext.current
    val start =
        rememberPhoneRecordingStartAction { granted ->
            if (!granted) Toast.makeText(context, R.string.phone_rec_status_permission, Toast.LENGTH_LONG).show()
        }
    val switchProfile = rememberPhoneRecordingProfileSwitch(inputs.settings, inputs.onSettingsChanged)
    val profile = inputs.settings().activityProfile
    PhoneMapFloatingCard(
        alignment = Alignment.TopCenter,
        modifier = Modifier.phoneMapResultCardPlacement().testTag("recording-start-card"),
        style = PhoneMapCardStyle(verticalSpacing = 10, contentPadding = 12),
    ) {
        PhoneMapCardHeader(
            icon = Icons.Filled.FiberManualRecord,
            title = stringResource(R.string.phone_rec_start_card_title),
            subtitle = null,
            onDismiss = inputs.onDismiss,
            compact = true,
        )
        RecordingProfileSwitch(profile, switchProfile)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(
                onClick = onOpenSettings,
                modifier = Modifier.height(44.dp).testTag("recording-start-settings"),
            ) {
                Icon(Icons.Filled.Settings, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.map_tool_settings_title))
            }
            Button(
                onClick = {
                    inputs.onDismiss()
                    start()
                },
                colors =
                    ButtonDefaults.buttonColors(containerColor = phoneRecordingActiveColor, contentColor = Color.White),
                modifier = Modifier.weight(1f).height(44.dp).testTag("recording-start-button"),
            ) {
                Icon(Icons.Filled.FiberManualRecord, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.phone_rec_start))
            }
        }
    }
}

@Composable
private fun RecordingProfileSwitch(
    profile: PhoneActivityProfile,
    switchProfile: (PhoneActivityProfile) -> Unit,
) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        PhoneActivityProfile.entries.forEachIndexed { index, option ->
            val hike = option == PhoneActivityProfile.HIKE
            SegmentedButton(
                selected = option == profile,
                onClick = { if (option != profile) switchProfile(option) },
                shape = SegmentedButtonDefaults.itemShape(index, PhoneActivityProfile.entries.size),
                icon = {
                    Icon(if (hike) WALK_ICON else BIKE_ICON, null, Modifier.size(18.dp))
                },
                modifier = Modifier.testTag("recording-start-${option.storageValue}"),
            ) {
                Text(stringResource(if (hike) R.string.phone_rec_profile_hike else R.string.phone_rec_profile_bike))
            }
        }
    }
}

/**
 * Switches the activity before a recording starts, as the REC header does: the general setting, then the GPS
 * preset that goes with it.
 */
@Composable
internal fun rememberPhoneRecordingProfileSwitch(
    settings: () -> PhoneGeneralSettings,
    onSettingsChanged: (PhoneGeneralSettings) -> Unit,
): (PhoneActivityProfile) -> Unit {
    val context = LocalContext.current
    val preferences = remember(context) { PhoneRecordingSettingsPreferences(context) }
    val recordingSettings by PhoneRecordingSettingsState.state.collectAsStateWithLifecycle()
    return { next ->
        onSettingsChanged(settings().copy(activityProfile = next))
        PhoneRecordingSettingsState.publish(
            preferences.applyGpsPreset(recordingSettings, next, recordingSettings.gpsUsageProfile),
        )
    }
}

private val WALK_ICON = Icons.AutoMirrored.Filled.DirectionsWalk
private val BIKE_ICON = Icons.AutoMirrored.Filled.DirectionsBike
