package com.glancemap.glancemapcompanionapp.map.diagnostics

import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapCameraState
import com.glancemap.glancemapcompanionapp.map.defaultPhoneMapCamera
import com.glancemap.glancemapcompanionapp.map.maplibre.MapRuntime
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapRendererRole
import com.glancemap.glancemapcompanionapp.map.offline.opaqueDiagnosticId
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonState
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class PhoneMapDiagnosticSnapshotTest {
    @Test
    fun unavailableOfflineComparisonKeepsItsSelectionAndReportsFallback() {
        val map = PhoneOfflineMap(File("fixture.map"), "fixture")
        val inputs =
            PhoneMapDiagnosticSnapshotInputs(
                mapUiState =
                    PhoneMapUiState(
                        comparison = PhoneMapComparisonState(layer = PhoneMapComparisonLayer.Offline(map)),
                    ),
                baseOfflineMap = null,
                missingStartupOfflineMap = false,
                preferredOnlineSource = PhoneOnlineMapSource.OPEN_TOPO,
                activeBaseProviderId = "open_topo_map",
                activeComparisonProviderId = null,
                offlineMapsLoaded = true,
                offlineMaps = emptyList(),
                offlineRendererRefs = emptyMap(),
                baseRuntime = MapRuntime(),
                comparisonRuntime = MapRuntime(),
                comparisonOverlayAlpha = 0.5f,
                cameraState = PhoneMapCameraState(defaultPhoneMapCamera),
                comparisonOwnsUserCamera = false,
                comparisonOwnsSemanticOverlays = true,
                offlineComparisonActive = true,
                onlineComparisonActive = false,
                comparisonOwnsFollowAndCommands = true,
            )

        val snapshot = phoneMapDiagnosticSnapshot(inputs)

        assertEquals("offline", snapshot.state.comparisonMode)
        assertEquals("offline_source_unavailable", snapshot.state.comparisonFallbackReason)
        assertEquals("none", snapshot.state.effectiveComparisonSourceId)
        assertEquals("comparison", snapshot.state.overlayOwner)
        assertEquals("comparison", snapshot.state.locationFollowOwner)
        assertEquals(
            map.opaqueDiagnosticId(),
            snapshot.offlineMapSelections[PhoneOfflineMapRendererRole.COMPARISON]?.opaqueDiagnosticId,
        )
        assertNull(snapshot.offlineMapSelections[PhoneOfflineMapRendererRole.BASE])
    }
}
