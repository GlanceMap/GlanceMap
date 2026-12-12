package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.filled.Hiking
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile

/**
 * The end of the activity header: an icon showing whether the times are paced for a hike or a ride; a tap
 * switches to the other. Make this Today's activity lives in the tab row's three-dot menu.
 */
@Composable
internal fun PhoneHikeActivitySwitch(
    /** The pacing the times are based on. */
    activity: PhoneActivityProfile,
    /** Flat pace of the chosen activity, read out with it. */
    pace: String,
    onActivity: (PhoneActivityProfile) -> Unit,
) {
    val other = if (activity == PhoneActivityProfile.BIKE) PhoneActivityProfile.HIKE else PhoneActivityProfile.BIKE
    val name = stringResource(activityLabel(activity))
    val current = if (pace.isEmpty()) name else stringResource(R.string.hike_activity_with_pace, name, pace)
    IconButton(
        onClick = { onActivity(other) },
        modifier = Modifier.size(width = 32.dp, height = 48.dp).testTag("hike-activity-switch"),
    ) {
        Icon(
            activityIcon(activity),
            stringResource(R.string.hike_activity_switch, current, stringResource(activityLabel(other))),
        )
    }
}

private fun activityIcon(profile: PhoneActivityProfile): ImageVector {
    val bike = profile == PhoneActivityProfile.BIKE
    return if (bike) Icons.AutoMirrored.Filled.DirectionsBike else Icons.Default.Hiking
}

private fun activityLabel(profile: PhoneActivityProfile): Int {
    val bike = profile == PhoneActivityProfile.BIKE
    return if (bike) R.string.hike_activity_bike else R.string.hike_activity_hike
}
