package com.glancemap.glancemapcompanionapp.map

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapCameraState
import com.glancemap.glancemapcompanionapp.map.diagnostics.PhoneMapCaptureDiagnosticsState
import com.glancemap.glancemapcompanionapp.map.diagnostics.PhoneMapDiagnosticSnapshotInputs
import com.glancemap.glancemapcompanionapp.map.diagnostics.PhoneMapDiagnosticsEffects
import com.glancemap.glancemapcompanionapp.map.diagnostics.PhoneMapFeatureDiagnosticInputs
import com.glancemap.glancemapcompanionapp.map.diagnostics.PhoneMapStateDiagnostics
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocationSource
import com.glancemap.glancemapcompanionapp.map.maplibre.MapRuntime
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneMapDiagnosticsEffectsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @After
    fun stopCapture() {
        PhoneDebugCapture.stop()
        PhoneMapStateDiagnostics.clear()
    }

    @Test
    fun captureRecordsSelectionChangesOnlyWhileActive() {
        PhoneDebugCapture.start()
        val session = PhoneDebugCapture.state.value.sessionId
        var active by mutableStateOf(true)
        var features by mutableStateOf(PhoneMapFeatureDiagnosticInputs(markerCount = 1))
        compose.mainClock.autoAdvance = false
        compose.setContent {
            val context = LocalContext.current
            val source = remember(context) { PhoneMapLocationSource(context) }
            PhoneMapDiagnosticsEffects(
                snapshotInputs =
                    PhoneMapDiagnosticSnapshotInputs(
                        mapUiState = PhoneMapUiState(),
                        baseOfflineMap = null,
                        missingStartupOfflineMap = false,
                        preferredOnlineSource = PhoneOnlineMapSource.OPEN_STREET_MAP,
                        activeBaseProviderId = "open_street_map",
                        activeComparisonProviderId = null,
                        offlineMapsLoaded = true,
                        offlineMaps = emptyList(),
                        offlineRendererRefs = emptyMap(),
                        baseRuntime = MapRuntime(),
                        comparisonRuntime = MapRuntime(),
                        comparisonOverlayAlpha = 0f,
                        cameraState = PhoneMapCameraState(defaultPhoneMapCamera),
                        comparisonOwnsUserCamera = false,
                        comparisonOwnsSemanticOverlays = false,
                        offlineComparisonActive = false,
                        onlineComparisonActive = false,
                        comparisonOwnsFollowAndCommands = false,
                    ),
                capture = PhoneMapCaptureDiagnosticsState(session, active, { session }, { active }, { false }),
                features = features,
                mapLocationSource = source,
            )
        }
        compose.mainClock.advanceTimeByFrame()
        compose.runOnIdle {
            assertTrue(selectionLogs().any { "phase=none markers=1" in it })
            active = false
            features = features.copy(markerCount = 2, poiCreationActive = true)
        }
        compose.mainClock.advanceTimeByFrame()
        compose.runOnIdle {
            assertEquals(1, selectionLogs().size)
            active = true
        }
        compose.mainClock.advanceTimeByFrame()
        compose.runOnIdle {
            assertTrue(selectionLogs().any { "phase=poi_location markers=2" in it })
        }
    }

    private fun selectionLogs() = PhoneDebugCapture.snapshot().filter { "event=map_selection_state" in it }
}
