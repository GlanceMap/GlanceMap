package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.glancemap.glancemapcompanionapp.R

@Suppress("FunctionNaming") // Compose uses PascalCase for UI functions.
@Composable
internal fun MissionStageSplitPicker(
    split: MissionStageSplit,
    onSelect: (MissionStageSplit) -> Unit,
    showRebalanceHint: Boolean = false,
) {
    var expanded by remember { mutableStateOf(false) }
    val value = stringResource(split.labelRes())
    val description = stringResource(R.string.adventure_stage_split_selected, value)
    Column {
        Text(stringResource(R.string.adventure_stage_split), style = MaterialTheme.typography.labelSmall)
        Box {
            OutlinedButton(
                onClick = { expanded = true },
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = description },
            ) {
                Text(value, modifier = Modifier.weight(1f))
                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                for (option in MissionStageSplit.entries) {
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(stringResource(option.labelRes()))
                                Text(
                                    stringResource(option.descriptionRes()),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                        onClick = {
                            onSelect(option)
                            expanded = false
                        },
                        trailingIcon = {
                            if (option == split) Icon(Icons.Default.Check, contentDescription = null)
                        },
                        modifier = Modifier.semantics { selected = option == split },
                    )
                }
            }
        }
        if (showRebalanceHint) {
            Text(
                stringResource(R.string.adventure_stage_split_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

internal fun MissionStageSplit.labelRes(): Int =
    when (this) {
        MissionStageSplit.WALKING_TIME -> R.string.adventure_stage_split_walking_time
        MissionStageSplit.DISTANCE -> R.string.adventure_stage_split_distance
        MissionStageSplit.ELEVATION_GAIN -> R.string.adventure_stage_split_elevation_gain
    }

private fun MissionStageSplit.descriptionRes(): Int =
    when (this) {
        MissionStageSplit.WALKING_TIME -> R.string.adventure_stage_split_walking_time_description
        MissionStageSplit.DISTANCE -> R.string.adventure_stage_split_distance_description
        MissionStageSplit.ELEVATION_GAIN -> R.string.adventure_stage_split_elevation_gain_description
    }
