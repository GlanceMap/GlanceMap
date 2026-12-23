package com.glancemap.glancemapcompanionapp.map.layers

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/** The row's title, with one Online pill for all its tiles and an [action] at its end, above its [content]. */
@Composable
internal fun LayerOverlayRowFrame(
    action: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(layerShortcutSpacing)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                stringResource(R.string.map_layer_overlays_title),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleSmall,
            )
            LayerMapKindTag(offline = false)
            Spacer(Modifier.weight(1f))
            action()
        }
        content()
    }
}

/**
 * The visible overlays: one row that scrolls sideways, or every tile in the shortcuts' grid once opened with the
 * title's button. [onEdit] (a long press, or the hidden count) opens edit mode.
 */
@Composable
internal fun LayerOverlayRow(
    row: LayerOverlayRowState,
    onExpanded: (Boolean) -> Unit = {},
    onEdit: () -> Unit = {},
) {
    var explainedId by rememberSaveable { mutableStateOf<String?>(null) }
    LayerReasonTimeout(explainedId) { explainedId = null }
    val tile: @Composable (LayerOverlaySpec, Modifier) -> Unit = { spec, modifier ->
        LayerOverlayTile(
            spec,
            modifier,
            onClick = {
                explainedId = layerExplainedAfterTap(explainedId, spec.id, greyed = spec.block != null)
                if (spec.block == null) spec.onChange(!spec.chosen)
            },
            onLongClick = onEdit,
        )
    }
    LayerOverlayRowFrame(action = { LayerOverlayRowAction(row, onExpanded, onEdit) }) {
        when {
            row.specs.isEmpty() ->
                TextButton(onClick = onEdit, modifier = Modifier.testTag("layer-overlays-edit")) {
                    Text(stringResource(R.string.map_layer_overlays_add))
                }
            row.showsGrid -> {
                // The null at the end is the tile that counts the hidden overlays.
                val tiles = if (row.hiddenCount > 0) row.specs + null else row.specs
                LayerTileGrid(tiles) { spec, modifier ->
                    if (spec == null) HiddenOverlaysTile(row.hiddenCount, modifier, onEdit) else tile(spec, modifier)
                }
            }
            else -> ScrollingOverlayTiles(row.specs, tile)
        }
        layerOverlayMessages(row.specs, explainedId).forEach { message ->
            Text(
                stringResource(message),
                Modifier.testTag("layer-overlay-message").semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ScrollingOverlayTiles(
    specs: List<LayerOverlaySpec>,
    tile: @Composable (LayerOverlaySpec, Modifier) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // As wide as a shortcut above, so the two rows line up.
        val tileWidth = (maxWidth - layerShortcutSpacing * (LAYER_SHORTCUT_COLUMNS - 1)) / LAYER_SHORTCUT_COLUMNS
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(layerShortcutSpacing),
        ) {
            specs.forEach { spec -> tile(spec, Modifier.width(tileWidth)) }
        }
    }
}

/** "6 more" or "Less" while some tiles do not fit; otherwise how many overlays are hidden, if any. */
@Composable
private fun LayerOverlayRowAction(
    row: LayerOverlayRowState,
    onExpanded: (Boolean) -> Unit,
    onEdit: () -> Unit,
) {
    when {
        row.showsGrid ->
            RowActionText(stringResource(R.string.map_layer_overlays_less), Icons.Filled.ExpandLess, "less") {
                onExpanded(false)
            }
        row.moreCount > 0 -> {
            val more = stringResource(R.string.map_layer_overlays_more, row.moreCount)
            val on = stringResource(R.string.map_layer_overlays_more_on, row.moreActiveCount)
            val text = if (row.moreActiveCount > 0) "$more · $on" else more
            RowActionText(text, Icons.Filled.ExpandMore, "more") { onExpanded(true) }
        }
        row.hiddenCount > 0 && row.specs.isNotEmpty() -> {
            val hidden = stringResource(R.string.map_layer_overlays_hidden_count, row.hiddenCount)
            RowActionText(hidden, Icons.Filled.VisibilityOff, "hidden", onEdit)
        }
    }
}

@Composable
private fun RowActionText(
    text: String,
    icon: ImageVector,
    tag: String,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier =
            Modifier
                .testTag("layer-overlays-$tag")
                .clip(layerShortcutShape)
                .clickable(role = Role.Button, onClick = onClick)
                .heightIn(min = 32.dp)
                .padding(horizontal = 8.dp),
    ) {
        val color = MaterialTheme.colorScheme.primary
        Text(text, style = MaterialTheme.typography.labelLarge, color = color, maxLines = 1)
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
    }
}

/** Ends the open grid with the number of overlays the user hid; a tap opens the editor, where they come back. */
@Composable
private fun HiddenOverlaysTile(
    count: Int,
    modifier: Modifier,
    onEdit: () -> Unit,
) {
    LayerTile(
        icon = Icons.Filled.VisibilityOff,
        label = stringResource(R.string.map_layer_overlays_hidden_count, count),
        state = LayerTileState(active = false, dimmed = false, dashed = true),
        modifier = modifier.testTag("layer-overlays-hidden").clickable(role = Role.Button, onClick = onEdit),
    )
}

/** An overlay tile; in edit mode it carries a [badge] and its tap hides or adds it back instead of toggling. */
@Composable
@OptIn(ExperimentalFoundationApi::class)
internal fun LayerOverlayTile(
    spec: LayerOverlaySpec,
    modifier: Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    badge: ImageVector? = null,
) {
    val label = stringResource(spec.label)
    val reason = spec.block?.let { stringResource(it.reason) }.takeIf { badge == null }
    val editLabel = stringResource(R.string.map_layer_overlays_edit)
    LayerTile(
        icon = spec.icon,
        label = label,
        state = LayerTileState(active = spec.active && badge == null, dimmed = reason != null),
        modifier =
            modifier
                .testTag("layer-overlay-${spec.id}")
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick,
                    onLongClickLabel = onLongClick?.let { editLabel },
                ).semantics {
                    contentDescription = label
                    if (badge == null) {
                        role = Role.Checkbox
                        selected = spec.active
                        if (reason != null) {
                            stateDescription = reason
                            disabled()
                        }
                    }
                },
    ) {
        if (badge != null) LayerTileBadge(badge)
    }
}
