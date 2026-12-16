package com.glancemap.glancemapcompanionapp.library

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R

/**
 * A Library ⋯ menu's Delete, last and after a divider like the route menu's, in the error colour. [withIcon] keeps
 * the menu's own style: menus without icons leave it out.
 */
@Composable
internal fun LibraryMenuDeleteItem(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    withIcon: Boolean = true,
) {
    val error = MaterialTheme.colorScheme.error
    DropdownMenuItem(
        text = { Text(stringResource(R.string.map_content_action_delete)) },
        leadingIcon = if (withIcon) ({ Icon(Icons.Filled.Delete, contentDescription = null) }) else null,
        onClick = onClick,
        enabled = enabled,
        colors = MenuDefaults.itemColors(textColor = error, leadingIconColor = error),
        modifier = modifier,
    )
}
