package com.glancemap.glancemapcompanionapp.map.routetools

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxToolPreferences
import com.glancemap.glancemapcompanionapp.map.gpx.phoneGpxToolStyles
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfileSwitch
import com.glancemap.trailcore.routing.BRouterRoutePreset

/** The new route's own Hike | Bike, with the route type it uses from Settings > GPX creation below it. */
@Composable
internal fun PhoneRouteActivityChoice(
    state: PhoneRouteToolsUiState,
    modifier: Modifier = Modifier,
    onActivity: (PhoneActivityProfile) -> Unit,
) {
    Column(modifier) {
        PhoneActivityProfileSwitch(state.activity, tagPrefix = "route-tools", onSelect = onActivity)
        routeTypeResource(state.activity, state.options.preset)?.let {
            Text(
                stringResource(it),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("route-tools-type"),
            )
        }
    }
}

/** The same choice as one icon, for the first row of the map card; its list names each activity's route type. */
@Composable
internal fun PhoneRouteActivityMenu(
    state: PhoneRouteToolsUiState,
    onActivity: (PhoneActivityProfile) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(
            onClick = { expanded = true },
            enabled = !state.isRouting,
            contentPadding = PaddingValues(horizontal = 4.dp),
            modifier = Modifier.testTag("route-builder-activity"),
        ) {
            Icon(state.activity.icon, stringResource(state.activity.nameResource), Modifier.size(24.dp))
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            PhoneRouteActivityItems(state.activity) { activity ->
                expanded = false
                if (activity != state.activity) onActivity(activity)
            }
        }
    }
}

@Composable
private fun PhoneRouteActivityItems(
    selected: PhoneActivityProfile,
    onSelect: (PhoneActivityProfile) -> Unit,
) {
    val context = LocalContext.current
    val preferences = remember(context) { PhoneGpxToolPreferences(context) }
    val colors = MaterialTheme.colorScheme
    PhoneActivityProfile.entries.forEach { activity ->
        val isSelected = activity == selected
        val content = if (isSelected) colors.onPrimary else colors.onSurface
        DropdownMenuItem(
            text = {
                Column {
                    Text(stringResource(activity.nameResource))
                    routeTypeResource(activity, preferences.load(activity).preset)?.let {
                        Text(stringResource(it), style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            leadingIcon = { Icon(activity.icon, contentDescription = null) },
            colors = MenuDefaults.itemColors(textColor = content, leadingIconColor = content),
            onClick = { onSelect(activity) },
            modifier =
                Modifier
                    .testTag("route-builder-${activity.storageValue}")
                    .semantics { this.selected = isSelected }
                    .then(if (isSelected) Modifier.background(colors.primary) else Modifier),
        )
    }
}

/** The name of a route type; null when a saved type no longer belongs to the activity. */
@StringRes
internal fun routeTypeResource(
    activity: PhoneActivityProfile,
    preset: BRouterRoutePreset,
): Int? = phoneGpxToolStyles(activity).firstOrNull { it.first == preset }?.second

private val PhoneActivityProfile.icon: ImageVector
    get() =
        when (this) {
            PhoneActivityProfile.HIKE -> Icons.AutoMirrored.Filled.DirectionsWalk
            PhoneActivityProfile.BIKE -> Icons.AutoMirrored.Filled.DirectionsBike
        }

@get:StringRes
private val PhoneActivityProfile.nameResource: Int
    get() =
        when (this) {
            PhoneActivityProfile.HIKE -> R.string.phone_rec_profile_hike
            PhoneActivityProfile.BIKE -> R.string.phone_rec_profile_bike
        }
