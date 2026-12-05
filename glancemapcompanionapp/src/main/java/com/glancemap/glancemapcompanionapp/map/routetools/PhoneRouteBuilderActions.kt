package com.glancemap.glancemapcompanionapp.map.routetools

// What the route builder's card, buttons and options sheet can do.

internal data class PhoneRouteBuilderActions(
    val onAddPoint: () -> Unit,
    val onUndo: () -> Unit,
    val onSave: () -> Unit,
    val onRetry: () -> Unit,
    val onDelete: () -> Unit,
    val onClose: () -> Unit,
    val onChooseMode: (PhoneRouteCreationMode) -> Unit,
    val onPlanAcrossDays: (() -> Unit)?,
    val onOpenOptions: () -> Unit,
)

internal data class PhoneRouteOptionsActions(
    val onOptions: (PhoneRouteOptions) -> Unit,
    val onOnlineRouting: (Boolean) -> Unit,
    val onReturnToStart: () -> Unit,
    val onReverse: () -> Unit,
    val onOpenSettings: () -> Unit,
    val onDismiss: () -> Unit,
)
