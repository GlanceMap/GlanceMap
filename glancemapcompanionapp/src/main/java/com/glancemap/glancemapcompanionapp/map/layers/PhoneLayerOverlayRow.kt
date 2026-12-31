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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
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
 * title's arrow. A long press ([onEdit]) opens edit mode.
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
                val greyed = spec.block != null
                explainedId = layerExplainedAfterTap(explainedId, spec.id, greyed, turnsOn = !spec.chosen)
                if (spec.block == null) spec.onChange(!spec.chosen)
            },
            onLongClick = onEdit,
        )
    }
    LayerOverlayRowFrame(action = { LayerOverlayRowArrow(row, onExpanded) }) {
        when {
            row.specs.isEmpty() ->
                TextButton(onClick = onEdit, modifier = Modifier.testTag("layer-overlays-edit")) {
                    Text(stringResource(R.string.map_layer_overlays_add))
                }
            row.showsGrid -> LayerTileGrid(row.specs, tile = tile)
            else -> ScrollingOverlayTiles(row.specs, tile)
        }
        layerOverlayMessage(row.specs, explainedId)?.let { message ->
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

/** Opens or closes the row while some tiles do not fit; what is out of sight is said to screen readers only. */
@Composable
private fun LayerOverlayRowArrow(
    row: LayerOverlayRowState,
    onExpanded: (Boolean) -> Unit,
) {
    if (row.moreCount == 0) return
    val more = stringResource(R.string.map_layer_overlays_more, row.moreCount)
    val on = stringResource(R.string.map_layer_overlays_more_on, row.moreActiveCount)
    val description =
        when {
            row.showsGrid -> stringResource(R.string.map_layer_overlays_less)
            row.moreActiveCount > 0 -> "$more · $on"
            else -> more
        }
    Icon(
        if (row.showsGrid) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
        contentDescription = description,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier =
            Modifier
                .testTag(if (row.showsGrid) "layer-overlays-less" else "layer-overlays-more")
                .clip(layerShortcutShape)
                .clickable(role = Role.Button) { onExpanded(!row.showsGrid) }
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .size(24.dp),
    )
}

/** An overlay tile; in edit mode it carries a [mark] and its tap hides or adds it back instead of toggling. */
@Composable
@OptIn(ExperimentalFoundationApi::class)
internal fun LayerOverlayTile(
    spec: LayerOverlaySpec,
    modifier: Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    mark: LayerTileEditMark? = null,
) {
    val label = stringResource(spec.label)
    val reason = spec.block?.let { stringResource(it.reason) }.takeIf { mark == null }
    val editLabel = stringResource(R.string.map_layer_overlays_edit)
    val hiddenLabel = stringResource(R.string.map_layer_shortcuts_hidden)
    LayerTile(
        icon = spec.icon,
        label = label,
        state =
            LayerTileState(
                active = spec.active && mark == null,
                dimmed = reason != null,
                dashed = mark == LayerTileEditMark.ADD,
            ),
        modifier =
            modifier
                .testTag("layer-overlay-${spec.id}")
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick,
                    onLongClickLabel = onLongClick?.let { editLabel },
                ).semantics {
                    contentDescription = label
                    if (mark == LayerTileEditMark.ADD) stateDescription = hiddenLabel
                    if (mark == null) {
                        role = Role.Checkbox
                        selected = spec.active
                        if (reason != null) {
                            stateDescription = reason
                            disabled()
                        }
                    }
                },
    ) {
        if (mark != null) LayerTileBadge(mark)
    }
}
