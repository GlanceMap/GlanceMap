package com.glancemap.glancemapcompanionapp.map.routetools

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.camera.LocalPhoneMapVisibleArea
import com.glancemap.glancemapcompanionapp.map.guidance.phoneRouteStats
import com.glancemap.glancemapcompanionapp.map.layers.summary
import com.glancemap.glancemapcompanionapp.map.overlays.LocalPhoneMapTopOverlays
import com.glancemap.glancemapcompanionapp.map.poi.PHONE_ROUTE_TOOLS_MAX_CHAIN_POINTS
import com.glancemap.glancemapcompanionapp.map.poi.canUndoLastMapPoint
import com.glancemap.glancemapcompanionapp.map.poi.pointSelectionPhase
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapCardHeader
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapCardStyle
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapFloatingCard
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPlaceActionRow
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPopupAction
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPopupStatColumn
import com.glancemap.glancemapcompanionapp.map.popups.phoneMapResultCardPlacement
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.tools.LocalMapToolPanelEndInset
import com.glancemap.glancemapcompanionapp.map.tools.icon
import com.glancemap.glancemapcompanionapp.map.tools.mapToolBarClearance

// Building a route on the map: a small card at the top, three buttons at the bottom, options only on request.

@Composable
internal fun BoxScope.PhoneRouteBuilderCard(
    state: PhoneRouteToolsUiState,
    isMetric: Boolean,
    currentLocationAvailable: Boolean,
    actions: PhoneRouteBuilderActions,
) {
    PhoneMapFloatingCard(
        alignment = Alignment.TopCenter,
        modifier = Modifier.phoneMapResultCardPlacement().testTag("route-builder-card"),
        style = PhoneMapCardStyle(verticalSpacing = 2, contentPadding = 8, cornerRadius = 16),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                RouteBuilderModeMenu(state, actions)
                PhoneRouteActivityMenu(state, actions.onActivity)
            }
            if (state.draft?.isUpdating == true) {
                CircularProgressIndicator(Modifier.padding(horizontal = 8.dp).size(16.dp), strokeWidth = 2.dp)
            }
            RouteBuilderIcon(
                Icons.Filled.Settings,
                R.string.route_builder_options,
                actions.onOpenSettings,
                !state.isRouting,
            )
            if (state.canUndoLastMapPoint()) {
                RouteBuilderIcon(
                    Icons.Filled.Delete,
                    R.string.map_route_tools_clear_points_content_description,
                    actions.onDelete,
                    !state.isRouting,
                )
            }
            RouteBuilderIcon(Icons.Filled.Close, R.string.common_action_close, actions.onClose, !state.isRouting)
        }
        RouteBuilderStatus(state, isMetric, currentLocationAvailable, actions)
    }
}

@Composable
private fun RouteBuilderIcon(
    icon: ImageVector,
    @StringRes description: Int,
    onClick: () -> Unit,
    enabled: Boolean,
) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(40.dp)) {
        Icon(icon, contentDescription = stringResource(description), modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun RouteBuilderStatus(
    state: PhoneRouteToolsUiState,
    isMetric: Boolean,
    currentLocationAvailable: Boolean,
    actions: PhoneRouteBuilderActions,
) {
    val draft = state.draft
    val problem = state.message ?: draft?.error
    val summary = draft?.summary
    // Routing files are missing and Online routing is off: offer it once, like live routing.
    val offerOnline = state.message == null && draft?.missingRoutingData == true && !state.onlineRouting
    when {
        offerOnline -> RouteBuilderMissingFilesOffer(actions)
        problem != null ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                RouteBuilderText(problem, Modifier.weight(1f), isProblem = true)
                if (draft?.error != null) {
                    TextButton(onClick = actions.onRetry) { Text(stringResource(R.string.route_builder_retry)) }
                }
            }
        summary != null ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                phoneRouteStats(summary, isMetric).forEach { PhoneMapPopupStatColumn(it, Modifier.weight(1f)) }
            }
        draft?.isUpdating == true -> RouteBuilderText(stringResource(R.string.map_route_tools_preview_updating))
        else -> {
            val hint = stringResource(state.builderHintResource(currentLocationAvailable))
            val type = routeTypeResource(state.activity, state.options.preset)?.let { stringResource(it) }
            RouteBuilderText(listOfNotNull(type, hint).joinToString(" · "))
        }
    }
    if (state.chainPoints.size >= PHONE_ROUTE_TOOLS_MAX_CHAIN_POINTS) {
        RouteBuilderText(stringResource(R.string.route_builder_point_limit, PHONE_ROUTE_TOOLS_MAX_CHAIN_POINTS))
    }
}

@Composable
internal fun RouteBuilderText(
    text: String,
    modifier: Modifier = Modifier,
    isProblem: Boolean = false,
) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = if (isProblem) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier =
            modifier
                .padding(horizontal = 12.dp)
                .padding(bottom = 4.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** Undo, add and save, just above the map mode button. Add stays on the map's centre line, under the crosshair. */
@Composable
internal fun BoxScope.PhoneRouteBuilderControls(
    state: PhoneRouteToolsUiState,
    toolbarHeight: Dp,
    actions: PhoneRouteBuilderActions,
) {
    val topCardBottomPx = LocalPhoneMapTopOverlays.current.lowestBottomPx
    val mapShortenedByPanel = LocalPhoneMapVisibleArea.current.panelBelow
    val barClearance = mapToolBarClearance(toolbarHeight)
    val controlsBottom = barClearance.bottom + ROUTE_BUILDER_ABOVE_MODE_BUTTON
    BoxWithConstraints(Modifier.matchParentSize()) {
        val fits =
            with(LocalDensity.current) {
                routeBuilderControlsFit(
                    mapShortenedByPanel = mapShortenedByPanel,
                    mapHeightPx = constraints.maxHeight.toFloat(),
                    controlsBottomPx = controlsBottom.toPx(),
                    controlsHeightPx = ROUTE_BUILDER_CONTROLS_HEIGHT.toPx(),
                    topCardBottomPx = topCardBottomPx,
                )
            }
        val endInset = LocalMapToolPanelEndInset.current + barClearance.end
        if (fits) RouteBuilderControlsRow(state, endInset, controlsBottom, actions)
    }
}

@Composable
private fun BoxScope.RouteBuilderControlsRow(
    state: PhoneRouteToolsUiState,
    endInset: Dp,
    controlsBottom: Dp,
    actions: PhoneRouteBuilderActions,
) {
    Row(
        modifier =
            Modifier
                .align(Alignment.BottomCenter)
                // Beside a half-screen panel or bar, so Add stays above the centre button.
                .padding(end = endInset)
                .padding(start = 12.dp, end = 12.dp, bottom = controlsBottom)
                .fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            FilledTonalIconButton(
                onClick = actions.onUndo,
                enabled = state.canUndoLastMapPoint() && !state.isRouting,
                modifier = Modifier.size(48.dp).testTag("route-builder-undo"),
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Undo,
                    contentDescription = stringResource(R.string.map_route_tools_undo_point_content_description),
                )
            }
        }
        FilledIconButton(
            onClick = actions.onAddPoint,
            enabled = state.pointSelectionPhase() != null,
            shape = CircleShape,
            modifier = Modifier.size(60.dp).testTag("route-builder-add"),
        ) {
            Icon(
                Icons.Filled.Add,
                contentDescription = stringResource(R.string.route_builder_add_point),
                modifier = Modifier.size(30.dp),
            )
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            RouteBuilderSaveButton(state, actions.onSave)
        }
    }
}

@Composable
private fun RouteBuilderSaveButton(
    state: PhoneRouteToolsUiState,
    onSave: () -> Unit,
) {
    Button(
        onClick = onSave,
        enabled = state.canSaveFromMap(),
        contentPadding = PaddingValues(horizontal = 12.dp),
        modifier = Modifier.heightIn(min = 48.dp).testTag("route-builder-save"),
    ) {
        if (state.isRouting) {
            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
        } else {
            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(8.dp))
        Text(
            stringResource(if (state.isRouting) R.string.route_builder_saving else R.string.route_builder_save),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun PhoneRouteDiscardDialog(
    onDiscard: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.route_builder_discard_title)) },
        text = { Text(stringResource(R.string.route_builder_discard_message)) },
        confirmButton = {
            TextButton(onClick = onDiscard) { Text(stringResource(R.string.route_builder_discard)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) }
        },
    )
}

/** Confirms a saved route and offers what usually comes next. */
@Composable
internal fun BoxScope.PhoneRouteSavedCard(
    routeName: String?,
    onRename: (() -> Unit)?,
    onOpenHike: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    PhoneMapFloatingCard(
        alignment = Alignment.TopCenter,
        modifier =
            Modifier
                .phoneMapResultCardPlacement()
                .semantics { liveRegion = LiveRegionMode.Polite }
                .testTag("route-saved-card"),
        style = PhoneMapCardStyle(verticalSpacing = 8, contentPadding = 12, cornerRadius = 16),
    ) {
        PhoneMapCardHeader(
            icon = Icons.Filled.Check,
            title = stringResource(R.string.route_builder_saved),
            subtitle = routeName,
            onDismiss = onDismiss,
            compact = true,
        )
        PhoneMapPlaceActionRow(
            actions =
                listOfNotNull(
                    onRename?.let { PhoneMapPopupAction(stringResource(R.string.route_builder_rename), it) },
                ),
            primary = onOpenHike?.let { PhoneMapPopupAction(stringResource(R.string.library_open_in_activity), it) },
        )
    }
}

/** Clears the map mode button below: its 8 dp gap above the toolbar, its 48 dp touch target and 8 dp more. */
private val ROUTE_BUILDER_ABOVE_MODE_BUTTON = 64.dp

/** The add button's height: the tallest of the three buttons. */
private val ROUTE_BUILDER_CONTROLS_HEIGHT = 60.dp

/**
 * Whether the buttons are shown. A tool panel below the map leaves a short strip, where the buttons would cover
 * the top card; they wait until the panel closes. A full-height map always keeps them.
 */
internal fun routeBuilderControlsFit(
    mapShortenedByPanel: Boolean,
    mapHeightPx: Float,
    controlsBottomPx: Float,
    controlsHeightPx: Float,
    topCardBottomPx: Float?,
): Boolean {
    val controlsTopPx = mapHeightPx - controlsBottomPx - controlsHeightPx
    return !mapShortenedByPanel || topCardBottomPx == null || topCardBottomPx <= controlsTopPx
}

// What the route builder's card and buttons can do.

internal data class PhoneRouteBuilderActions(
    val onAddPoint: () -> Unit,
    val onUndo: () -> Unit,
    val onSave: () -> Unit,
    val onRetry: () -> Unit,
    /** Turns Online routing on from the offer shown when routing files are missing, and routes again. */
    val onGoOnline: () -> Unit,
    /** Opens the offline download dialog with routing ticked; null once opened, so Retry shows instead. */
    val onDownloadFiles: (() -> Unit)?,
    val onDelete: () -> Unit,
    val onClose: () -> Unit,
    val onChooseMode: (PhoneRouteCreationMode) -> Unit,
    val onActivity: (PhoneActivityProfile) -> Unit,
    val onPlanAcrossDays: (() -> Unit)?,
    /** Settings > GPX creation, in the bottom panel beside the route. */
    val onOpenSettings: () -> Unit,
    val onReturnToStart: () -> Unit,
    val onReverse: () -> Unit,
)
