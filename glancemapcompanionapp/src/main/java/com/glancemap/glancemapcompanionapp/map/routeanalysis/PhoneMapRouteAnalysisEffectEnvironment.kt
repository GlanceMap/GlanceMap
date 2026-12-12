package com.glancemap.glancemapcompanionapp.map.routeanalysis

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxItem
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxUiState
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.routetools.PhoneRouteToolsUiState
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState

internal data class PhoneMapRouteAnalysisEffectEnvironment(
    val gpxUi: State<PhoneMapGpxUiState>,
    val mapUi: State<PhoneMapUiState>,
    val gpxSettings: State<PhoneMapGpxSettings>,
    val generalSettings: State<PhoneGeneralSettings>,
    val routeTools: State<PhoneRouteToolsUiState>,
    val poiCreationActive: State<Boolean>,
    val poiCreationPoint: State<PhoneMapCoordinate?>,
    val sourcesReady: Boolean,
    val latestItems: () -> List<PhoneMapGpxItem>,
    val tracksStillCurrent: (List<PhoneMapGpxItem>) -> Boolean,
    val restore: suspend (
        PhoneMapRouteAnalysisSavedSelection,
        List<PhoneMapGpxItem>,
        PhoneMapGpxSettings,
        PhoneGeneralSettings,
    ) -> PhoneMapRouteAnalysisRequestResult?,
)

@Composable
internal fun PhoneMapRouteAnalysisEffects(
    state: PhoneMapRouteAnalysisState,
    environment: PhoneMapRouteAnalysisEffectEnvironment,
) {
    LaunchedEffect(
        environment.gpxUi.value.items,
        environment.mapUi.value.contentVisibility.gpxTracks,
        environment.gpxSettings.value.inspectionEnabled,
        environment.routeTools.value.isOpen,
        environment.poiCreationActive.value,
        environment.poiCreationPoint.value != null,
    ) {
        val currentItems = environment.gpxUi.value.items
        val available =
            isPhoneMapRouteAnalysisAvailable(
                inspectionEnabled = environment.gpxSettings.value.inspectionEnabled,
                gpxTracksVisible = environment.mapUi.value.contentVisibility.gpxTracks,
                routeToolsOpen = environment.routeTools.value.isOpen,
                poiCreationActive = environment.poiCreationActive.value,
                poiCreationPointSet = environment.poiCreationPoint.value != null,
            )
        state.validatePending(
            currentItems = currentItems,
            available = available,
            inspectionEnabled = { environment.gpxSettings.value.inspectionEnabled },
            gpxTracksVisible = { environment.mapUi.value.contentVisibility.gpxTracks },
        )
    }
    LaunchedEffect(
        state.slots.saved.value,
        environment.gpxUi.value.items,
        environment.sourcesReady,
        state.slots.requests.value.generation,
        state.slots.pending.value != null,
        environment.gpxSettings.value,
        environment.generalSettings.value,
        environment.mapUi.value.contentVisibility.gpxTracks,
    ) {
        state.restoreIfReady(
            PhoneMapRouteRestoreEnvironment(
                sourcesReady = environment.sourcesReady,
                items = { environment.gpxUi.value.items },
                latestItems = environment.latestItems,
                settings = { environment.gpxSettings.value },
                generalSettings = { environment.generalSettings.value },
                gpxTracksVisible = { environment.mapUi.value.contentVisibility.gpxTracks },
                tracksStillCurrent = environment.tracksStillCurrent,
                restore = environment.restore,
            ),
        )
    }
}
