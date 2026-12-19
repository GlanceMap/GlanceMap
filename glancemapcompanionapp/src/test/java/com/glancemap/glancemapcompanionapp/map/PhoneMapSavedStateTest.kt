package com.glancemap.glancemapcompanionapp.map

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.SaverScope
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapCameraRenderer
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapCameraState
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapFollowMode
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapOrientation
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapDistanceMeasurement
import com.glancemap.glancemapcompanionapp.map.measure.moveEndpoint
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.refreshOfflineMapSelections
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.tools.DEFAULT_MAP_TOOL_PANEL_FRACTION
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.MapToolContentMode
import com.glancemap.glancemapcompanionapp.map.tools.MapToolFeatureSettingsSection
import com.glancemap.glancemapcompanionapp.map.tools.MapToolPanelMode
import com.glancemap.glancemapcompanionapp.map.tools.MapToolPanelState
import com.glancemap.glancemapcompanionapp.map.tools.MapToolSettingsPage
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonState
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import com.glancemap.glancemapcompanionapp.map.tools.cycleSize
import com.glancemap.glancemapcompanionapp.map.tools.openSettingsSearch
import com.glancemap.glancemapcompanionapp.map.tools.openSettingsSearchResult
import com.glancemap.glancemapcompanionapp.map.tools.resize
import com.glancemap.trailcore.map.MapContentVisibility
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PhoneMapSavedStateTest {
    private val offline = PhoneOfflineMap(File("/map-rotation-test/alps.map"), contentRevision = "revision-a")
    private val otherOffline = PhoneOfflineMap(File("/map-rotation-test/other.map"))
    private val scope =
        object : SaverScope {
            override fun canBeSaved(
                value: Any,
            ): Boolean = value is String || value is Boolean || value is Double || value is Float
        }

    @Test
    fun libraryAndHikePanelsSurviveRecreationInSplitAndFullScreen() {
        listOf(MapTool.LIBRARY, MapTool.HIKE).forEach { tool ->
            val split = PhoneMapUiState().selectTool(tool)
            listOf(split, split.expandTool()).forEach { state ->
                assertEquals(state, phoneMapUiStateSaver.restore(save(phoneMapUiStateSaver, state)))
            }
        }
    }

    @Test
    fun theSettingsSearchAndItsResultSurviveRecreation() {
        val search = PhoneMapUiState().selectTool(MapTool.SETTINGS).openSettingsSearch()
        val display = MapToolSettingsPage(MapTool.MAPS, MapToolFeatureSettingsSection.MAP_DISPLAY)
        listOf(search, search.openSettingsSearchResult(display)).forEach { state ->
            assertEquals(state, phoneMapUiStateSaver.restore(save(phoneMapUiStateSaver, state)))
        }
    }

    @Test
    fun allComparisonCombinationsKeepPresentationAtEveryTransparency() {
        val combinations =
            listOf(
                PhoneMapSource.Online to PhoneMapComparisonLayer.Online(PhoneOnlineMapSource.OPEN_STREET_MAP),
                PhoneMapSource.Online to PhoneMapComparisonLayer.Offline(offline),
                PhoneMapSource.Offline(offline) to PhoneMapComparisonLayer.Offline(offline),
                PhoneMapSource.Offline(offline) to PhoneMapComparisonLayer.Offline(otherOffline),
                PhoneMapSource.Offline(offline) to PhoneMapComparisonLayer.Online(PhoneOnlineMapSource.OPEN_STREET_MAP),
            )
        combinations.forEach { (source, layer) ->
            listOf(0f, 25f, 50f, 75f, 100f).forEach { transparency ->
                val state =
                    PhoneMapUiState(
                        source = source,
                        comparison = PhoneMapComparisonState(layer, transparency),
                        contentVisibility = MapContentVisibility(gpxTracks = false, routes = false, pois = false),
                        toolPanel =
                            MapToolPanelState(
                                activeTool = MapTool.MAPS,
                                mode = MapToolPanelMode.EXPANDED,
                                contentMode = MapToolContentMode.FEATURE_SETTINGS,
                                featureSettingsSection = MapToolFeatureSettingsSection.MAP_TERRAIN,
                            ),
                        toolLauncherExpanded = true,
                        mapMode = PhoneMapMode(PhoneMapOrientation.HEADING_UP, PhoneMapFollowMode.FREE, 123f),
                    )

                assertEquals(state, phoneMapUiStateSaver.restore(save(phoneMapUiStateSaver, state)))
            }
        }
    }

    @Test
    fun offlineBrowsingSurvivesRecreationWithItsRemoteCameraAndComparison() {
        val state =
            PhoneMapUiState(
                source = PhoneMapSource.Offline(offline),
                comparison =
                    PhoneMapComparisonState(
                        PhoneMapComparisonLayer.Online(PhoneOnlineMapSource.OPEN_STREET_MAP),
                        25f,
                    ),
                mapMode = PhoneMapMode().toggleOfflineMode(),
            )
        assertEquals(state, phoneMapUiStateSaver.restore(save(phoneMapUiStateSaver, state)))
        val remote = PhoneMapCameraState(PhoneMapCameraSnapshot(62.5, 25.5, 12.75))
        assertEquals(remote, phoneMapCameraStateSaver.restore(save(phoneMapCameraStateSaver, remote)))
    }

    @Test
    fun savedModesFromBeforeOfflineBrowsingRemainCompatible() {
        val state =
            PhoneMapUiState(mapMode = PhoneMapMode(PhoneMapOrientation.HEADING_UP, PhoneMapFollowMode.FREE, 142f))
        val saved = (save(phoneMapUiStateSaver, state) as List<*>).toMutableList()
        val key = saved.indexOf("offlineMode")
        saved.removeAt(key + 1)
        saved.removeAt(key)
        assertEquals(state, phoneMapUiStateSaver.restore(saved))
    }

    @Test
    fun pendingCommandsAndValidationRequestsAreNotReplayed() {
        val state =
            PhoneMapUiState()
                .selectComparisonLayer(PhoneMapComparisonLayer.Offline(offline))
                .nextComparisonSelectionRequest()
                .requestZoom(1)
        val saved = save(phoneMapUiStateSaver, state)
        val restored = requireNotNull(phoneMapUiStateSaver.restore(saved))

        assertEquals(state.comparison.layer, restored.comparison.layer)
        assertNull(restored.cameraCommand)
        assertEquals(0L, restored.comparison.selectionGeneration)
        assertEquals(0L, restored.comparison.validationRequestGeneration)
        assertTrue((saved as List<*>).all { it == null || scope.canBeSaved(it) })
    }

    @Test
    fun cameraRetainsFractionalZoomBearingPhysicalResolutionAndAuthority() {
        listOf(null, 2.75).forEach { resolution ->
            val state =
                PhoneMapCameraState(
                    PhoneMapCameraSnapshot(46.5, 7.5, 12.75, 123f, resolution),
                    PhoneMapCameraRenderer.COMPARISON,
                )

            assertEquals(state, phoneMapCameraStateSaver.restore(save(phoneMapCameraStateSaver, state)))
        }
        val defaultCamera = PhoneMapCameraState(defaultPhoneMapCamera)
        val saved = (save(phoneMapCameraStateSaver, defaultCamera) as List<*>).toMutableList()
        saved[saved.indexOf("latitude") + 1] = Double.NaN
        assertNull(phoneMapCameraStateSaver.restore(saved))
    }

    @Test
    fun movedMeasurementEndpointsSurviveAndClearedMeasurementsStayCleared() {
        val original = PhoneMapDistanceMeasurement(PhoneMapCoordinate(46.0, 7.0), PhoneMapCoordinate(46.2, 7.3))
        val moved = original.moveEndpoint(1, PhoneMapCoordinate(46.5, 7.5))
        val saved = save(phoneMapDistanceMeasurementSaver, moved)
        val restored = requireNotNull(phoneMapDistanceMeasurementSaver.restore(saved))

        assertEquals(moved, restored)
        assertEquals(moved.distanceMeters, restored.distanceMeters, 0.001)
        assertNull(with(phoneMapDistanceMeasurementSaver) { scope.save(null) })
    }

    @Test
    fun restoredOfflineComparisonWaitsForDiscoveryThenRefreshesOrClears() {
        val selected =
            PhoneMapUiState(comparison = PhoneMapComparisonState(PhoneMapComparisonLayer.Offline(offline), 75f))
        val restored = requireNotNull(phoneMapUiStateSaver.restore(save(phoneMapUiStateSaver, selected)))
        val replacement = offline.copy(contentRevision = "revision-b")

        assertSame(restored, restored.refreshOfflineMapSelections(null))
        val refreshed = restored.refreshOfflineMapSelections(listOf(replacement))
        assertEquals(PhoneMapComparisonLayer.Offline(replacement), refreshed.comparison.layer)
        assertEquals(75f, refreshed.comparison.transparencyPercent)
        assertNull(refreshed.refreshOfflineMapSelections(emptyList()).comparison.layer)
    }

    @Test
    fun restoredOfflineBaseRebindsTheCurrentRevisionAndKeepsOnlineComparison() {
        val selected =
            PhoneMapUiState(
                source = PhoneMapSource.Offline(offline),
                comparison =
                    PhoneMapComparisonState(
                        layer = PhoneMapComparisonLayer.Online(PhoneOnlineMapSource.OPEN_STREET_MAP),
                    ),
            )
        val restored = requireNotNull(phoneMapUiStateSaver.restore(save(phoneMapUiStateSaver, selected)))
        val replacement = offline.copy(contentRevision = "revision-b")
        val refreshed = restored.refreshOfflineMapSelections(listOf(replacement))

        assertEquals(PhoneMapSource.Offline(replacement), refreshed.source)
        assertEquals(selected.comparison.layer, refreshed.comparison.layer)
    }

    @Test
    fun removedOnlineProviderDoesNotRestoreAComparisonOrChangeTheBase() {
        val state =
            PhoneMapUiState(
                source = PhoneMapSource.Offline(offline),
                comparison =
                    PhoneMapComparisonState(
                        layer = PhoneMapComparisonLayer.Online(PhoneOnlineMapSource.OPEN_STREET_MAP),
                    ),
            )
        val saved = (save(phoneMapUiStateSaver, state) as List<*>).toMutableList()
        saved[saved.indexOf("comparisonOnline") + 1] = "removed-provider"
        val restored = requireNotNull(phoneMapUiStateSaver.restore(saved))

        assertEquals(state.source, restored.source)
        assertNull(restored.comparison.layer)
    }

    @Test
    fun panelSizingSurvivesRestorationAndOldSnapshotsDefaultSafely() {
        val custom = MapToolPanelState().select(MapTool.MAPS).resize(0.48f)
        listOf(custom, custom.expand(), custom.expand().cycleSize(), custom.close()).forEach { panel ->
            val state = PhoneMapUiState(toolPanel = panel)
            assertEquals(state, phoneMapUiStateSaver.restore(save(phoneMapUiStateSaver, state)))
        }
        val saved = save(phoneMapUiStateSaver, PhoneMapUiState(toolPanel = custom)) as List<*>
        val oldSnapshot =
            saved
                .chunked(2)
                .filterNot { it[0] == "panelFraction" }
                .flatten()
        val restored = requireNotNull(phoneMapUiStateSaver.restore(oldSnapshot))
        assertEquals(DEFAULT_MAP_TOOL_PANEL_FRACTION, restored.toolPanel.splitFraction)
        assertEquals(MapTool.MAPS, restored.toolPanel.activeTool)
    }

    @Test
    fun restoredDraggedSizeIsSharedAcrossHikeLayersAndLibrary() {
        val custom = MapToolPanelState().select(MapTool.HIKE).resize(0.61f)
        val state = PhoneMapUiState(toolPanel = custom)
        val restored = requireNotNull(phoneMapUiStateSaver.restore(save(phoneMapUiStateSaver, state)))
        val switched = restored.selectTool(MapTool.LAYER).selectTool(MapTool.LIBRARY).selectTool(MapTool.HIKE)
        assertEquals(custom, switched.toolPanel)
    }

    @Test
    fun noMapSurvivesRecreationAndOlderSavedStateRestoresItsBaseAsBefore() {
        val noMap = PhoneMapUiState(source = PhoneMapSource.NoMap)
        assertEquals(noMap, phoneMapUiStateSaver.restore(save(phoneMapUiStateSaver, noMap)))

        listOf(PhoneMapSource.Online, PhoneMapSource.Offline(offline)).forEach { source ->
            val saved = (save(phoneMapUiStateSaver, PhoneMapUiState(source = source)) as List<*>).toMutableList()
            val key = saved.indexOf("baseNoMap")
            saved.removeAt(key + 1)
            saved.removeAt(key)
            assertEquals(source, phoneMapUiStateSaver.restore(saved)?.source)
        }
    }

    private fun <T> save(
        saver: Saver<T, Any>,
        state: T,
    ): Any = requireNotNull(with(saver) { scope.save(state) })
}
