package com.glancemap.glancemapwearos.presentation.features.settings

import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.navigation.NavHostController
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Slider
import androidx.wear.compose.material3.Text
import com.glancemap.glancemapwearos.BuildConfig
import com.glancemap.glancemapwearos.R
import com.glancemap.glancemapwearos.core.maps.DemSource
import com.glancemap.glancemapwearos.core.service.diagnostics.TerrainDiagnostics
import com.glancemap.glancemapwearos.data.repository.SettingsRepository
import com.glancemap.glancemapwearos.domain.model.maps.theme.ThemeListItem
import com.glancemap.glancemapwearos.domain.model.maps.theme.ThemeUiIds
import com.glancemap.glancemapwearos.presentation.features.maps.DemSetupBottomSheet
import com.glancemap.glancemapwearos.presentation.features.maps.DemSetupReason
import com.glancemap.glancemapwearos.presentation.features.maps.theme.DemMapReadiness
import com.glancemap.glancemapwearos.presentation.features.maps.theme.ThemeViewModel
import com.glancemap.glancemapwearos.presentation.navigation.WatchRoutes
import com.glancemap.glancemapwearos.presentation.ui.WearActionDialog
import kotlinx.coroutines.launch

@Composable
fun MapSettingsScreen(
    navController: NavHostController,
    viewModel: SettingsViewModel,
    themeViewModel: ThemeViewModel,
    onOpenGeneralSettings: () -> Unit,
) {
    val listTokens = rememberSettingsListTokens()
    val autoRecenterEnabled by viewModel.autoRecenterEnabled.collectAsState()
    val autoRecenterDelay by viewModel.autoRecenterDelay.collectAsState(initial = 5)
    val terrain3dEnabled by viewModel.terrain3dEnabled.collectAsState()
    val hiking3dThemeSelected by themeViewModel.hiking3dThemeSelected.collectAsState()
    val liveElevation by viewModel.liveElevation.collectAsState()
    val liveDistance by viewModel.liveDistance.collectAsState()
    val navigationMarkerAnchorMode by viewModel.navigationMarkerAnchorMode.collectAsState()
    val themeItems by themeViewModel.themeItems.collectAsState()
    val selectedMapPath by viewModel.selectedMapPath.collectAsState()
    val scope = rememberCoroutineScope()
    var showDemSetupDialog by remember { mutableStateOf(false) }
    var demSetupReason by remember { mutableStateOf(DemSetupReason.GENERIC) }
    var fallbackTerrainNotice by remember { mutableStateOf<DemMapReadiness?>(null) }
    var fallbackTerrainNoticeKey by remember { mutableStateOf<String?>(null) }
    val markerPositionOptions =
        listOf(
            SettingsRepository.NAVIGATION_MARKER_ANCHOR_CENTER to stringResource(R.string.marker_position_middle),
            SettingsRepository.NAVIGATION_MARKER_ANCHOR_LOWER to stringResource(R.string.marker_position_bottom),
        )
    val hillShadingEnabled =
        remember(themeItems) {
            themeItems
                .filterIsInstance<ThemeListItem.GlobalToggle>()
                .firstOrNull { it.id == ThemeUiIds.HILL_SHADING }
                ?.enabled
                ?: false
        }
    val hillShadingSupported =
        remember(themeItems) {
            themeItems
                .filterIsInstance<ThemeListItem.GlobalToggle>()
                .firstOrNull { it.id == ThemeUiIds.HILL_SHADING }
                ?.supported
                ?: false
        }
    val reliefOverlayEnabled =
        remember(themeItems) {
            themeItems
                .filterIsInstance<ThemeListItem.GlobalToggle>()
                .firstOrNull { it.id == ThemeUiIds.RELIEF_OVERLAY }
                ?.enabled
                ?: false
        }
    val noticeOfflineMapOnly = rememberOfflineMapOnlyNotice()
    val hillShadingChecked = hillShadingEnabled && hillShadingSupported
    val hillShadingSecondaryLabel =
        when {
            !hillShadingSupported -> stringResource(R.string.map_theme_not_supported)
            hillShadingEnabled -> stringResource(R.string.glancemap_state_on)
            else -> stringResource(R.string.glancemap_state_off)
        }
    val reliefOverlaySecondaryLabel =
        stringResource(if (reliefOverlayEnabled) R.string.glancemap_state_on else R.string.glancemap_state_off)

    DemSetupBottomSheet(
        visible = showDemSetupDialog,
        reason = demSetupReason,
        onDismiss = {
            showDemSetupDialog = false
            demSetupReason = DemSetupReason.GENERIC
        },
    )
    fallbackTerrainNotice?.let { readiness ->
        val fallbackSource =
            readiness
                .selectedSource
                .readFallbackOrder()
                .first { source -> source != readiness.selectedSource }
        WearActionDialog(
            visible = true,
            title = stringResource(R.string.map_live_elevation),
            message =
                stringResource(
                    R.string.settings_is_not_available_for_all_of_this_map_using_instead,
                    stringResource(readiness.selectedSource.displayNameRes),
                    stringResource(fallbackSource.displayNameRes),
                ),
            confirmText = stringResource(R.string.common_ok),
            onConfirm = { fallbackTerrainNotice = null },
            onDismissRequest = { fallbackTerrainNotice = null },
        )
    }

    WearSettingsListScreen(listTokens = listTokens, horizontalAlignment = Alignment.CenterHorizontally) {
        item {
            GeneralSettingsShortcutChip(onClick = onOpenGeneralSettings)
        }
        item {
            SettingsOptionPickerRow(
                modifier = Modifier.fillMaxWidth(),
                label = stringResource(R.string.map_position_marker),
                selectedValue = navigationMarkerAnchorMode,
                options = markerPositionOptions,
                secondaryLabel =
                    if (navigationMarkerAnchorMode == SettingsRepository.NAVIGATION_MARKER_ANCHOR_LOWER) {
                        stringResource(R.string.marker_position_bottom)
                    } else {
                        stringResource(R.string.marker_position_middle)
                    },
                onSelect = viewModel::setNavigationMarkerAnchorMode,
            )
        }
        item {
            SettingsToggleChip(
                checked = autoRecenterEnabled,
                onCheckedChanged = {
                    viewModel.setAutoRecenterEnabled(it)
                },
                label = stringResource(R.string.map_auto_recenter),
            )
        }
        if (autoRecenterEnabled) {
            item {
                RecenterDelaySetting(autoRecenterDelay) { newDelay ->
                    viewModel.setAutoRecenterDelay(newDelay)
                }
            }
        }
        item {
            SettingsToggleChip(
                checked = liveElevation,
                onCheckedChanged = { enabled ->
                    if (!enabled) {
                        viewModel.setLiveElevation(false)
                    } else {
                        scope.launch {
                            val readiness = themeViewModel.demReadinessForMap(selectedMapPath)
                            TerrainDiagnostics.record(
                                event = "live_elevation_gate",
                                detail = buildLiveElevationGateDiagnosticsDetail(selectedMapPath, readiness),
                            )
                            if (canEnableLiveElevation(readiness)) {
                                viewModel.setLiveElevation(true)
                                val noticeKey = "${selectedMapPath.orEmpty()}:${readiness.selectedSource.id}"
                                val showNotice = shouldShowFallbackTerrainNotice(readiness)
                                if (showNotice && fallbackTerrainNoticeKey != noticeKey) {
                                    fallbackTerrainNoticeKey = noticeKey
                                    fallbackTerrainNotice = readiness
                                }
                            } else {
                                viewModel.setLiveElevation(false)
                                demSetupReason = DemSetupReason.LIVE_ELEVATION
                                showDemSetupDialog = true
                            }
                        }
                    }
                },
                label = stringResource(R.string.map_live_elevation),
                secondaryLabel =
                    stringResource(if (liveElevation) R.string.glancemap_state_on else R.string.glancemap_state_off),
            )
        }
        item {
            SettingsToggleChip(
                checked = liveDistance,
                onCheckedChanged = { viewModel.setLiveDistance(it) },
                label = stringResource(R.string.map_live_distance),
                secondaryLabel =
                    stringResource(if (liveDistance) R.string.glancemap_state_on else R.string.glancemap_state_off),
            )
        }
        item {
            SettingsToggleChip(
                checked = hillShadingChecked,
                enabled = hillShadingSupported,
                onCheckedChanged = { enabled ->
                    if (!enabled) {
                        themeViewModel.setGlobalToggle(ThemeUiIds.HILL_SHADING, false)
                    } else {
                        scope.launch {
                            if (selectedMapPath.isNullOrBlank()) {
                                themeViewModel.setGlobalToggle(ThemeUiIds.HILL_SHADING, false)
                                demSetupReason = DemSetupReason.HILL_SHADING_MAP_REQUIRED
                                showDemSetupDialog = true
                                return@launch
                            }
                            val terrainAvailable =
                                themeViewModel
                                    .demReadinessForMap(selectedMapPath)
                                    .hasAnyTerrain
                            if (terrainAvailable) {
                                themeViewModel.setGlobalToggle(ThemeUiIds.HILL_SHADING, true)
                            } else {
                                themeViewModel.setGlobalToggle(ThemeUiIds.HILL_SHADING, false)
                                demSetupReason = DemSetupReason.HILL_SHADING
                                showDemSetupDialog = true
                            }
                        }
                    }
                },
                label = stringResource(R.string.map_hill_shading),
                secondaryLabel = hillShadingSecondaryLabel,
            )
        }
        item {
            SettingsToggleChip(
                checked = reliefOverlayEnabled,
                onCheckedChanged = { enabled ->
                    if (!enabled) {
                        themeViewModel.setGlobalToggle(ThemeUiIds.RELIEF_OVERLAY, false)
                    } else {
                        scope.launch {
                            val demReady = themeViewModel.demReadinessForMap(selectedMapPath).isReady
                            if (demReady) {
                                themeViewModel.setGlobalToggle(ThemeUiIds.RELIEF_OVERLAY, true)
                            } else {
                                themeViewModel.setGlobalToggle(ThemeUiIds.RELIEF_OVERLAY, false)
                                demSetupReason = DemSetupReason.SLOPE_OVERLAY
                                showDemSetupDialog = true
                            }
                        }
                    }
                },
                label = stringResource(R.string.map_slope_overlay),
                secondaryLabel = reliefOverlaySecondaryLabel,
            )
        }
        item {
            SettingsToggleChip(
                checked = terrain3dEnabled,
                onCheckedChanged = { enabled ->
                    if (!enabled) {
                        viewModel.setTerrain3dEnabled(false)
                    } else {
                        scope.launch {
                            val readiness = themeViewModel.demReadinessForMap(selectedMapPath)
                            if (canEnableTerrain3d(readiness)) {
                                viewModel.setTerrain3dEnabled(true)
                            } else {
                                viewModel.setTerrain3dEnabled(false)
                                demSetupReason =
                                    if (selectedMapPath.isNullOrBlank()) {
                                        DemSetupReason.HILL_SHADING_MAP_REQUIRED
                                    } else {
                                        DemSetupReason.TERRAIN_3D
                                    }
                                showDemSetupDialog = true
                            }
                        }
                    }
                },
                label = stringResource(R.string.map_terrain_3d_experimental),
            )
        }
        if (terrain3dEnabled) {
            item {
                SettingsToggleChip(
                    checked = hiking3dThemeSelected,
                    onCheckedChanged = {
                        themeViewModel.setHiking3dThemeEnabled(it)
                        noticeOfflineMapOnly()
                    },
                    label = stringResource(R.string.map_terrain_3d_hiking_theme),
                )
            }
        }
        item {
            SettingsSectionChip(
                label = stringResource(R.string.map_theme),
                secondaryLabel = stringResource(R.string.map_open_theme_settings),
                onClick = { navController.navigate(WatchRoutes.THEME_SETTINGS) },
            )
        }
        item {
            SettingsSectionChip(
                label = stringResource(R.string.map_display),
                secondaryLabel = stringResource(R.string.map_open_display_settings),
                onClick = { navController.navigate(WatchRoutes.MAP_DISPLAY_SETTINGS) },
            )
        }
        item {
            SettingsSectionChip(
                label = stringResource(R.string.settings_fullscreen_mode),
                secondaryLabel = stringResource(R.string.settings_choose_visible_controls),
                onClick = { navController.navigate(WatchRoutes.MAP_FOCUS_SETTINGS) },
            )
        }
        item {
            SettingsSectionChip(
                label = stringResource(R.string.map_zoom),
                secondaryLabel = stringResource(R.string.map_open_zoom_settings),
                onClick = { navController.navigate(WatchRoutes.MAP_ZOOM_SETTINGS) },
            )
        }
        if (BuildConfig.WATCH_ONLINE_MAP_TRIAL) {
            item {
                SettingsSectionChip(
                    label = "Online maps",
                    secondaryLabel = "Open online map settings",
                    onClick = { navController.navigate(WatchRoutes.ONLINE_MAP_SETTINGS) },
                )
            }
        }
    }
}

internal fun buildLiveElevationGateDiagnosticsDetail(
    mapPath: String?,
    readiness: DemMapReadiness,
): String =
    buildString {
        append("decision=").append(if (canEnableLiveElevation(readiness)) "allow" else "block")
        append(" map=").append(TerrainDiagnostics.redactedMapIdentity(mapPath))
        append(" selectedSource=").append(readiness.selectedSource.id)
        append(" coverageKnown=").append(readiness.isCoverageKnown)
        append(" requiredTiles=").append(readiness.requiredTiles)
        append(" availableTiles=").append(readiness.availableTiles)
        append(" selectedCoverageKnown=").append(readiness.selectedCoverageKnown)
        append(" selectedAvailableTiles=").append(readiness.selectedAvailableTiles)
        append(" fallbackAvailableTiles=").append(readiness.fallbackAvailableTiles)
        append(" isReady=").append(readiness.isReady)
        append(" hasAnyTerrain=").append(readiness.hasAnyTerrain)
        append(" usesFallbackTerrain=").append(readiness.usesFallbackTerrain)
    }

internal fun canEnableLiveElevation(readiness: DemMapReadiness): Boolean = readiness.hasAnyTerrain

/**
 * The fallback notice is shown only when live elevation reads coarser terrain than the selected
 * source; a same or finer fallback works as well or better and needs no interruption.
 */
internal fun shouldShowFallbackTerrainNotice(readiness: DemMapReadiness): Boolean {
    val selected = readiness.selectedSource
    val fallback = selected.readFallbackOrder().firstOrNull { it != selected }
    return readiness.usesFallbackTerrain && fallback != null && fallback.arcSeconds() > selected.arcSeconds()
}

private fun DemSource.arcSeconds(): Int =
    when (this) {
        DemSource.MAPSFORGE_DEM3 -> 3
        DemSource.MAPZEN_SKADI_1S -> 1
    }

internal fun canEnableTerrain3d(readiness: DemMapReadiness): Boolean = readiness.isReady && readiness.hasAnyTerrain

@Composable
private fun RecenterDelaySetting(
    delay: Int,
    onValueChange: (Int) -> Unit,
) {
    var internalValue by remember(delay) { mutableStateOf(delay.toFloat()) }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            stringResource(R.string.map_recenter_delay_seconds, internalValue.toInt()),
            modifier = Modifier.basicMarquee(),
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Visible,
        )
        Slider(
            value = internalValue,
            onValueChange = {
                internalValue = it
                onValueChange(it.toInt())
            },
            valueRange = 1f..30f,
            steps = 28,
            increaseIcon = {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.action_increase))
            },
            decreaseIcon = {
                Icon(Icons.Filled.Remove, contentDescription = stringResource(R.string.action_decrease))
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
