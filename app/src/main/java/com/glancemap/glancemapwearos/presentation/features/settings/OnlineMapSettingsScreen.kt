@file:Suppress("FunctionName", "FunctionNaming")

package com.glancemap.glancemapwearos.presentation.features.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.glancemap.glancemapwearos.core.maps.OnlineMap

/**
 * When online maps are used by themselves, and which of them the Maps list offers.
 * Trial builds only, so the texts are not translated.
 */
@Composable
internal fun OnlineMapSettingsScreen(
    viewModel: SettingsViewModel,
    onOpenGeneralSettings: () -> Unit,
) {
    val onlineOutsideMap by viewModel.onlineMaps.onlineOutsideMap.collectAsState(initial = false)
    val onlineElevation by viewModel.onlineMaps.onlineElevation.collectAsState(initial = true)
    val onlineRouting by viewModel.onlineMaps.onlineRouting.collectAsState(initial = false)
    val hidden by viewModel.onlineMaps.hiddenOnlineMaps.collectAsState(initial = emptySet())
    WearSettingsListScreen(
        listTokens = rememberSettingsListTokens(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item { GeneralSettingsShortcutChip(onClick = onOpenGeneralSettings) }
        item {
            SettingsToggleChip(
                checked = onlineOutsideMap,
                onCheckedChanged = viewModel::setOnlineOutsideMap,
                label = "Auto-switch to online",
                secondaryLabel = "Where no offline map covers you",
            )
        }
        item {
            SettingsToggleChip(
                checked = onlineElevation,
                onCheckedChanged = viewModel::setOnlineElevation,
                label = "Online elevation",
                secondaryLabel = "For hills, slope and 3D",
            )
        }
        item {
            SettingsToggleChip(
                checked = onlineRouting,
                onCheckedChanged = viewModel::setOnlineRouting,
                label = "Online routing",
                secondaryLabel = "Sends route points to brouter.de",
            )
        }
        item {
            Text(
                text = "Shown in the Maps list",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
        }
        items(OnlineMap.entries) { map ->
            SettingsToggleChip(
                checked = map.id !in hidden,
                onCheckedChanged = { viewModel.setOnlineMapListed(map.id, it) },
                label = map.displayName,
            )
        }
    }
}
