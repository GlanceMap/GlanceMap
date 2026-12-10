package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Hiking
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile

/**
 * The activity's three-dot menu at the end of the header: settings used once per activity, kept out of the way of
 * the profile. Make this Today's activity (on a previewed route), then the Hike / Bike pacing.
 */
@Composable
internal fun PhoneHikeActivityMenu(
    /** The pacing the times are based on. */
    activity: PhoneActivityProfile,
    /** Flat pace of the chosen activity, shown next to it. */
    pace: String,
    /** Set while the tab only previews a route: making it Today's activity; disabled until it is ready. */
    makeToday: Boolean?,
    onMakeToday: () -> Unit,
    onActivity: (PhoneActivityProfile) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val choose = { action: () -> Unit ->
        open = false
        action()
    }
    Box {
        IconButton(
            onClick = { open = true },
            modifier = Modifier.size(width = 32.dp, height = 48.dp).testTag("hike-activity-menu"),
        ) {
            Icon(Icons.Default.MoreVert, stringResource(R.string.hike_activity_options))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            makeToday?.let { enabled ->
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.hike_use_today)) },
                    leadingIcon = { Icon(Icons.Default.Star, null) },
                    enabled = enabled,
                    onClick = { choose(onMakeToday) },
                    modifier = Modifier.testTag("hike-make-today"),
                )
                HorizontalDivider()
            }
            PhoneActivityProfile.entries.forEach { profile ->
                val name = stringResource(activityLabel(profile))
                DropdownMenuItem(
                    text = {
                        // Only the chosen activity's pace is known.
                        Text(
                            if (profile == activity && pace.isNotEmpty()) {
                                stringResource(R.string.hike_activity_with_pace, name, pace)
                            } else {
                                name
                            },
                        )
                    },
                    leadingIcon = { Icon(activityIcon(profile), null) },
                    trailingIcon = { if (profile == activity) Icon(Icons.Default.Check, null) },
                    onClick = { choose { onActivity(profile) } },
                    modifier = Modifier.testTag("hike-activity-${profile.storageValue}"),
                )
            }
        }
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
