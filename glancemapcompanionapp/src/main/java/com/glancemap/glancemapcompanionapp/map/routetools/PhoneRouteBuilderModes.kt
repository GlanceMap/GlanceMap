package com.glancemap.glancemapcompanionapp.map.routetools

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxItem

@Composable
internal fun RowScope.RouteBuilderModeMenu(
    state: PhoneRouteToolsUiState,
    actions: PhoneRouteBuilderActions,
) {
    var expanded by remember { mutableStateOf(false) }
    val modeName = stringResource(state.mode.shortNameResource())
    val title =
        if (state.mode == PhoneRouteCreationMode.MULTI_POINT_CHAIN && state.chainPoints.isNotEmpty()) {
            stringResource(R.string.route_builder_mode_with_points, modeName, state.chainPoints.size)
        } else {
            modeName
        }
    Box(Modifier.weight(1f, fill = false)) {
        TextButton(
            onClick = { expanded = true },
            enabled = !state.isRouting,
            contentPadding = PaddingValues(start = 12.dp, end = 4.dp),
            modifier = Modifier.testTag("route-builder-mode"),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Icon(
                Icons.Filled.ArrowDropDown,
                contentDescription = stringResource(R.string.route_builder_change_mode),
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            RouteBuilderModeItems(state, actions) { expanded = false }
        }
    }
}

@Composable
private fun RouteBuilderModeItems(
    state: PhoneRouteToolsUiState,
    actions: PhoneRouteBuilderActions,
    onDone: () -> Unit,
) {
    val canEdit = state.editableRoutes.any(PhoneMapGpxItem::isEditable)
    routeBuilderMenuModes.forEach { mode ->
        val needsRoute =
            mode == PhoneRouteCreationMode.EXTEND_ROUTE_TO_DESTINATION ||
                mode == PhoneRouteCreationMode.MODIFY_ROUTE
        DropdownMenuItem(
            text = { Text(stringResource(mode.menuNameResource())) },
            enabled = canEdit || !needsRoute,
            trailingIcon =
                if (mode == state.mode) {
                    { Icon(Icons.Filled.Check, contentDescription = null) }
                } else {
                    null
                },
            onClick = {
                onDone()
                // Choosing Extend again picks another GPX.
                if (mode != state.mode || needsRoute) actions.onChooseMode(mode)
            },
        )
    }
    if (state.mode == PhoneRouteCreationMode.MULTI_POINT_CHAIN) RouteShapeItems(state, actions, onDone)
    actions.onPlanAcrossDays?.let { onPlan ->
        DropdownMenuItem(
            text = { Text(stringResource(R.string.stage_plan_across_days)) },
            onClick = {
                onDone()
                onPlan()
            },
        )
    }
}

/** Changes to the shape of a multi-point route, below the modes. */
@Composable
private fun RouteShapeItems(
    state: PhoneRouteToolsUiState,
    actions: PhoneRouteBuilderActions,
    onDone: () -> Unit,
) {
    HorizontalDivider()
    DropdownMenuItem(
        text = { Text(stringResource(R.string.route_builder_return_to_start)) },
        enabled = state.chainPoints.canReturnToStart(),
        onClick = {
            onDone()
            actions.onReturnToStart()
        },
        modifier = Modifier.testTag("route-builder-return-to-start"),
    )
    DropdownMenuItem(
        text = { Text(stringResource(R.string.route_builder_reverse)) },
        enabled = state.chainPoints.size >= 2,
        onClick = {
            onDone()
            actions.onReverse()
        },
        modifier = Modifier.testTag("route-builder-reverse"),
    )
}

internal val routeBuilderMenuModes =
    listOf(
        PhoneRouteCreationMode.MULTI_POINT_CHAIN,
        PhoneRouteCreationMode.CURRENT_TO_DESTINATION,
        PhoneRouteCreationMode.POINT_A_TO_B,
        PhoneRouteCreationMode.EXTEND_ROUTE_TO_DESTINATION,
        PhoneRouteCreationMode.COORDINATES,
        PhoneRouteCreationMode.MODIFY_ROUTE,
    )

/** These modes pick a route or type coordinates in the GPX tools panel first. */
internal fun PhoneRouteCreationMode.startsInPanel(): Boolean =
    this == PhoneRouteCreationMode.EXTEND_ROUTE_TO_DESTINATION ||
        this == PhoneRouteCreationMode.COORDINATES ||
        this == PhoneRouteCreationMode.MODIFY_ROUTE

@StringRes
internal fun PhoneRouteToolsUiState.builderHintResource(currentLocationAvailable: Boolean): Int =
    when (mode) {
        PhoneRouteCreationMode.CURRENT_TO_DESTINATION ->
            if (destination != null && origin == null && !currentLocationAvailable) {
                R.string.route_builder_waiting_for_location
            } else {
                R.string.route_builder_place_destination
            }
        PhoneRouteCreationMode.POINT_A_TO_B ->
            if (pointA == null) R.string.route_builder_place_start else R.string.route_builder_place_end
        PhoneRouteCreationMode.MULTI_POINT_CHAIN ->
            if (chainPoints.isEmpty()) R.string.route_builder_place_start else R.string.route_builder_place_next
        else -> R.string.route_builder_place_destination
    }

@StringRes
private fun PhoneRouteCreationMode?.shortNameResource(): Int =
    when (this) {
        PhoneRouteCreationMode.CURRENT_TO_DESTINATION -> R.string.route_builder_mode_destination
        PhoneRouteCreationMode.POINT_A_TO_B -> R.string.route_builder_mode_point_a_to_b
        PhoneRouteCreationMode.EXTEND_ROUTE_TO_DESTINATION -> R.string.route_builder_mode_extend
        else -> R.string.route_builder_mode_multi_point
    }

@StringRes
private fun PhoneRouteCreationMode.menuNameResource(): Int =
    when (this) {
        PhoneRouteCreationMode.COORDINATES -> R.string.map_route_tools_coordinates
        PhoneRouteCreationMode.MODIFY_ROUTE -> R.string.map_route_tools_modify_route
        PhoneRouteCreationMode.CURRENT_TO_DESTINATION -> R.string.map_route_tools_current_to_destination
        else -> shortNameResource()
    }
