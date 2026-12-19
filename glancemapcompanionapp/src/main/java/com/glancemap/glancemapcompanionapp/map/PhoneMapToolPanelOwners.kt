package com.glancemap.glancemapcompanionapp.map

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxCustomizationState
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxUiState
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxViewModel
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapError
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeConfig
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoi
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSettings
import com.glancemap.glancemapcompanionapp.map.render.OnlineMapProvider
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysisState
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapPreferences
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.source.PhoneMapFileServices
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneMapTerrainPanelActions
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneMapTerrainPanelDependencies
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneMapTerrainPanelSlots
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class PhoneMapToolPanelOwnerInputs(
    val scope: CoroutineScope,
    val services: PhoneMapFileServices,
    val preferences: PhoneMapPreferences,
    val ui: MutableState<PhoneMapUiState>,
    val comparisonTheme: MutableState<PhoneOfflineThemeConfig>,
    val offlineError: MutableState<PhoneOfflineMapError?>,
    val selectedPoi: MutableState<PhoneMapPoi?>,
    val poiSettings: MutableState<PhoneMapPoiSettings>,
    val mapSettings: State<PhoneMapSettings>,
    val offlineTheme: State<PhoneOfflineThemeConfig>,
    val terrainVersion: State<Long>,
    val terrain: PhoneMapTerrainPanelSlots,
    val gpxViewModel: PhoneMapGpxViewModel,
    val gpxUi: State<PhoneMapGpxUiState>,
    val gpxSettings: MutableState<PhoneMapGpxSettings>,
    val routeAnalysis: PhoneMapRouteAnalysisState,
    val gpxCustomization: State<PhoneGpxCustomizationState>,
    val currentOfflineMaps: State<List<PhoneOfflineMap>>,
    val camera: PhoneMapCameraSnapshot,
    val baseOfflineMap: PhoneOfflineMap?,
    val onlineProvider: OnlineMapProvider,
    val selectOnline: (PhoneOnlineMapSource) -> Unit,
    val selectOffline: (PhoneOfflineMap) -> Unit,
    val selectNoMap: () -> Unit = {},
)

internal data class PhoneMapToolPanelOwners(
    val gpx: PhoneMapGpxPanelActions,
    val layer: PhoneMapLayerPanelActions,
    val poi: PhoneMapPoiPanelActions,
    val terrain: PhoneMapTerrainPanelActions,
)

internal fun phoneMapToolPanelOwners(inputs: PhoneMapToolPanelOwnerInputs): PhoneMapToolPanelOwners =
    PhoneMapToolPanelOwners(
        gpx = phoneMapToolPanelGpxActions(inputs),
        layer =
            PhoneMapLayerPanelActions(
                scope = inputs.scope,
                dependencies =
                    PhoneMapLayerPanelDependencies(
                        ui = inputs.ui,
                        comparisonTheme = inputs.comparisonTheme,
                        saveComparisonTheme = inputs.preferences.offlineTheme::saveComparison,
                        validateOffline = { map ->
                            withContext(Dispatchers.IO) { inputs.services.offlineMaps.validate(map) }
                        },
                        currentOfflineMaps = { inputs.currentOfflineMaps.value },
                        onValidationError = { inputs.offlineError.value = it },
                        selectOnline = inputs.selectOnline,
                        selectOffline = inputs.selectOffline,
                        selectNoMap = inputs.selectNoMap,
                    ),
            ),
        poi =
            PhoneMapPoiPanelActions(
                PhoneMapPoiPanelDependencies(
                    ui = inputs.ui,
                    selectedPoi = inputs.selectedPoi,
                    settings = inputs.poiSettings,
                    currentCamera = { inputs.camera },
                    saveSettings = inputs.preferences.poi::save,
                ),
            ),
        terrain =
            PhoneMapTerrainPanelActions(
                slots = inputs.terrain,
                dependencies =
                    PhoneMapTerrainPanelDependencies(
                        currentUi = { inputs.ui.value },
                        currentCamera = { inputs.camera },
                        baseOfflineMap = { inputs.baseOfflineMap },
                        onlineProvider = { inputs.onlineProvider },
                        currentSettings = { inputs.mapSettings.value },
                        currentTheme = { inputs.offlineTheme.value },
                        terrainDataVersion = { inputs.terrainVersion.value },
                    ),
            ),
    )

private fun phoneMapToolPanelGpxActions(inputs: PhoneMapToolPanelOwnerInputs): PhoneMapGpxPanelActions {
    val preferences = inputs.services.data.gpxSettings
    return PhoneMapGpxPanelActions(
        PhoneMapGpxPanelDependencies(
            ui = inputs.ui,
            settings = inputs.gpxSettings,
            items = { inputs.gpxUi.value.items },
            analysis = { inputs.routeAnalysis.slots.analysis.value },
            clearAnalysis = inputs.routeAnalysis::clear,
            invalidateAnalysis = inputs.routeAnalysis::invalidate,
            toggleItem = inputs.gpxViewModel::toggle,
            saveSettings = { preferences.save(it) },
            applyAppearanceToAll = { current, settings ->
                val updated = inputs.gpxCustomization.value.applyGeneralToAll(current, settings)
                preferences.save(settings, updated)
            },
        ),
    )
}
