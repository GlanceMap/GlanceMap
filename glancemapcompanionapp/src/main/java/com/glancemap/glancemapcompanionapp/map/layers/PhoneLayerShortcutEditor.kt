package com.glancemap.glancemapcompanionapp.map.layers

import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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

/** Edit mode of the layer shortcuts: drag to reorder, tap to hide, tap a hidden one to add it back. */
@Composable
internal fun LayerShortcutEditor(
    preferences: PhoneLayerPreferencesState,
    specs: Map<PhoneLayerShortcut, LayerShortcutSpec>,
    onPreferencesChanged: (PhoneLayerPreferencesState) -> Unit,
    onDone: () -> Unit,
) {
    val order = preferences.visibleShortcuts
    val hidden = preferences.hiddenShortcuts.mapNotNull(specs::get)
    val onOrder = { changed: List<PhoneLayerShortcut> ->
        onPreferencesChanged(preferences.copy(visibleShortcuts = changed))
    }
    Column(Modifier.testTag("layer-shortcuts-editor"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.map_layer_shortcuts_edit_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onDone, modifier = Modifier.testTag("layer-shortcuts-done")) {
                Text(stringResource(R.string.map_layer_shortcuts_done))
            }
        }
        ReorderableShortcuts(order, specs, onOrder)
        if (hidden.isNotEmpty()) {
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
            LayerShortcutGrid(hidden) { spec, modifier ->
                LayerShortcutTile(
                    spec = spec,
                    badge = Icons.Filled.AddCircle,
                    modifier = modifier,
                    onClick = { onOrder(order + spec.shortcut) },
                    onLongClick = null,
                )
            }
        }
    }
}

/** The held shortcut, how far it has moved and the tile size; it knows where the tile would land. */
@Stable
private class ShortcutDrag {
    var held by mutableStateOf<PhoneLayerShortcut?>(null)
        private set
    var offset by mutableStateOf(Offset.Zero)
    var tile by mutableStateOf(IntSize.Zero)

    fun start(shortcut: PhoneLayerShortcut) {
        held = shortcut
        offset = Offset.Zero
    }

    fun stop() {
        held = null
        offset = Offset.Zero
    }

    /** The slot the held tile would land in, or -1 while none is held. */
    fun target(
        order: List<PhoneLayerShortcut>,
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
 * The visible shortcuts. While one is held, the others slide aside to the order they would have, and a dashed slot
 * marks where it will land.
 */
@Composable
private fun ReorderableShortcuts(
    order: List<PhoneLayerShortcut>,
    specs: Map<PhoneLayerShortcut, LayerShortcutSpec>,
    onOrder: (List<PhoneLayerShortcut>) -> Unit,
) {
    val drag = remember { ShortcutDrag() }
    // Tile gestures outlive recompositions; the drop must see the current order.
    val latestOrder by rememberUpdatedState(order)
    val latestOnOrder by rememberUpdatedState(onOrder)
    val haptics = LocalHapticFeedback.current
    Box(Modifier.landingSlot(drag, order)) {
        LayerShortcutGrid(order.mapNotNull(specs::get), held = drag.held) { spec, modifier ->
            LayerShortcutTile(
                spec = spec,
                badge = Icons.Filled.RemoveCircle,
                onClick = { onOrder(order - spec.shortcut) },
                onLongClick = null,
                modifier =
                    modifier
                        .onSizeChanged { drag.tile = it }
                        .shortcutPlace(drag, order, spec.shortcut)
                        .pointerInput(spec.shortcut) {
                            val spacingPx = layerShortcutSpacing.roundToPx()
                            val drop = {
                                val from = latestOrder.indexOf(drag.held)
                                val to = drag.target(latestOrder, spacingPx)
                                if (from >= 0 && to != from) latestOnOrder(latestOrder.movedShortcut(from, to))
                                drag.stop()
                            }
                            detectDragGestures(
                                onDragStart = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    drag.start(spec.shortcut)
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
            )
        }
    }
}

/** The held tile follows the finger above the others, which slide to the slots they would have after the drop. */
@Composable
private fun Modifier.shortcutPlace(
    drag: ShortcutDrag,
    order: List<PhoneLayerShortcut>,
    shortcut: PhoneLayerShortcut,
): Modifier {
    val spacingPx = with(LocalDensity.current) { layerShortcutSpacing.roundToPx() }
    val dragging = drag.held != null
    val isHeld = drag.held == shortcut
    val index = order.indexOf(shortcut)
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
private fun Modifier.landingSlot(
    drag: ShortcutDrag,
    order: List<PhoneLayerShortcut>,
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
