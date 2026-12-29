package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Hiking
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile

/**
 * The end of the activity header: an icon showing whether the times are paced for a hike or a ride; a tap
 * switches to the other.
 */
@Composable
internal fun PhoneHikeActivitySwitch(
    /** The pacing the times are based on. */
    activity: PhoneActivityProfile,
    /** Flat pace of the chosen activity, read out with it. */
    pace: String,
    onActivity: (PhoneActivityProfile) -> Unit,
) {
    val other = activity.other
    val name = stringResource(phoneActivityLabel(activity))
    val current = if (pace.isEmpty()) name else stringResource(R.string.hike_activity_with_pace, name, pace)
    IconButton(
        onClick = { onActivity(other) },
        modifier = Modifier.size(width = PHONE_HIKE_SWITCH_WIDTH, height = 48.dp).testTag("hike-activity-switch"),
    ) {
        // The small chevron says the icon is a choice, not a status.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                phoneActivityIcon(activity),
                stringResource(R.string.hike_activity_switch, current, stringResource(phoneActivityLabel(other))),
                Modifier.size(22.dp),
            )
            Icon(Icons.Default.ArrowDropDown, null, Modifier.size(16.dp))
        }
    }
}

/** The activity one tap switches to. */
internal val PhoneActivityProfile.other: PhoneActivityProfile
    get() = if (this == PhoneActivityProfile.BIKE) PhoneActivityProfile.HIKE else PhoneActivityProfile.BIKE

internal fun phoneActivityIcon(profile: PhoneActivityProfile): ImageVector {
    val bike = profile == PhoneActivityProfile.BIKE
    return if (bike) Icons.AutoMirrored.Filled.DirectionsBike else Icons.Default.Hiking
}

internal fun phoneActivityLabel(profile: PhoneActivityProfile): Int {
    val bike = profile == PhoneActivityProfile.BIKE
    return if (bike) R.string.hike_activity_bike else R.string.hike_activity_hike
}
