package com.glancemap.glancemapcompanionapp.map.routetools

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxItem
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.poi.undoLastMapPoint
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.MapToolFeatureSettingsSection
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import com.glancemap.trailcore.geo.GeoPoint

// Connects the route builder to the map screen. Kept apart from CompanionMapScreen, which is at the JVM method limit.

/** What the builder needs from the map screen around it. */
internal data class PhoneRouteBuilderScreen(
    val state: PhoneRouteToolsUiState,
    val gpxItems: List<PhoneMapGpxItem>,
    val gpxSettings: PhoneMapGpxSettings,
    val generalSettings: PhoneGeneralSettings,
    val currentLocation: GeoPoint?,
    val panelOpen: Boolean,
)

internal data class PhoneRouteBuilderScreenActions(
    val onAddPoint: () -> Unit,
    val onOpenPanel: () -> Unit,
    val onOpenSettings: () -> Unit,
    val onDismiss: () -> Unit,
    val onCreate: () -> Unit,
    val onPlanAcrossDays: (() -> Unit)?,
    /** Opens the map's offline download dialog (maps, routing and elevation for an area). */
    val onDownloadFiles: () -> Unit,
)

/** The discard question, shared by the card, the buttons and Back. */
@Stable
internal class PhoneRouteBuilderController(
    val viewModel: PhoneRouteToolsViewModel,
) {
    var pendingDiscard by mutableStateOf<(() -> Unit)?>(null)

    /** The download dialog was opened from the missing-files offer; Retry then routes with the new files. */
    private var downloadOpened by mutableStateOf(false)

    /** Runs [action] at once, or after the user confirms losing the points. */
    fun confirmDiscard(action: () -> Unit) {
        if (viewModel.uiState.value.hasDraftToLose()) pendingDiscard = action else action()
    }

    fun close(onDismiss: () -> Unit) {
        if (!viewModel.uiState.value.isRouting) confirmDiscard(onDismiss)
    }

    fun actions(screen: PhoneRouteBuilderScreenActions) =
        PhoneRouteBuilderActions(
            onAddPoint = screen.onAddPoint,
            onUndo = viewModel::undoLastMapPoint,
            onSave = screen.onCreate,
            onRetry = {
                downloadOpened = false
                viewModel.retryDraft()
            },
            onGoOnline = { viewModel.setOnlineRouting(true) },
            onDownloadFiles =
                if (downloadOpened) {
                    null
                } else {
                    {
                        downloadOpened = true
                        screen.onDownloadFiles()
                    }
                },
            onDelete = { confirmDiscard(viewModel::resetMapPoints) },
            onClose = { close(screen.onDismiss) },
            onChooseMode = { mode ->
                confirmDiscard {
                    viewModel.chooseMode(mode)
                    if (mode.startsInPanel()) screen.onOpenPanel()
                }
            },
            onActivity = viewModel::chooseActivity,
            onPlanAcrossDays = screen.onPlanAcrossDays?.let { onPlan -> { confirmDiscard(onPlan) } },
            onOpenSettings = screen.onOpenSettings,
            onReturnToStart = viewModel::returnToStart,
            onReverse = viewModel::reverseDraft,
        )
}

/**
 * Keeps the draft up to date with the map screen, and decides when the GPX tools panel is needed: opening
 * GPX tools from anywhere starts on the map, and the panel is only for choosing a GPX or typing.
 */
@Composable
internal fun PhoneRouteBuilderEffects(
    viewModel: PhoneRouteToolsViewModel,
    screen: PhoneRouteBuilderScreen,
    onClosePanel: () -> Unit,
    onLeft: () -> Unit,
) {
    val currentScreen by rememberUpdatedState(screen)
    val currentOnClosePanel by rememberUpdatedState(onClosePanel)
    val currentOnLeft by rememberUpdatedState(onLeft)
    LaunchedEffect(screen.gpxSettings) {
        viewModel.updatePacing(screen.gpxSettings)
    }
    LaunchedEffect(screen.gpxItems, screen.state.isOpen) {
        viewModel.updateEditableRoutes(screen.gpxItems)
    }
    LaunchedEffect(screen.currentLocation) {
        screen.currentLocation?.let(viewModel::updateCurrentLocation)
    }
    LaunchedEffect(screen.panelOpen) {
        if (!screen.panelOpen) return@LaunchedEffect
        val editRouteId = PhoneRouteEditRequest.take()
        if (editRouteId != null) {
            viewModel.startEditing(currentScreen.gpxItems, editRouteId)
        } else if (!viewModel.uiState.value.isOpen) {
            viewModel.openBuilder(currentScreen.gpxItems)
        }
    }
    LaunchedEffect(screen.panelOpen, screen.state.isOpen, screen.state.isMapBuilder()) {
        val state = viewModel.uiState.value
        when (phoneRoutePanelAction(screen.panelOpen, state)) {
            PhoneRoutePanelAction.CLOSE_PANEL -> currentOnClosePanel()
            PhoneRoutePanelAction.LEAVE -> {
                viewModel.cancel()
                currentOnLeft()
            }
            PhoneRoutePanelAction.NONE -> Unit
        }
    }
}

internal enum class PhoneRoutePanelAction { NONE, CLOSE_PANEL, LEAVE }

/**
 * The card's gear: Settings > GPX creation in the bottom panel, under the route still on the map. Back returns
 * to the map.
 */
internal fun PhoneMapUiState.openGpxCreationSettings(): PhoneMapUiState {
    val creation = MapToolFeatureSettingsSection.GPX_TOOLS
    return openFeatureSettings(MapTool.GPX, creation)
}

/** A route on the map needs no panel and survives one closing; the other modes live in the panel. */
internal fun phoneRoutePanelAction(
    panelOpen: Boolean,
    state: PhoneRouteToolsUiState,
): PhoneRoutePanelAction =
    when {
        panelOpen && state.isMapBuilder() -> PhoneRoutePanelAction.CLOSE_PANEL
        !panelOpen && state.isOpen && !state.isMapBuilder() -> PhoneRoutePanelAction.LEAVE
        else -> PhoneRoutePanelAction.NONE
    }

@Composable
internal fun BoxScope.PhoneRouteBuilderOverlay(
    controller: PhoneRouteBuilderController,
    screen: PhoneRouteBuilderScreen,
    screenActions: PhoneRouteBuilderScreenActions,
    /** False while a place, measurement or search card uses the same spot. */
    showCard: Boolean,
    toolbarHeight: Dp,
) {
    val state = screen.state
    val viewModel = controller.viewModel
    val actions = controller.actions(screenActions)
    if (showCard) {
        PhoneRouteBuilderCard(
            state = state,
            isMetric = screen.generalSettings.isMetric,
            currentLocationAvailable = screen.currentLocation != null,
            actions = actions,
        )
    }
    PhoneRouteBuilderControls(state = state, toolbarHeight = toolbarHeight, actions = actions)
    controller.pendingDiscard?.let { discard ->
        PhoneRouteDiscardDialog(
            onDiscard = {
                controller.pendingDiscard = null
                discard()
            },
            onDismiss = { controller.pendingDiscard = null },
        )
    }
}

/** Shown once a route is saved, until it is dismissed or the next route is started. */
@Composable
internal fun BoxScope.PhoneRouteSavedMessage(
    viewModel: PhoneRouteToolsViewModel,
    state: PhoneRouteToolsUiState,
    gpxItems: List<PhoneMapGpxItem>,
    onRename: (PhoneMapGpxItem) -> Unit,
    onOpenHike: ((PhoneMapGpxItem) -> Unit)?,
) {
    if (state.isOpen || state.message == null) return
    val saved = gpxItems.firstOrNull { it.id == state.savedRouteId }
    val dismissThen: (() -> Unit) -> () -> Unit = { next ->
        {
            viewModel.dismissMessage()
            next()
        }
    }
    PhoneRouteSavedCard(
        routeName = saved?.displayName,
        onRename = saved?.let { item -> dismissThen { onRename(item) } },
        onOpenHike = saved?.let { item -> onOpenHike?.let { open -> dismissThen { open(item) } } },
        onDismiss = viewModel::dismissMessage,
    )
}
