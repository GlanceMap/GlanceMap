package com.glancemap.glancemapcompanionapp.map.routetools

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.map.gpx.phoneGpxToolStyles
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfileSwitch

/** The new route's own Hike | Bike, with the route type it uses from Settings > GPX creation below it. */
@Composable
internal fun PhoneRouteActivityChoice(
    state: PhoneRouteToolsUiState,
    modifier: Modifier = Modifier,
    onActivity: (PhoneActivityProfile) -> Unit,
) {
    Column(modifier) {
        PhoneActivityProfileSwitch(state.activity, tagPrefix = "route-tools", onSelect = onActivity)
        phoneGpxToolStyles(state.activity).firstOrNull { (preset, _) -> preset == state.options.preset }?.let {
            Text(
                stringResource(it.second),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("route-tools-type"),
            )
        }
    }
}
