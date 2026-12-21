package com.glancemap.glancemapcompanionapp.map.layers

import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.RemoveCircle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.glancemap.glancemapcompanionapp.R

/**
 * One row of tiles the shared editor rearranges: [tag] prefixes its test tags, [order] are the visible tiles and
 * [hidden] the others. [tile] draws one tile with its corner [badge] and a tap that hides or adds it back.
 */
internal class PhoneLayerTileEditor<K>(
    val tag: String,
    val order: List<K>,
    val hidden: List<K>,
    val onOrder: (List<K>) -> Unit,
    val tile: @Composable (key: K, badge: ImageVector, modifier: Modifier, onClick: () -> Unit) -> Unit,
)

/** Edit mode of the layer shortcuts: drag to reorder, tap to hide, tap a hidden one to add it back. */
@Composable
internal fun LayerShortcutEditor(
    preferences: PhoneLayerPreferencesState,
    specs: Map<PhoneLayerShortcut, LayerShortcutSpec>,
    onPreferencesChanged: (PhoneLayerPreferencesState) -> Unit,
    onDone: () -> Unit,
) {
    val row =
        PhoneLayerTileEditor(
            tag = "layer-shortcuts",
            order = preferences.visibleShortcuts,
            hidden = preferences.hiddenShortcuts,
            onOrder = { changed -> onPreferencesChanged(preferences.copy(visibleShortcuts = changed)) },
        ) { shortcut, badge, modifier, onClick ->
            val spec = specs[shortcut]
            if (spec == null) {
                Spacer(modifier)
            } else {
                LayerShortcutTile(spec, modifier, onClick, onLongClick = null, badge = badge)
            }
        }
    LayerTileEditor(row, onDone)
}

/** Edit mode of a row of layer tiles, shared by the shortcuts and the overlays. */
@Composable
internal fun <K> LayerTileEditor(
    row: PhoneLayerTileEditor<K>,
    onDone: () -> Unit,
) {
    val order = row.order
    Column(Modifier.testTag("${row.tag}-editor"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.map_layer_shortcuts_edit_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onDone, modifier = Modifier.testTag("${row.tag}-done")) {
                Text(stringResource(R.string.map_layer_shortcuts_done))
            }
        }
        ReorderableTiles(row)
        if (row.hidden.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                HorizontalDivider(Modifier.weight(1f))
                Text(
                    stringResource(R.string.map_layer_shortcuts_hidden),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
                HorizontalDivider(Modifier.weight(1f))
            }
            LayerTileGrid(row.hidden) { key, modifier ->
                row.tile(key, Icons.Filled.AddCircle, modifier) { row.onOrder(order + key) }
            }
        }
    }
}

/** The held tile, how far it has moved and the tile size; it knows where the tile would land. */
@Stable
private class TileDrag<K> {
    var held by mutableStateOf<K?>(null)
        private set
    var offset by mutableStateOf(Offset.Zero)
    var tile by mutableStateOf(IntSize.Zero)

    fun start(key: K) {
        held = key
        offset = Offset.Zero
    }

    fun stop() {
        held = null
        offset = Offset.Zero
    }

    /** The slot the held tile would land in, or -1 while none is held. */
    fun target(
        order: List<K>,
        spacingPx: Int,
    ): Int =
        PhoneLayerShortcutGrid(tile.width + spacingPx, tile.height + spacingPx, LAYER_SHORTCUT_COLUMNS, order.size)
            .dropIndex(order.indexOf(held), offset.x, offset.y)

    /** Top left corner of [slot] in the grid. */
    fun slotPosition(
        slot: Int,
        spacingPx: Int,
    ): Offset =
        Offset(
            (slot % LAYER_SHORTCUT_COLUMNS * (tile.width + spacingPx)).toFloat(),
            (slot / LAYER_SHORTCUT_COLUMNS * (tile.height + spacingPx)).toFloat(),
        )
}

/**
 * The visible tiles. While one is held, the others slide aside to the order they would have, and a dashed slot
 * marks where it will land.
 */
@Composable
private fun <K> ReorderableTiles(row: PhoneLayerTileEditor<K>) {
    val order = row.order
    val drag = remember { TileDrag<K>() }
    // Tile gestures outlive recompositions; the drop must see the current order.
    val latestOrder by rememberUpdatedState(order)
    val latestOnOrder by rememberUpdatedState(row.onOrder)
    val haptics = LocalHapticFeedback.current
    Box(Modifier.landingSlot(drag, order)) {
        LayerTileGrid(order, held = drag.held) { key, modifier ->
            row.tile(
                key,
                Icons.Filled.RemoveCircle,
                modifier
                    .onSizeChanged { drag.tile = it }
                    .tilePlace(drag, order, key)
                    .pointerInput(key) {
                        val spacingPx = layerShortcutSpacing.roundToPx()
                        val drop = {
                            val from = latestOrder.indexOf(drag.held)
                            val to = drag.target(latestOrder, spacingPx)
                            if (from >= 0 && to != from) latestOnOrder(latestOrder.movedLayerTile(from, to))
                            drag.stop()
                        }
                        detectDragGestures(
                            onDragStart = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                drag.start(key)
                            },
                            onDragEnd = drop,
                            onDragCancel = drop,
                            onDrag = { change, amount ->
                                change.consume()
                                val before = drag.target(latestOrder, spacingPx)
                                drag.offset += amount
                                if (drag.target(latestOrder, spacingPx) != before) {
                                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                }
                            },
                        )
                    },
            ) { row.onOrder(order - key) }
        }
    }
}

/** The held tile follows the finger above the others, which slide to the slots they would have after the drop. */
@Composable
private fun <K> Modifier.tilePlace(
    drag: TileDrag<K>,
    order: List<K>,
    key: K,
): Modifier {
    val spacingPx = with(LocalDensity.current) { layerShortcutSpacing.roundToPx() }
    val dragging = drag.held != null
    val isHeld = drag.held == key
    val index = order.indexOf(key)
    val target by remember(drag, order, spacingPx) { derivedStateOf { drag.target(order, spacingPx) } }
    val slot = if (dragging) heldShortcutSlot(index, order.indexOf(drag.held), target) else index
    val aside by animateOffsetAsState(
        drag.slotPosition(slot, spacingPx) - drag.slotPosition(index, spacingPx),
        animationSpec = if (dragging) spring() else snap(),
        label = "shortcutAside",
    )
    return zIndex(if (isHeld) 1f else 0f).graphicsLayer {
        // After the drop the new order is laid out for real, so nothing is shifted any more.
        val shift =
            when {
                isHeld -> drag.offset
                dragging -> aside
                else -> Offset.Zero
            }
        translationX = shift.x
        translationY = shift.y
        if (isHeld) {
            scaleX = HELD_SCALE
            scaleY = HELD_SCALE
            shape = layerShortcutShape
            shadowElevation = 6.dp.toPx()
        }
    }
}

/** A dashed outline in the slot where the held tile will land, behind the tiles. */
@Composable
private fun <K> Modifier.landingSlot(
    drag: TileDrag<K>,
    order: List<K>,
): Modifier {
    val color = MaterialTheme.colorScheme.primary
    return drawBehind {
        if (drag.held == null) return@drawBehind
        val spacingPx = layerShortcutSpacing.roundToPx()
        val slot = drag.target(order, spacingPx)
        if (slot < 0) return@drawBehind
        val line = 2.dp.toPx()
        val topLeft = drag.slotPosition(slot, spacingPx) + Offset(line / 2, line / 2)
        val size = Size(drag.tile.width - line, drag.tile.height - line)
        val corner = CornerRadius(12.dp.toPx())
        drawRoundRect(color.copy(alpha = .14f), topLeft, size, corner)
        val dashes = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
        drawRoundRect(color, topLeft, size, corner, style = Stroke(line, pathEffect = dashes))
    }
}

private const val HELD_SCALE = 1.08f
