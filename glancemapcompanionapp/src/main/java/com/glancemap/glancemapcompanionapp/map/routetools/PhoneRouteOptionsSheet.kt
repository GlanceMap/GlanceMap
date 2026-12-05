package com.glancemap.glancemapcompanionapp.map.routetools

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.controls.labelResource
import com.glancemap.glancemapcompanionapp.map.offline.bundle.labelResource
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.storage.labelResource
import com.glancemap.trailcore.routing.BRouterRoutePreset

/** Everything optional about a route being built. The route recalculates as soon as a choice changes. */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun PhoneRouteOptionsSheet(
    state: PhoneRouteToolsUiState,
    profile: PhoneActivityProfile,
    actions: PhoneRouteOptionsActions,
) {
    ModalBottomSheet(
        onDismissRequest = actions.onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp)
                .testTag("route-options"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.route_builder_options), style = MaterialTheme.typography.titleMedium)
            RouteStyleChips(state.options, profile, actions.onOptions)
            RouteOptionSwitch(
                title = R.string.phone_route_online_title,
                detail =
                    if (state.onlineRouting) {
                        R.string.phone_route_online_description
                    } else {
                        R.string.phone_route_offline_description
                    },
                checked = state.onlineRouting,
                onChange = actions.onOnlineRouting,
            )
            RouteOptionSwitch(
                title = R.string.route_builder_use_elevation,
                checked = state.options.useElevation,
                onChange = { actions.onOptions(state.options.copy(useElevation = it)) },
            )
            RouteOptionSwitch(
                title = R.string.route_builder_allow_ferries,
                checked = state.options.allowFerries,
                onChange = { actions.onOptions(state.options.copy(allowFerries = it)) },
            )
            if (state.mode == PhoneRouteCreationMode.MULTI_POINT_CHAIN) {
                RouteShapeActions(state, actions)
            }
            TextButton(onClick = actions.onOpenSettings) { Text(stringResource(R.string.route_builder_gpx_settings)) }
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun RouteStyleChips(
    options: PhoneRouteOptions,
    profile: PhoneActivityProfile,
    onOptions: (PhoneRouteOptions) -> Unit,
) {
    Text(stringResource(R.string.route_builder_style), style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        phoneRoutePresets(profile).forEach { preset ->
            FilterChip(
                selected = options.preset == preset,
                onClick = { onOptions(options.copy(preset = preset)) },
                label = { Text(stringResource(preset.labelResource())) },
            )
        }
    }
}

@Composable
private fun RouteOptionSwitch(
    @StringRes title: Int,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    @StringRes detail: Int? = null,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
                .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
            detail?.let {
                Text(
                    stringResource(it),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun RouteShapeActions(
    state: PhoneRouteToolsUiState,
    actions: PhoneRouteOptionsActions,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            onClick = actions.onReturnToStart,
            enabled = state.chainPoints.canReturnToStart(),
            modifier = Modifier.weight(1f),
        ) { Text(stringResource(R.string.route_builder_return_to_start)) }
        OutlinedButton(
            onClick = actions.onReverse,
            enabled = state.chainPoints.size >= 2,
            modifier = Modifier.weight(1f),
        ) { Text(stringResource(R.string.route_builder_reverse)) }
    }
}

@StringRes
private fun BRouterRoutePreset.labelResource(): Int =
    when (this) {
        BRouterRoutePreset.BALANCED_HIKE -> R.string.route_style_balanced_hike
        BRouterRoutePreset.PREFER_TRAILS -> R.string.route_style_prefer_trails
        BRouterRoutePreset.PREFER_EASIEST -> R.string.route_style_prefer_easiest
        BRouterRoutePreset.CUSTOM_HIKE -> R.string.route_style_custom_hike
        BRouterRoutePreset.BIKE_TOURING -> R.string.route_style_bike_touring
        BRouterRoutePreset.BIKE_ROAD -> R.string.route_style_bike_road
        BRouterRoutePreset.BIKE_QUIET_ROAD -> R.string.route_style_bike_quiet_road
        BRouterRoutePreset.BIKE_GRAVEL -> R.string.route_style_bike_gravel
        BRouterRoutePreset.BIKE_MTB -> R.string.route_style_bike_mtb
    }
