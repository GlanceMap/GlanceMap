@file:Suppress(
    "TooManyFunctions",
) // The panel keeps the small creation and modification panels beside their chooser.

package com.glancemap.glancemapcompanionapp.map.routetools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.controls.labelResource
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxItem
import com.glancemap.glancemapcompanionapp.map.offline.bundle.labelResource
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.storage.labelResource

@Composable
@Suppress("LongMethod") // Compose entry point keeps the GPX panel's state and actions together.
internal fun PhoneRouteToolsPanel(
    state: PhoneRouteToolsUiState,
    currentLocationAvailable: Boolean,
    actions: PhoneRouteToolsActions,
) {
    if (!state.isOpen) return
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
    ) {
        actions.onPlanAcrossDays?.let { onPlan ->
            OutlinedButton(onClick = onPlan, enabled = !state.isRouting, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.stage_plan_across_days))
            }
        }
        PhoneRouteBackendSelector(state.onlineRouting, actions.onOnlineRouting)
        PhoneRouteToolKindSelector(
            selected = state.toolKind,
            canModify = state.editableRoutes.any(PhoneMapGpxItem::isEditable),
            onSelected = actions.onChooseToolKind,
        )
        // A route to extend brings its own choice, shown on the map card that follows.
        if (state.mode != PhoneRouteCreationMode.EXTEND_ROUTE_TO_DESTINATION) {
            PhoneRouteActivityChoice(state, onActivity = actions.onActivity)
        }
        when (state.mode) {
            PhoneRouteCreationMode.EXTEND_ROUTE_TO_DESTINATION -> RouteToolsExtend(state, actions)
            PhoneRouteCreationMode.COORDINATES -> RouteToolsCoordinates(state, currentLocationAvailable, actions)
            PhoneRouteCreationMode.MODIFY_ROUTE -> RouteToolsModify(state, actions)
            // Built on the map, so this panel closes.
            PhoneRouteCreationMode.CURRENT_TO_DESTINATION,
            PhoneRouteCreationMode.POINT_A_TO_B,
            PhoneRouteCreationMode.MULTI_POINT_CHAIN,
            null,
            -> Unit
        }
        state.message?.let { message ->
            Spacer(modifier = Modifier.height(12.dp))
            Text(message)
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(onClick = actions.onDismiss, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.common_action_cancel))
        }
    }
}

@Composable
private fun PhoneRouteBackendSelector(
    online: Boolean,
    onOnlineChange: (Boolean) -> Unit,
) {
    val label = stringResource(R.string.phone_route_routing_mode)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                stringResource(
                    if (online) R.string.phone_route_online_title else R.string.phone_route_offline_title,
                ),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                stringResource(
                    if (online) R.string.phone_route_online_description else R.string.phone_route_offline_description,
                ),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Switch(
            modifier = Modifier.semantics { contentDescription = label },
            checked = online,
            onCheckedChange = onOnlineChange,
        )
    }
    Spacer(modifier = Modifier.height(8.dp))
}

@Composable
private fun PhoneRouteToolKindSelector(
    selected: PhoneRouteToolKind,
    canModify: Boolean,
    onSelected: (PhoneRouteToolKind) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (selected == PhoneRouteToolKind.CREATE) {
            Button(
                onClick = { onSelected(PhoneRouteToolKind.CREATE) },
                modifier = Modifier.weight(1f),
            ) {
                Text(stringResource(R.string.map_route_tools_create_mode))
            }
        } else {
            OutlinedButton(
                onClick = { onSelected(PhoneRouteToolKind.CREATE) },
                modifier = Modifier.weight(1f),
            ) {
                Text(stringResource(R.string.map_route_tools_create_mode))
            }
        }
        if (selected == PhoneRouteToolKind.MODIFY) {
            Button(
                onClick = { onSelected(PhoneRouteToolKind.MODIFY) },
                enabled = canModify,
                modifier = Modifier.weight(1f),
            ) {
                Text(stringResource(R.string.map_route_tools_modify_mode))
            }
        } else {
            OutlinedButton(
                onClick = { onSelected(PhoneRouteToolKind.MODIFY) },
                enabled = canModify,
                modifier = Modifier.weight(1f),
            ) {
                Text(stringResource(R.string.map_route_tools_modify_mode))
            }
        }
    }
}

/** Choosing the GPX closes the panel; its destination is then placed on the map. */
@Composable
private fun RouteToolsExtend(
    state: PhoneRouteToolsUiState,
    actions: PhoneRouteToolsActions,
) {
    Text(stringResource(R.string.map_route_tools_extend_hint))
    RouteToolsRouteList(state, actions.onSelectRoute)
}

/** As when adding a POI: number keyboards may lack the minus sign of southern and western coordinates. */
internal val coordinateKeyboard = KeyboardOptions(keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false)

@Composable
private fun RouteToolsCoordinates(
    state: PhoneRouteToolsUiState,
    currentLocationAvailable: Boolean,
    actions: PhoneRouteToolsActions,
) {
    Text(stringResource(R.string.map_route_tools_coordinates_hint))
    OutlinedTextField(
        value = state.coordinateLatitude,
        onValueChange = { latitude ->
            actions.onCoordinatesChanged(latitude, state.coordinateLongitude)
        },
        label = { Text(stringResource(R.string.map_route_tools_latitude)) },
        keyboardOptions = coordinateKeyboard,
        singleLine = true,
        enabled = !state.isRouting,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = state.coordinateLongitude,
        onValueChange = { longitude ->
            actions.onCoordinatesChanged(state.coordinateLatitude, longitude)
        },
        label = { Text(stringResource(R.string.map_route_tools_longitude)) },
        keyboardOptions = coordinateKeyboard,
        singleLine = true,
        enabled = !state.isRouting,
        modifier = Modifier.fillMaxWidth(),
    )
    if (!currentLocationAvailable) {
        Text(stringResource(R.string.map_route_tools_current_location_missing))
    }
    if (state.coordinateLatitude.isNotBlank() || state.coordinateLongitude.isNotBlank()) {
        OutlinedButton(onClick = actions.onResetMapPoints, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.map_route_tools_reset_coordinates))
        }
    }
    RouteToolsCreateButton(
        enabled =
            currentLocationAvailable &&
                state.coordinateLatitude.isNotBlank() &&
                state.coordinateLongitude.isNotBlank() &&
                !state.isRouting,
        isRouting = state.isRouting,
        onClick = actions.onCreate,
        label = R.string.map_route_tools_create,
    )
}

@Composable
private fun RouteToolsModify(
    state: PhoneRouteToolsUiState,
    actions: PhoneRouteToolsActions,
) {
    Text(stringResource(R.string.map_route_tools_modify_hint))
    PhoneRouteModificationMode.entries.forEach { mode ->
        OutlinedButton(
            onClick = { actions.onSelectModificationMode(mode) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                if (mode == state.modificationMode) {
                    "✓ ${stringResource(mode.labelResource())}"
                } else {
                    stringResource(mode.labelResource())
                },
            )
        }
    }
    RouteToolsRouteList(state, actions.onSelectRoute)
    Text(stringResource(state.modificationSelectionMessage()))
    if (state.pointA != null || state.pointB != null || state.destination != null) {
        OutlinedButton(onClick = actions.onResetMapPoints, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.map_route_tools_reset_points))
        }
    }
    RouteToolsCreateButton(
        enabled = state.isReadyForModification() && !state.isRouting,
        isRouting = state.isRouting,
        onClick = actions.onCreate,
        label = R.string.map_route_tools_save_modified,
    )
}

@Composable
private fun RouteToolsRouteList(
    state: PhoneRouteToolsUiState,
    onSelectRoute: (String) -> Unit,
) {
    val routes = state.editableRoutes.filter(PhoneMapGpxItem::isEditable)
    if (routes.isEmpty()) {
        Text(stringResource(R.string.map_route_tools_no_routes))
    } else {
        routes.forEach { route ->
            OutlinedButton(
                onClick = { onSelectRoute(route.id) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    if (route.id == state.selectedRouteId) {
                        "✓ ${route.displayName}"
                    } else {
                        route.displayName
                    },
                )
            }
        }
    }
}

@Composable
private fun RouteToolsCreateButton(
    enabled: Boolean,
    isRouting: Boolean,
    onClick: () -> Unit,
    label: Int,
) {
    Spacer(modifier = Modifier.height(12.dp))
    Button(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(if (isRouting) R.string.map_route_tools_routing else label))
    }
}

private fun PhoneRouteModificationMode.labelResource(): Int =
    when (this) {
        PhoneRouteModificationMode.RESHAPE_ROUTE -> R.string.map_route_tools_reshape_route
        PhoneRouteModificationMode.REPLACE_SECTION_A_TO_B -> R.string.map_route_tools_replace_section
        PhoneRouteModificationMode.KEEP_ONLY_A_TO_B -> R.string.map_route_tools_keep_section
        PhoneRouteModificationMode.TRIM_START_TO_HERE -> R.string.map_route_tools_change_start
        PhoneRouteModificationMode.TRIM_END_FROM_HERE -> R.string.map_route_tools_change_end
        PhoneRouteModificationMode.REVERSE_GPX -> R.string.map_route_tools_reverse_gpx
    }

@Suppress("CyclomaticComplexMethod") // Each modification mode exposes a distinct selection prerequisite.
private fun PhoneRouteToolsUiState.modificationSelectionMessage(): Int =
    when (modificationMode) {
        PhoneRouteModificationMode.RESHAPE_ROUTE ->
            when {
                selectedRouteId == null -> R.string.map_route_tools_route_missing
                pointA == null -> R.string.map_route_tools_reshape_anchor_missing
                destination == null -> R.string.map_route_tools_reshape_bend_missing
                else -> R.string.map_route_tools_points_selected
            }

        PhoneRouteModificationMode.REPLACE_SECTION_A_TO_B,
        PhoneRouteModificationMode.KEEP_ONLY_A_TO_B,
        ->
            when {
                selectedRouteId == null -> R.string.map_route_tools_route_missing
                pointA == null -> R.string.map_route_tools_point_a_missing
                pointB == null -> R.string.map_route_tools_point_b_missing
                else -> R.string.map_route_tools_points_selected
            }

        PhoneRouteModificationMode.TRIM_START_TO_HERE ->
            when {
                selectedRouteId == null -> R.string.map_route_tools_route_missing
                pointA == null -> R.string.map_route_tools_new_start_missing
                else -> R.string.map_route_tools_point_selected
            }

        PhoneRouteModificationMode.TRIM_END_FROM_HERE ->
            when {
                selectedRouteId == null -> R.string.map_route_tools_route_missing
                pointB == null -> R.string.map_route_tools_new_end_missing
                else -> R.string.map_route_tools_point_selected
            }

        PhoneRouteModificationMode.REVERSE_GPX ->
            if (selectedRouteId == null) {
                R.string.map_route_tools_route_missing
            } else {
                R.string.map_route_tools_reverse_ready
            }
    }

private fun PhoneRouteToolsUiState.isReadyForModification(): Boolean =
    selectedRouteId != null &&
        when (modificationMode) {
            PhoneRouteModificationMode.RESHAPE_ROUTE -> pointA != null && destination != null
            PhoneRouteModificationMode.REPLACE_SECTION_A_TO_B,
            PhoneRouteModificationMode.KEEP_ONLY_A_TO_B,
            -> pointA != null && pointB != null

            PhoneRouteModificationMode.TRIM_START_TO_HERE -> pointA != null
            PhoneRouteModificationMode.TRIM_END_FROM_HERE -> pointB != null
            PhoneRouteModificationMode.REVERSE_GPX -> true
        }

internal data class PhoneRouteToolsActions(
    val onChooseToolKind: (PhoneRouteToolKind) -> Unit,
    val onOnlineRouting: (Boolean) -> Unit,
    val onActivity: (PhoneActivityProfile) -> Unit,
    val onSelectModificationMode: (PhoneRouteModificationMode) -> Unit,
    val onSelectRoute: (String) -> Unit,
    val onCoordinatesChanged: (String, String) -> Unit,
    val onResetMapPoints: () -> Unit,
    val onCreate: () -> Unit,
    val onOpenSettings: () -> Unit,
    val onDismiss: () -> Unit,
    val onPlanAcrossDays: (() -> Unit)? = null,
)
