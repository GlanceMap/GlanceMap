package com.glancemap.glancemapcompanionapp.map.controls

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import kotlinx.coroutines.delay

/**
 * Brings the map back to the location after the auto-recenter delay once the user has moved it away. Restarts on
 * every map mode change, so any new pan or rotation starts the delay again; [onRecenter] runs only if the map is
 * still away from the location when the delay ends.
 */
@Composable
internal fun PhoneMapAutoRecenterEffect(
    mapActive: Boolean,
    mapMode: PhoneMapMode,
    mapSettings: PhoneMapSettings,
    onRecenter: () -> Unit,
) {
    val currentMode by rememberUpdatedState(mapMode)
    val currentOnRecenter by rememberUpdatedState(onRecenter)
    LaunchedEffect(mapActive, mapMode, mapSettings.autoRecenterEnabled, mapSettings.autoRecenterDelaySeconds) {
        if (!mapActive) return@LaunchedEffect
        if (!mapSettings.autoRecenterEnabled || !mapMode.canAutoRecenter) return@LaunchedEffect
        delay(mapSettings.autoRecenterDelaySeconds * 1_000L)
        if (currentMode.canAutoRecenter) currentOnRecenter()
    }
}
