package com.glancemap.glancemapcompanionapp.map

import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.mapSaver
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapCameraRenderer
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapCameraState
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapFollowMode
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapOrientation
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapDistanceMeasurement
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.render.PhoneMapRendererCatalog
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettingsPreferences
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSourcePreferences
import com.glancemap.glancemapcompanionapp.map.settings.startupSource
import com.glancemap.glancemapcompanionapp.map.tools.DEFAULT_MAP_TOOL_PANEL_FRACTION
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.MapToolContentMode
import com.glancemap.glancemapcompanionapp.map.tools.MapToolFeatureSettingsSection
import com.glancemap.glancemapcompanionapp.map.tools.MapToolPanelMode
import com.glancemap.glancemapcompanionapp.map.tools.MapToolPanelState
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonState
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import com.glancemap.glancemapcompanionapp.map.tools.normalizedSizing
import com.glancemap.trailcore.map.MapContentVisibility
import java.io.File

/** A fresh map screen: the saved panel size, and No map at once when chosen, so no online tile is fetched first. */
internal fun phoneMapInitialUiState(
    settings: PhoneMapSettingsPreferences,
    source: PhoneMapSourcePreferences,
): PhoneMapUiState = PhoneMapUiState(source = source.load().startupSource(), toolPanel = settings.loadToolPanelSizing())

/** Save only presentation values and source identities; renderer handles and requests are transient. */
internal val phoneMapUiStateSaver =
    mapSaver<PhoneMapUiState>(
        save = { state -> savePhoneMapUiState(state) },
        restore = { values -> restorePhoneMapUiState(values) },
    )

internal val phoneMapCameraStateSaver =
    mapSaver<PhoneMapCameraState>(
        save = { state ->
            mapOf(
                "latitude" to state.camera.latitude,
                "longitude" to state.camera.longitude,
                "zoom" to state.camera.zoom,
                "bearing" to state.camera.bearingDegrees,
                "resolution" to state.camera.groundResolutionMetersPerPixel,
                "publisher" to state.publisher.name,
            )
        },
        restore = { values ->
            runCatching {
                PhoneMapCameraState(
                    camera =
                        PhoneMapCameraSnapshot(
                            latitude = values["latitude"] as Double,
                            longitude = values["longitude"] as Double,
                            zoom = values["zoom"] as Double,
                            bearingDegrees = values["bearing"] as Float,
                            groundResolutionMetersPerPixel = values["resolution"] as Double?,
                        ),
                    publisher = PhoneMapCameraRenderer.valueOf(values["publisher"] as String),
                )
            }.getOrNull()
        },
    )

internal val phoneMapDistanceMeasurementSaver =
    listSaver<PhoneMapDistanceMeasurement?, Double>(
        save = { measurement ->
            measurement
                ?.let {
                    listOf(it.first.latitude, it.first.longitude, it.second.latitude, it.second.longitude)
                }.orEmpty()
        },
        restore = { coordinates ->
            coordinates.takeIf { it.size == 4 }?.let {
                PhoneMapDistanceMeasurement(
                    first = PhoneMapCoordinate(it[0], it[1]),
                    second = PhoneMapCoordinate(it[2], it[3]),
                )
            }
        },
    )

private fun savePhoneMapUiState(state: PhoneMapUiState): Map<String, Any?> {
    val offlineBase = (state.source as? PhoneMapSource.Offline)?.map
    val offlineComparison = (state.comparison.layer as? PhoneMapComparisonLayer.Offline)?.map
    return mapOf(
        "baseNoMap" to (state.source == PhoneMapSource.NoMap),
        "basePath" to offlineBase?.selectionIdentity,
        "baseRevision" to offlineBase?.contentRevision,
        "comparisonPath" to offlineComparison?.selectionIdentity,
        "comparisonRevision" to offlineComparison?.contentRevision,
        "comparisonOnline" to (state.comparison.layer as? PhoneMapComparisonLayer.Online)?.source?.name,
        "transparency" to state.comparison.transparencyPercent,
        "gpxVisible" to state.contentVisibility.gpxTracks,
        "routesVisible" to state.contentVisibility.routes,
        "poisVisible" to state.contentVisibility.pois,
        "launcherExpanded" to state.toolLauncherExpanded,
        "orientation" to state.mapMode.orientation.name,
        "follow" to state.mapMode.follow.name,
        "manualBearing" to state.mapMode.manualBearingDegrees,
        "offlineMode" to state.mapMode.isOffline,
    ) + savePanel(state.toolPanel) +
        state.toolPanel.lastClosed
            ?.let { savePanel(it, LAST_CLOSED_PANEL) }
            .orEmpty()
}

private fun savePanel(
    panel: MapToolPanelState,
    prefix: String = "",
): Map<String, Any?> =
    mapOf(
        "tool" to panel.activeTool?.name,
        "panelMode" to panel.mode.name,
        "panelFraction" to panel.splitFraction,
        "contentMode" to panel.contentMode.name,
        "settingsSection" to panel.featureSettingsSection.name,
        "librarySettingsTool" to panel.librarySettingsTool?.name,
        "openedOnSettings" to panel.openedOnSettings,
        "openedOnSection" to panel.openedOnSection.name,
        "openedFromSearch" to panel.openedFromSearch,
        "returnsToRecording" to panel.returnsToRecording,
    ).mapKeys { (key, _) -> prefix + key }

private fun restorePhoneMapUiState(values: Map<String, Any?>): PhoneMapUiState? =
    runCatching {
        val onlineComparison =
            PhoneOnlineMapSource.entries
                .firstOrNull { it.name == values["comparisonOnline"] }
                ?.takeIf(PhoneMapRendererCatalog::isOnlineSourceAvailable)
        PhoneMapUiState(
            source = values.baseSource(),
            comparison =
                PhoneMapComparisonState(
                    layer =
                        onlineComparison?.let(PhoneMapComparisonLayer::Online)
                            ?: values.offlineMap("comparison")?.let(PhoneMapComparisonLayer::Offline),
                    transparencyPercent = values["transparency"] as Float,
                ),
            contentVisibility =
                MapContentVisibility(
                    gpxTracks = values["gpxVisible"] as Boolean,
                    routes = values["routesVisible"] as Boolean,
                    pois = values["poisVisible"] as Boolean,
                ),
            toolPanel =
                values.panel().copy(
                    // Nothing was closed yet, or the state was saved before the grip could reopen a panel.
                    lastClosed = if ("${LAST_CLOSED_PANEL}tool" in values) values.panel(LAST_CLOSED_PANEL) else null,
                ),
            toolLauncherExpanded = values["launcherExpanded"] as Boolean,
            mapMode =
                PhoneMapMode(
                    orientation = PhoneMapOrientation.valueOf(values["orientation"] as String),
                    follow = PhoneMapFollowMode.valueOf(values["follow"] as String),
                    manualBearingDegrees = values["manualBearing"] as Float?,
                ).let { mode -> if (values["offlineMode"] == true) mode.toggleOfflineMode() else mode },
        )
    }.getOrNull()

private fun Map<String, Any?>.panel(prefix: String = ""): MapToolPanelState {
    val value = { key: String -> this[prefix + key] }
    return MapToolPanelState(
        activeTool = (value("tool") as String?)?.let(MapTool::valueOf),
        mode = MapToolPanelMode.valueOf(value("panelMode") as String),
        splitFraction = value("panelFraction") as? Float ?: DEFAULT_MAP_TOOL_PANEL_FRACTION,
        contentMode = MapToolContentMode.valueOf(value("contentMode") as String),
        featureSettingsSection = MapToolFeatureSettingsSection.valueOf(value("settingsSection") as String),
        librarySettingsTool = (value("librarySettingsTool") as String?)?.let(MapTool::valueOf),
        openedOnSettings = value("openedOnSettings") == true,
        openedOnSection =
            (value("openedOnSection") as String?)
                ?.let(MapToolFeatureSettingsSection::valueOf)
                ?: MapToolFeatureSettingsSection.ROOT,
        openedFromSearch = value("openedFromSearch") == true,
        returnsToRecording = value("returnsToRecording") == true,
    ).normalizedSizing()
}

private const val LAST_CLOSED_PANEL = "lastClosed_"

/** State saved before No map existed has no "baseNoMap" entry and restores as before. */
private fun Map<String, Any?>.baseSource(): PhoneMapSource =
    if (this["baseNoMap"] == true) {
        PhoneMapSource.NoMap
    } else {
        offlineMap("base")?.let(PhoneMapSource::Offline) ?: PhoneMapSource.Online
    }

private fun Map<String, Any?>.offlineMap(prefix: String): PhoneOfflineMap? =
    (this["${prefix}Path"] as String?)?.let { path ->
        PhoneOfflineMap(File(path), contentRevision = this["${prefix}Revision"] as String)
    }
