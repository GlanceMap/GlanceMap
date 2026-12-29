package com.glancemap.glancemapcompanionapp.map.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

// The end grips of the map toolbar: resize at the start, close and reopen at the end. Unused ones show plain dots.

/**
 * Tap cycles the panel size; long-press and drag resizes it (gesture and semantics come from [resizeModifier]).
 * Below full size an up arrow above six dots shows that a tap grows the panel; at full size a down arrow
 * above four dots shows that a tap returns it to the custom size.
 */
@Composable
internal fun MapToolBarResizeGrip(
    description: String,
    resizeModifier: Modifier,
    onCycleSize: () -> Unit,
    tapGrows: Boolean,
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
        MapToolBarGripMark(arrowUp = tapGrows, dotRows = mapToolGripDotRows(opensFull = tapGrows))
    }
}

/**
 * The bar's end grip while a panel is docked: tap always closes the panel; long-press and drag resizes it
 * like the start grip (gesture comes from [resizeModifier]).
 */
@Composable
internal fun MapToolBarCloseGrip(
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
        // Dots first and the arrow below, the start grip's mirror image.
        MapToolBarGripMark(arrowUp = false, arrowBelow = true)
    }
}

/**
 * The bar's end grip once a panel was closed: tap opens that panel again. The arrow turns up in its place, under six
 * dots when the panel comes back at full size ([opensFull]) and four when it comes back at the custom size.
 */
@Composable
internal fun MapToolBarReopenGrip(
    opensFull: Boolean,
    onReopen: () -> Unit,
) {
    val description = stringResource(R.string.map_tool_action_reopen_content_description)
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .clickable(onClick = onReopen, role = Role.Button, interactionSource = null, indication = null)
                .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        MapToolBarGripMark(arrowUp = true, arrowBelow = true, dotRows = mapToolGripDotRows(opensFull))
    }
}

/**
 * What the bar's end grip does: it closes the panel docked to the bar, which [dockedResize] also resizes; with no
 * panel open, it opens the one closed last again.
 */
internal fun mapToolBarEndGripSlot(
    state: MapToolPanelState,
    dockedResize: Modifier?,
    actions: MapToolScaffoldActions,
): (@Composable () -> Unit)? =
    when {
        dockedResize != null -> {
            { MapToolBarCloseGrip(dockedResize, actions.onClose) }
        }
        !state.isOpen && state.lastClosed != null -> {
            { MapToolBarReopenGrip(state.reopensFull, actions.onReopen) }
        }
        else -> null
    }

/** On both grips the dots tell the size a tap leads to: three rows of two for full, two rows for the custom size. */
private fun mapToolGripDotRows(opensFull: Boolean): Int = if (opensFull) FULL_SIZE_DOT_ROWS else CUSTOM_SIZE_DOT_ROWS

private const val FULL_SIZE_DOT_ROWS = 3
private const val CUSTOM_SIZE_DOT_ROWS = 2

/** Grip dots ([dotRows] rows of two), with an optional arrow above them or, with [arrowBelow], under them. */
@Composable
internal fun MapToolBarGripMark(
    arrowUp: Boolean? = null,
    arrowBelow: Boolean = false,
    dotRows: Int = FULL_SIZE_DOT_ROWS,
) {
    val arrow: @Composable () -> Unit = {
        if (arrowUp != null) {
            Icon(
                imageVector = if (arrowUp) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (!arrowBelow) arrow()
        MapToolBarGripDots(dotRows)
        if (arrowBelow) arrow()
    }
}

@Composable
private fun MapToolBarGripDots(rows: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        repeat(rows) {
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
