package com.glancemap.glancemapcompanionapp.map.popups

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.tools.icon

// Building blocks shared by the map popup cards in PhoneMapPopupStandards.kt.

@Composable
internal fun PhoneMapCardHeader(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    onDismiss: (() -> Unit)?,
    compact: Boolean = false,
) {
    Row(verticalAlignment = if (compact) Alignment.CenterVertically else Alignment.Top) {
        PhoneMapIconTile(
            icon = icon,
            container = MaterialTheme.colorScheme.primaryContainer,
            content = MaterialTheme.colorScheme.primary,
            size = if (compact) COMPACT_HEADER_TILE_SIZE else HEADER_TILE_SIZE,
        )
        Column(
            modifier = Modifier.weight(1f).padding(horizontal = if (compact) 10.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = if (compact) 1 else 2,
                overflow = TextOverflow.Ellipsis,
            )
            subtitle?.let { text ->
                Text(
                    text = text,
                    style = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (compact) 1 else 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        onDismiss?.let {
            PhoneMapPopupCloseButton(it, stringResource(R.string.common_action_close), if (compact) 32 else 40)
        }
    }
}

@Composable
internal fun PhoneMapIconTile(
    icon: ImageVector,
    container: Color,
    content: Color,
    size: Int,
) {
    Box(
        modifier =
            Modifier
                .size(size.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(container),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = content)
    }
}

@Composable
internal fun PhoneMapPopupCloseButton(
    onClick: () -> Unit,
    description: String,
    size: Int = 40,
) {
    FilledTonalIconButton(onClick = onClick, modifier = Modifier.size(size.dp)) {
        Icon(imageVector = Icons.Filled.Close, contentDescription = description, modifier = Modifier.size(18.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PhoneMapPopupStatChips(stats: List<PhoneMapPopupStat>) {
    if (stats.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        stats.forEach { stat ->
            Row(
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .semantics(mergeDescendants = true) {}
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stat.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.75f),
                )
                Text(
                    text = stat.value,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }
}

@Composable
internal fun PhoneMapPopupStatColumn(
    stat: PhoneMapPopupStat,
    modifier: Modifier,
) {
    Column(modifier = modifier.semantics(mergeDescendants = true) {}) {
        Text(
            text = stat.label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = stat.value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun PhoneMapPopupActionRow(
    primary: PhoneMapPopupAction?,
    secondary: PhoneMapPopupAction?,
    secondaryOutlined: Boolean,
) {
    if (primary == null && secondary == null) return
    // Both buttons share the taller one's height: a long translation wraps to a second line instead of being cut.
    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        primary?.let { action ->
            Button(
                onClick = action.onClick,
                enabled = action.enabled,
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .heightIn(min = 44.dp),
            ) { PhoneMapPopupActionLabel(action.label) }
        }
        secondary?.let { action ->
            if (secondaryOutlined) {
                OutlinedButton(
                    onClick = action.onClick,
                    enabled = action.enabled,
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .heightIn(min = 44.dp),
                ) { PhoneMapPopupActionLabel(action.label) }
            } else {
                TextButton(
                    onClick = action.onClick,
                    enabled = action.enabled,
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .heightIn(min = 44.dp),
                ) { PhoneMapPopupActionLabel(action.label) }
            }
        }
    }
}

/** One row of equal pill buttons on a place card; the primary action is filled and last. */
@Composable
internal fun PhoneMapPlaceActionRow(
    actions: List<PhoneMapPopupAction>,
    primary: PhoneMapPopupAction?,
) {
    if (actions.isEmpty() && primary == null) return
    // Equal pills; a label too long for one line wraps to a second and every pill grows to match.
    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        actions.forEach { action ->
            OutlinedButton(
                onClick = action.onClick,
                enabled = action.enabled,
                contentPadding = PLACE_ACTION_PADDING,
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .heightIn(min = 36.dp)
                        .placeActionSemantics(action),
            ) { PhoneMapPlaceActionLabel(action) }
        }
        primary?.let { action ->
            Button(
                onClick = action.onClick,
                enabled = action.enabled,
                contentPadding = PLACE_ACTION_PADDING,
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .heightIn(min = 36.dp)
                        .placeActionSemantics(action),
            ) { PhoneMapPlaceActionLabel(action) }
        }
    }
}

@Composable
private fun PhoneMapPlaceActionLabel(action: PhoneMapPopupAction) {
    action.icon?.let { icon ->
        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
    }
    Text(
        action.label,
        style = MaterialTheme.typography.labelMedium,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun PhoneMapPopupActionLabel(label: String) {
    Text(label, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
}

private fun Modifier.placeActionSemantics(action: PhoneMapPopupAction): Modifier {
    val description = action.contentDescription ?: return this
    return semantics { contentDescription = description }
}

private val PLACE_ACTION_PADDING = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
private const val HEADER_TILE_SIZE = 44
private const val COMPACT_HEADER_TILE_SIZE = 32
