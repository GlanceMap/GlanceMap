package com.glancemap.glancemapcompanionapp.map

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

// The end slots of the map toolbar: the resize/open grip at the start, the close button or hide grip at the end.

/**
 * Tap cycles the panel size; long-press and drag resizes it (gesture and semantics come from [resizeModifier]).
 * The arrow shows which way a tap moves the panel and the dot rows the size it lands on.
 */
@Composable
internal fun mapToolBarResizeGrip(
    description: String,
    resizeModifier: Modifier,
    onCycleSize: () -> Unit,
    next: MapToolGripNext,
) {
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .then(resizeModifier)
                .clickable(onClick = onCycleSize, role = Role.Button, interactionSource = null, indication = null)
                .semantics { contentDescription = description }
                .testTag("map-tool-resize-handle"),
        contentAlignment = Alignment.Center,
    ) {
        mapToolBarGripMark(arrowUp = next.grows, dotRows = next.dotRows)
    }
}

/**
 * The bar's end grip while a panel is docked: tap always closes the panel; long-press and drag resizes it
 * like the start grip (gesture comes from [resizeModifier]).
 */
@Composable
internal fun mapToolBarCloseGrip(
    resizeModifier: Modifier,
    onClose: () -> Unit,
) {
    val description = stringResource(R.string.common_action_close)
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .then(resizeModifier)
                .clickable(onClick = onClose, role = Role.Button, interactionSource = null, indication = null)
                .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        mapToolBarGripMark(arrowUp = false, dotRows = 2)
    }
}

/** Without a panel: tap or drag up opens the last panel, drag down hides the bar. */
@Composable
internal fun mapToolBarOpenGrip(
    onOpen: () -> Unit,
    onHide: (() -> Unit)?,
    dotRows: Int,
) {
    val description = stringResource(R.string.map_tool_open_panel)
    val hideDescription = stringResource(R.string.map_tool_hide_toolbar)
    val currentOnOpen by rememberUpdatedState(onOpen)
    val currentOnHide by rememberUpdatedState(onHide)
    val threshold = with(LocalDensity.current) { 8.dp.toPx() }
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .pointerInput(threshold) {
                    var distance = 0f
                    var opened = false
                    detectVerticalDragGestures(
                        onDragStart = {
                            distance = 0f
                            opened = false
                        },
                        onDragEnd = { if (!opened && distance >= threshold) currentOnHide?.invoke() },
                        onVerticalDrag = { change, amount ->
                            change.consume()
                            distance += amount
                            // Open as soon as the drag goes up; the panel then resizes from the docked grip.
                            if (!opened && distance <= -threshold) {
                                opened = true
                                currentOnOpen()
                            }
                        },
                    )
                }.clickable(onClick = onOpen, role = Role.Button, interactionSource = null, indication = null)
                .semantics {
                    contentDescription = description
                    currentOnHide?.let { hide ->
                        customActions =
                            listOf(
                                CustomAccessibilityAction(hideDescription) {
                                    hide()
                                    true
                                },
                            )
                    }
                },
        contentAlignment = Alignment.Center,
    ) {
        mapToolBarGripMark(arrowUp = true, dotRows = dotRows)
    }
}

@Composable
internal fun mapToolBarHideGrip(onHide: () -> Unit) {
    val description = stringResource(R.string.map_tool_hide_toolbar)
    val currentOnHide by rememberUpdatedState(onHide)
    val threshold = with(LocalDensity.current) { 8.dp.toPx() }
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .pointerInput(threshold) {
                    var distance = 0f
                    detectVerticalDragGestures(
                        onDragStart = { distance = 0f },
                        onDragEnd = { if (distance >= threshold) currentOnHide() },
                        onVerticalDrag = { change, amount ->
                            change.consume()
                            distance += amount
                        },
                    )
                }.semantics {
                    contentDescription = description
                    customActions =
                        listOf(
                            CustomAccessibilityAction(description) {
                                currentOnHide()
                                true
                            },
                        )
                },
        contentAlignment = Alignment.Center,
    ) {
        mapToolBarGripMark()
    }
}

@Composable
internal fun mapToolBarGripMark(
    arrowUp: Boolean? = null,
    dotRows: Int = 3,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (arrowUp != null) {
            Icon(
                imageVector = if (arrowUp) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        repeat(dotRows) {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(2) {
                    Box(
                        Modifier
                            .size(3.dp)
                            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f), CircleShape),
                    )
                }
            }
        }
    }
}

/** What a tap on the start grip does next: which way the panel moves and how many dot rows its size gets. */
internal data class MapToolGripNext(
    val grows: Boolean,
    val dotRows: Int,
)
