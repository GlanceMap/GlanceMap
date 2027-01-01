package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

internal enum class PhoneHikeStopAdd { CHECKPOINT, BREAK, CHECKPOINT_ON_MAP }

/**
 * Add at the end of the cursor line, right above the profile the hiker scrubs to choose where: a checkpoint or a
 * break at the cursor, or a checkpoint picked on the map.
 */
@Composable
internal fun PhoneHikeAddStopButton(
    /** Distance where "at the cursor" adds a stop, so the menu can say where that is and how to move it. */
    cursorDistance: String?,
    onAdd: (PhoneHikeStopAdd) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val choose = { add: PhoneHikeStopAdd ->
        open = false
        onAdd(add)
    }
    Box {
        AddButton { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            // The cursor lives on the profile graph, so the menu says once where it is and how to move it.
            cursorDistance?.let {
                Text(
                    stringResource(R.string.hike_add_cursor_hint, it),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp).testTag("hike-add-cursor-hint"),
                )
                HorizontalDivider()
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.hike_add_checkpoint_here)) },
                leadingIcon = { Icon(Icons.Default.Place, null) },
                onClick = { choose(PhoneHikeStopAdd.CHECKPOINT) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.hike_add_break_here)) },
                leadingIcon = { Icon(Icons.Default.LocalCafe, null) },
                onClick = { choose(PhoneHikeStopAdd.BREAK) },
                modifier = Modifier.testTag("hike-add-break"),
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.hike_checkpoint_map)) },
                leadingIcon = { Icon(Icons.Default.Map, null) },
                onClick = { choose(PhoneHikeStopAdd.CHECKPOINT_ON_MAP) },
            )
        }
    }
}

private val ADD_SIZE = 40.dp

/** A round "+" that never changes size, so the weather beside it keeps its room; the screen reader says "Add". */
@Composable
private fun AddButton(onClick: () -> Unit) {
    val label = stringResource(R.string.hike_stops_add)
    FilledTonalIconButton(
        onClick = onClick,
        modifier =
            Modifier
                .size(ADD_SIZE)
                .testTag("hike-stops-add")
                .clearAndSetSemantics {
                    contentDescription = label
                    role = Role.Button
                },
    ) {
        Icon(Icons.Default.Add, null)
    }
}
