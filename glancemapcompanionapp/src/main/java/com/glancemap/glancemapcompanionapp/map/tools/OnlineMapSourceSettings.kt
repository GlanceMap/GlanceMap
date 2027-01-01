package com.glancemap.glancemapcompanionapp.map.tools

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.render.PhoneMapRendererCatalog
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapGroup
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.render.phoneOnlineMapGroups
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.settings.normalizePhoneOnlineSourceOrder
import com.glancemap.glancemapcompanionapp.map.settings.reorderPhoneOnlineSourceOrder
import kotlin.math.roundToInt

/**
 * Every configured online map under its country, worldwide maps first. A checkbox shows or hides a map in the
 * pickers; holding a row and dragging it changes its place among its country's maps.
 */
@Composable
internal fun mapToolsOnlineMapSettings(
    settings: PhoneMapSettings,
    onSettingsChanged: (PhoneMapSettings) -> Unit,
) {
    var sourceOrder by remember(settings.onlineSourceOrder) {
        mutableStateOf(normalizePhoneOnlineSourceOrder(settings.onlineSourceOrder))
    }
    val locale = LocalConfiguration.current.locales[0]
    // Use the full configured catalog so hidden providers can always be enabled again.
    val groups =
        remember(sourceOrder, locale) {
            phoneOnlineMapGroups(PhoneMapRendererCatalog.availableOnlineSources(sourceOrder = sourceOrder), locale)
        }
    MapToolPanelColumn(verticalSpacing = 12.dp) {
        Text(stringResource(R.string.map_tools_maps_settings_online_summary))
        groups.forEach { group ->
            key(group.countryName) {
                OnlineMapGroup(
                    group = group,
                    hiddenSources = settings.hiddenOnlineSources,
                    onVisibleChange = { source, visible ->
                        val hidden = settings.hiddenOnlineSources
                        onSettingsChanged(
                            settings.copy(hiddenOnlineSources = if (visible) hidden - source else hidden + source),
                        )
                    },
                    onMove = { source, targetIndex ->
                        sourceOrder = reorderPhoneOnlineSourceOrder(sourceOrder, group.sources, source, targetIndex)
                        onSettingsChanged(settings.copy(onlineSourceOrder = sourceOrder))
                    },
                )
            }
        }
    }
}

/** One country's heading and maps, with the drag that rearranges them. */
@Composable
private fun OnlineMapGroup(
    group: PhoneOnlineMapGroup,
    hiddenSources: Set<PhoneOnlineMapSource>,
    onVisibleChange: (PhoneOnlineMapSource, Boolean) -> Unit,
    onMove: (PhoneOnlineMapSource, Int) -> Unit,
) {
    var rowPitchPx by remember { mutableIntStateOf(0) }
    var draggedSource by remember { mutableStateOf<PhoneOnlineMapSource?>(null) }
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    val haptics = LocalHapticFeedback.current
    val sources = group.sources
    val draggedIndex = sources.indexOf(draggedSource)
    val targetIndex = phoneOnlineSourceDragTargetIndex(draggedIndex, dragOffsetPx, rowPitchPx, sources.size)
    // Row gestures outlive recompositions; the drop must see the current order state.
    val latestFinishDrag by rememberUpdatedState {
        val source = draggedSource
        val fromIndex = sources.indexOf(source)
        val dropIndex = phoneOnlineSourceDragTargetIndex(fromIndex, dragOffsetPx, rowPitchPx, sources.size)
        if (source != null && dropIndex != fromIndex) onMove(source, dropIndex)
        draggedSource = null
        dragOffsetPx = 0f
    }
    Column {
        OnlineMapGroupHeading(group.countryName)
        sources.forEachIndexed { index, source ->
            key(source) {
                val dragged = source == draggedSource
                // Rows slide aside while another row is dragged, then snap into the saved order on drop.
                val shiftPx by animateFloatAsState(
                    targetValue = phoneOnlineSourceDragShift(index, draggedIndex, targetIndex) * rowPitchPx.toFloat(),
                    animationSpec = if (draggedIndex < 0) snap() else spring(),
                    label = "onlineSourceShift",
                )
                val reorder =
                    Modifier.onlineMapReorder(
                        source = source,
                        onStart = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            draggedSource = source
                            dragOffsetPx = 0f
                        },
                        onDrag = { dragOffsetPx += it },
                        onFinish = { latestFinishDrag() },
                    )
                val canReorder = sources.size > 1
                OnlineMapRow(
                    source = source,
                    dragged = dragged,
                    canReorder = canReorder,
                    checked = source !in hiddenSources,
                    modifier =
                        Modifier
                            .onlineMapRowPosition(dragged) { if (dragged) dragOffsetPx else shiftPx }
                            .fillMaxWidth()
                            .onSizeChanged { rowPitchPx = it.height }
                            .then(if (canReorder) reorder else Modifier)
                            .toggleable(
                                value = source !in hiddenSources,
                                role = Role.Checkbox,
                                onValueChange = { onVisibleChange(source, it) },
                            ),
                )
            }
        }
    }
}

/** A null [countryName] heads the worldwide maps. */
@Composable
private fun OnlineMapGroupHeading(countryName: String?) {
    Text(
        countryName ?: stringResource(R.string.map_tools_maps_group_worldwide),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp).semantics { heading() },
    )
}

/** Reports a vertical drag that starts with a long press on the row. */
private fun Modifier.onlineMapReorder(
    source: PhoneOnlineMapSource,
    onStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onFinish: () -> Unit,
): Modifier =
    pointerInput(source) {
        detectDragGesturesAfterLongPress(
            onDragStart = { onStart() },
            onDragEnd = onFinish,
            onDragCancel = onFinish,
            onDrag = { change, amount ->
                change.consume()
                onDrag(amount.y)
            },
        )
    }

/** Moves a row by [offsetPx] while drawing; the dragged row is lifted above the others. */
private fun Modifier.onlineMapRowPosition(
    dragged: Boolean,
    offsetPx: () -> Float,
): Modifier =
    zIndex(if (dragged) 1f else 0f).graphicsLayer {
        translationY = offsetPx()
        val scale = if (dragged) 1.03f else 1f
        scaleX = scale
        scaleY = scale
    }

/** The handle shows only where there is another map to change places with. */
@Composable
private fun OnlineMapRow(
    source: PhoneOnlineMapSource,
    dragged: Boolean,
    canReorder: Boolean,
    checked: Boolean,
    modifier: Modifier,
) {
    val label = PhoneMapRendererCatalog.onlineSourceLabel(source)
    ListItem(
        headlineContent = { Text(label, maxLines = 1) },
        leadingContent = {
            Box(
                modifier = Modifier.size(48.dp).testTag("online-map-reorder-${source.name}"),
                contentAlignment = Alignment.Center,
            ) {
                if (canReorder) {
                    Icon(
                        Icons.Filled.DragHandle,
                        contentDescription = stringResource(R.string.map_tools_maps_reorder_source, label),
                    )
                }
            }
        },
        trailingContent = { Checkbox(checked = checked, onCheckedChange = null) },
        colors =
            if (dragged) {
                ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
            } else {
                ListItemDefaults.colors()
            },
        shadowElevation = if (dragged) 8.dp else 0.dp,
        modifier = modifier,
    )
}

/** The slot a dragged row would drop into; [fromIndex] stays put until the row passes half a row. */
internal fun phoneOnlineSourceDragTargetIndex(
    fromIndex: Int,
    dragOffsetPx: Float,
    rowPitchPx: Int,
    count: Int,
): Int =
    if (fromIndex < 0 || rowPitchPx <= 0) {
        fromIndex
    } else {
        (fromIndex + (dragOffsetPx / rowPitchPx).roundToInt()).coerceIn(0, count - 1)
    }

/** Rows between the dragged row and its target slide one row toward the dragged row's old slot. */
internal fun phoneOnlineSourceDragShift(
    index: Int,
    fromIndex: Int,
    targetIndex: Int,
): Int =
    when {
        fromIndex < 0 || index == fromIndex -> 0
        fromIndex < targetIndex && index in (fromIndex + 1)..targetIndex -> -1
        targetIndex < fromIndex && index in targetIndex until fromIndex -> 1
        else -> 0
    }
