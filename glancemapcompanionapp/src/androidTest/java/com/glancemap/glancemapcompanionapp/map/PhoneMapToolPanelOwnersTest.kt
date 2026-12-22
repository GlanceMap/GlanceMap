package com.glancemap.glancemapcompanionapp.map

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxCustomizationState
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxUiState
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxViewModel
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeCatalog
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSettings
import com.glancemap.glancemapcompanionapp.map.render.PhoneMapRendererCatalog
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysisState
import com.glancemap.glancemapcompanionapp.map.routeanalysis.rememberPhoneMapRouteAnalysisState
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.settings.rememberPhoneMapPreferences
import com.glancemap.glancemapcompanionapp.map.source.rememberPhoneMapFileServices
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneMapTerrainPanelSlots
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import com.glancemap.glancemapcompanionapp.map.worldwind.PhoneWorldWindPreview
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneMapToolPanelOwnersTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun ownersShareTheCurrentUiAndTerrainSlots() {
        val ui = mutableStateOf(PhoneMapUiState())
        val preview = mutableStateOf<PhoneWorldWindPreview?>(null)
        val requested = mutableStateOf(false)
        val terrain = PhoneMapTerrainPanelSlots(preview, requested, arrayOfNulls(1), doubleArrayOf(0.0))
        lateinit var owners: PhoneMapToolPanelOwners
        lateinit var analysis: PhoneMapRouteAnalysisState
        compose.setContent {
            val context = LocalContext.current
            analysis = rememberPhoneMapRouteAnalysisState()
            owners =
                phoneMapToolPanelOwners(
                    PhoneMapToolPanelOwnerInputs(
                        scope = rememberCoroutineScope(),
                        services = rememberPhoneMapFileServices(context),
                        preferences = rememberPhoneMapPreferences(context),
                        ui = ui,
                        comparisonTheme = remember { mutableStateOf(PhoneOfflineThemeCatalog.defaultConfig) },
                        offlineError = remember { mutableStateOf(null) },
                        selectedPoi = remember { mutableStateOf(null) },
                        poiSettings = remember { mutableStateOf(PhoneMapPoiSettings()) },
                        mapSettings = remember { mutableStateOf(PhoneMapSettings()) },
                        offlineTheme = remember { mutableStateOf(PhoneOfflineThemeCatalog.defaultConfig) },
                        terrainVersion = remember { mutableStateOf(0L) },
                        terrain = terrain,
                        gpxViewModel = viewModel<PhoneMapGpxViewModel>(factory = PhoneMapGpxViewModel.Factory),
                        gpxUi = remember { mutableStateOf(PhoneMapGpxUiState()) },
                        gpxSettings = remember { mutableStateOf(PhoneMapGpxSettings()) },
                        routeAnalysis = analysis,
                        gpxCustomization = remember { mutableStateOf(PhoneGpxCustomizationState()) },
                        currentOfflineMaps = remember { mutableStateOf(emptyList()) },
                        camera = { defaultPhoneMapCamera },
                        baseOfflineMap = null,
                        onlineProvider = PhoneMapRendererCatalog.mainOnlineRasterProvider,
                        selectOnline = {},
                        selectOffline = {},
                    ),
                )
        }
        compose.runOnIdle {
            owners.poi.setVisibility(false)
            assertFalse(ui.value.contentVisibility.pois)
            analysis.slots.selectingPointB.value = true
            owners.gpx.setVisibility(false)
            assertFalse(ui.value.contentVisibility.gpxTracks)
            assertFalse(analysis.slots.selectingPointB.value)
            owners.layer.requestSwap()
            assertTrue(ui.value.comparison.swapRequested)
            owners.terrain.togglePreview()
            assertTrue(requested.value)
            assertNotNull(preview.value)
            owners.terrain.togglePreview()
            assertFalse(requested.value)
            assertNull(preview.value)
        }
    }
}
