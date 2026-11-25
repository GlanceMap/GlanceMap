package com.glancemap.glancemapcompanionapp.filepicker

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

// The menu stays at half the screen (~180dp on a phone), so rows use tighter padding and a
// smaller switch than NavigationDrawerItem to keep every label on one line.
private val rowHorizontalPadding = 10.dp
private val rowIconSize = 20.dp
private val chevronSize = 18.dp
private val compactSwitchWidth = 38.dp
private const val COMPACT_SWITCH_SCALE = 0.7f

// Lines sub-items up with the labels of rows that have an icon.
internal val drawerSubItemIndent = rowIconSize + 10.dp

internal sealed interface DrawerRowAction {
    data class Navigate(
        val selected: Boolean,
        val onClick: () -> Unit,
    ) : DrawerRowAction

    data class Toggle(
        val checked: Boolean,
        val onCheckedChange: (Boolean) -> Unit,
    ) : DrawerRowAction
}

@Composable
internal fun companionDrawerRow(
    label: String,
    action: DrawerRowAction,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconTint: Color? = null,
    compact: Boolean = false,
    supportingText: String? = null,
    showChevron: Boolean = false,
) {
    val selected = action is DrawerRowAction.Navigate && action.selected
    val colors = MaterialTheme.colorScheme
    val contentColor = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant
    val interaction =
        when (action) {
            is DrawerRowAction.Navigate ->
                Modifier.selectable(action.selected, role = Role.Tab, onClick = action.onClick)
            is DrawerRowAction.Toggle ->
                Modifier.toggleable(action.checked, role = Role.Switch, onValueChange = action.onCheckedChange)
        }
    val horizontalPadding = if (compact) 4.dp else rowHorizontalPadding
    // Rows without an icon are sub-items and line up with the labels above them.
    val startPadding = horizontalPadding + if (icon == null) drawerSubItemIndent else 0.dp
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(horizontal = 4.dp)
                .clip(CircleShape)
                .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                .then(interaction)
                .padding(start = startPadding, end = horizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 10.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint ?: contentColor,
                modifier = Modifier.size(rowIconSize),
            )
        }
        drawerRowLabel(
            label = label,
            supportingText = supportingText,
            compact = compact,
            selectedColor = contentColor.takeIf { selected },
            modifier = Modifier.weight(1f),
        )
        if (action is DrawerRowAction.Toggle) {
            // The whole row toggles; the switch only shows the state.
            compactDrawerSwitch(action.checked)
        }
        if (showChevron) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(chevronSize),
            )
        }
    }
}

@Composable
private fun drawerRowLabel(
    label: String,
    supportingText: String?,
    compact: Boolean,
    selectedColor: Color?,
    modifier: Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
            color = selectedColor ?: MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (supportingText != null) {
            Text(
                text = supportingText,
                style = MaterialTheme.typography.labelSmall,
                color = selectedColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun compactDrawerSwitch(checked: Boolean) {
    Box(modifier = Modifier.size(width = compactSwitchWidth, height = 32.dp), contentAlignment = Alignment.Center) {
        Switch(checked = checked, onCheckedChange = null, modifier = Modifier.scale(COMPACT_SWITCH_SCALE))
    }
}

@Composable
internal fun companionDrawerSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 14.dp, top = 12.dp, bottom = 2.dp),
    )
}

@Composable
internal fun RowScope.companionDrawerFooterItem(
    icon: ImageVector,
    label: String,
    description: String,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Column(
        modifier =
            Modifier
                .weight(1f)
                .clip(MaterialTheme.shapes.small)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = description }
                .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(rowIconSize))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}
