package com.glancemap.glancemapwearos.presentation.features.navigate.screen

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.glancemap.glancemapwearos.presentation.features.navigate.NavigateGuidanceRuntime
import com.glancemap.glancemapwearos.presentation.features.navigate.guidance.computeTurnByTurnGuidanceState
import org.mapsforge.core.model.LatLong

/** The guidance result shared by [NavigateGuidanceHost], which calculates it, and the map, which shows it. */
@Stable
internal class NavigateGuidanceHostState {
    var runtime by mutableStateOf(inactiveNavigateGuidanceRuntime())

    /** Where the map would recenter; guidance uses it until the first GPS position. Null while the map is hidden. */
    var mapFallbackLocation by mutableStateOf<LatLong?>(null)
}

private fun inactiveNavigateGuidanceRuntime(): NavigateGuidanceRuntime =
    NavigateGuidanceRuntime(
        state = computeTurnByTurnGuidanceState(session = null, currentLocation = null),
        guideBackToRouteActive = false,
        showGuideBackPrompt = false,
        startDecisionPrompt = null,
        onGuideBackToRoute = {},
        onDismissGuideBackPrompt = {},
        onAcceptStartDecisionPrompt = {},
        onDismissStartDecisionPrompt = {},
    )
