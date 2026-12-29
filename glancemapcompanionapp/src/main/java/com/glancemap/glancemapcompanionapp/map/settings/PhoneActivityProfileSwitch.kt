package com.glancemap.glancemapcompanionapp.map.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonColors
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R

/** Hike | Bike on one row. It only reports a tap on the other one; what the choice means is up to the caller. */
@Composable
internal fun PhoneActivityProfileSwitch(
    profile: PhoneActivityProfile,
    tagPrefix: String,
    onSelect: (PhoneActivityProfile) -> Unit,
) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        PhoneActivityProfile.entries.forEachIndexed { index, option ->
            val hike = option == PhoneActivityProfile.HIKE
            SegmentedButton(
                selected = option == profile,
                onClick = { if (option != profile) onSelect(option) },
                shape = SegmentedButtonDefaults.itemShape(index, PhoneActivityProfile.entries.size),
                colors = phoneActivitySwitchColors(),
                icon = {
                    val icon = Icons.AutoMirrored.Filled.run { if (hike) DirectionsWalk else DirectionsBike }
                    Icon(icon, null, Modifier.size(SegmentedButtonDefaults.IconSize))
                },
                modifier = Modifier.testTag("$tagPrefix-${option.storageValue}"),
            ) {
                Text(stringResource(if (hike) R.string.phone_rec_profile_hike else R.string.phone_rec_profile_bike))
            }
        }
    }
}

/** The chosen side of a Hike | Bike in strong green, like the open Library tab, so both sides can keep their icon. */
@Composable
internal fun phoneActivitySwitchColors(): SegmentedButtonColors {
    val colors = MaterialTheme.colorScheme
    return SegmentedButtonDefaults.colors(
        activeContainerColor = colors.primary,
        activeContentColor = colors.onPrimary,
        activeBorderColor = colors.primary,
    )
}
