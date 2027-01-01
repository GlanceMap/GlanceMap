@file:Suppress("TooManyFunctions") // Splitting or renaming this file is a separate refactor.

package com.glancemap.glancemapcompanionapp.map.offline.bundle

import android.text.format.Formatter
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Update
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.controls.labelResource
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPopupDialog
import com.glancemap.trailcore.oam.OamDownloadArea
import com.glancemap.trailcore.oam.OamDownloadCatalog

/** Phone offline bundle selector for map, POI, routing, and elevation data. */
@Composable
@Suppress(
    "CyclomaticComplexMethod",
    "LongMethod",
    "LongParameterList",
) // Compose screen functions keep dialog state and callbacks together.
internal fun PhoneOfflineBundleDialog(
    uiState: PhoneOfflineBundleUiState,
    onDismiss: () -> Unit,
    onStart: (PhoneOfflineBundleSelection) -> Unit,
    onPause: () -> Unit,
    onStop: () -> Unit,
    onCancel: () -> Unit,
    onResume: () -> Unit,
    onUpdatePausedSelection: (PhoneOfflineBundleSelection) -> Unit,
    onCheckForUpdates: () -> Unit,
    onRefreshSelected: () -> Unit,
    onToggleRefreshSelection: (String) -> Unit,
    onClearUpdateChecks: () -> Unit,
    initialDemSource: PhoneOfflineDemSource = PhoneOfflineDemSource.DEFAULT,
    initialAreaId: String? = null,
    initialIncludeRouting: Boolean = true,
    suggestedAreas: List<OamDownloadArea> = emptyList(),
) {
    var query by rememberSaveable { mutableStateOf("") }
    var selectedAreaId by rememberSaveable(initialAreaId) { mutableStateOf(initialAreaId) }
    var selectedAreaFolder by rememberSaveable { mutableStateOf<String?>(null) }
    val state = uiState.download
    val pausedSelection = uiState.pausedSelection
    val editingPaused = state is PhoneOfflineBundleDownloadState.Paused
    val optionKey = if (editingPaused) pausedSelection?.area?.id else null
    var includeMap by rememberSaveable(optionKey, editingPaused) { mutableStateOf(pausedSelection?.includeMap ?: true) }
    var includePoi by rememberSaveable(optionKey, editingPaused) { mutableStateOf(pausedSelection?.includePoi ?: true) }
    var includeRouting by rememberSaveable(optionKey, editingPaused, initialIncludeRouting) {
        mutableStateOf(
            pausedSelection?.includeRouting ?: initialIncludeRouting,
        )
    }
    var includeDem by rememberSaveable(optionKey, editingPaused) { mutableStateOf(pausedSelection?.includeDem ?: true) }
    var includeRefugesInfo by rememberSaveable(optionKey, editingPaused) {
        mutableStateOf(
            pausedSelection?.includeRefugesInfo ?: false,
        )
    }
    var demSource by rememberSaveable(optionKey, editingPaused, initialDemSource) {
        mutableStateOf(
            pausedSelection?.demSource ?: initialDemSource,
        )
    }
    val poiSourceState = rememberPhoneOfflineBundlePoiSourceState(optionKey, editingPaused)
    val poiSource =
        poiSourceState.current(
            paused = pausedSelection?.poiSource,
            saved = uiState.installedBundles.firstOrNull { it.areaId == selectedAreaId }?.poiSource,
        )
    var showingBundleContent by rememberSaveable { mutableStateOf(PhoneOfflineBundleContentsRequest.consume()) }

    fun savePausedOptions() {
        if (editingPaused && pausedSelection != null) {
            onUpdatePausedSelection(
                pausedSelection.copy(
                    includeMap = includeMap,
                    includePoi = includePoi,
                    includeRouting = includeRouting,
                    includeDem = includeDem,
                    includeRefugesInfo = includeRefugesInfo,
                    demSource = demSource,
                    poiSource = poiSourceState.chosen ?: pausedSelection.poiSource,
                ),
            )
        }
    }
    val isDownloading = state is PhoneOfflineBundleDownloadState.Downloading
    LaunchedEffect(isDownloading) {
        if (isDownloading) showingBundleContent = false
    }
    val isBusy = isDownloading || uiState.isCheckingUpdates
    val showingRefreshResults = uiState.updateChecks.isNotEmpty()
    val canEditBundleContents =
        !isBusy &&
            (
                (state is PhoneOfflineBundleDownloadState.Idle && !showingRefreshResults) ||
                    (editingPaused && pausedSelection != null)
            )
    // A contents request from Settings only applies while the bundle can still be edited.
    LaunchedEffect(Unit) {
        if (!canEditBundleContents) showingBundleContent = false
    }
    val selectedArea = OamDownloadCatalog.areas.firstOrNull { it.id == selectedAreaId }
    val selectorState =
        PhoneOfflineBundleSelectorState(
            query = query,
            selectedAreaId = selectedAreaId,
            selectedAreaFolder = selectedAreaFolder,
            installedAreaIds = uiState.installedAreaIds,
            statusByAreaId = uiState.statusByAreaId,
            suggestedAreas = suggestedAreas,
        )

    if (showingBundleContent && canEditBundleContents) {
        PhoneOfflineBundleContentScreen(
            onBack = { showingBundleContent = false },
            onDismiss = onDismiss,
            allowMapAndPoi = pausedSelection?.localMapFileName == null,
            includeMap = includeMap,
            onIncludeMapChanged = {
                includeMap = it
                savePausedOptions()
            },
            poi = PhoneOfflineBundlePoiChoice(includePoi, poiSource),
            onPoiChanged = {
                includePoi = it.include
                poiSourceState.chosen = it.source
                savePausedOptions()
            },
            includeRouting = includeRouting,
            onIncludeRoutingChanged = {
                includeRouting = it
                savePausedOptions()
            },
            includeDem = includeDem,
            onIncludeDemChanged = {
                includeDem = it
                savePausedOptions()
            },
            includeRefugesInfo = includeRefugesInfo,
            onIncludeRefugesInfoChanged = {
                includeRefugesInfo = it
                savePausedOptions()
            },
            demSource = demSource,
            onDemSourceChanged = {
                demSource = it
                savePausedOptions()
            },
        )
    } else {
        PhoneMapPopupDialog(
            title = stringResource(R.string.map_bundle_selector_title),
            onDismiss = onDismiss,
            // The download runs in its own service, so the popup can be hidden while it works.
            dismissEnabled = !uiState.isCheckingUpdates,
            titleAction = {
                IconButton(
                    onClick = { showingBundleContent = true },
                    enabled = canEditBundleContents,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = stringResource(R.string.map_bundle_action_open_contents),
                    )
                }
                IconButton(
                    onClick = if (showingRefreshResults) onClearUpdateChecks else onCheckForUpdates,
                    enabled = !isBusy && uiState.installedBundles.isNotEmpty(),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Update,
                        contentDescription = stringResource(R.string.map_bundle_action_refresh),
                    )
                }
            },
            text = {
                if (uiState.isCheckingUpdates) {
                    Text(stringResource(R.string.map_bundle_refresh_checking))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                } else if (state is PhoneOfflineBundleDownloadState.Downloading) {
                    phoneOfflineBundleDialogContent(
                        state = state,
                        selectorState = selectorState,
                        onQueryChanged = { query = it },
                        onAreaSelected = { selectedAreaId = it },
                        onFolderSelected = { selectedAreaFolder = it },
                        onFolderCleared = { selectedAreaFolder = null },
                    )
                } else if (showingRefreshResults && !editingPaused) {
                    PhoneOfflineBundleRefreshResults(
                        checks = uiState.updateChecks,
                        selectedAreaIds = uiState.selectedRefreshAreaIds,
                        onToggleSelection = onToggleRefreshSelection,
                        onBack = onClearUpdateChecks,
                    )
                } else {
                    phoneOfflineBundleDialogContent(
                        state = state,
                        selectorState = selectorState,
                        onQueryChanged = { query = it },
                        onAreaSelected = { selectedAreaId = it },
                        onFolderSelected = { selectedAreaFolder = it },
                        onFolderCleared = { selectedAreaFolder = null },
                    )
                }
            },
            confirmButton = {
                when {
                    state is PhoneOfflineBundleDownloadState.Downloading ->
                        Row(horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = onPause) {
                                Text(stringResource(R.string.map_bundle_action_pause))
                            }
                            TextButton(onClick = onStop) {
                                Text(stringResource(R.string.map_bundle_action_stop))
                            }
                        }
                    state is PhoneOfflineBundleDownloadState.Paused ->
                        TextButton(onClick = onResume, enabled = pausedSelection?.canDownload == true) {
                            Text(stringResource(R.string.map_bundle_action_resume))
                        }
                    state is PhoneOfflineBundleDownloadState.Stopped ->
                        TextButton(onClick = onResume) {
                            Text(stringResource(R.string.map_bundle_action_restart))
                        }
                    state is PhoneOfflineBundleDownloadState.Failed ->
                        TextButton(onClick = onResume) {
                            Text(stringResource(R.string.map_bundle_action_retry))
                        }
                    uiState.isCheckingUpdates ->
                        TextButton(onClick = {}, enabled = false) {
                            Text(stringResource(R.string.map_bundle_refresh_checking))
                        }
                    showingRefreshResults ->
                        TextButton(
                            enabled = uiState.selectedRefreshAreaIds.isNotEmpty(),
                            onClick = onRefreshSelected,
                        ) {
                            Text(
                                stringResource(
                                    R.string.map_bundle_action_refresh_selected,
                                    uiState.selectedRefreshAreaIds.size,
                                ),
                            )
                        }
                    else ->
                        TextButton(
                            enabled =
                                selectedArea != null &&
                                    (includeMap || includePoi || includeRouting || includeDem || includeRefugesInfo),
                            onClick = {
                                selectedArea?.let { area ->
                                    onStart(
                                        PhoneOfflineBundleSelection(
                                            area = area,
                                            includeMap = includeMap,
                                            includePoi = includePoi,
                                            includeRouting = includeRouting,
                                            includeDem = includeDem,
                                            demSource = demSource,
                                            includeRefugesInfo = includeRefugesInfo,
                                            poiSource = poiSource,
                                        ),
                                    )
                                }
                            },
                        ) {
                            Text(stringResource(R.string.map_bundle_action_download))
                        }
                }
            },
            dismissButton = {
                if (isDownloading) {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.map_bundle_action_hide)) }
                } else if (!isBusy) {
                    PhoneOfflineBundleDismissButton(
                        state = state,
                        onDismiss = onDismiss,
                        onCancel = onCancel,
                    )
                }
            },
        )
    }
}

@Composable
private fun PhoneOfflineBundleDismissButton(
    state: PhoneOfflineBundleDownloadState,
    onDismiss: () -> Unit,
    onCancel: () -> Unit,
) {
    val canCancelDownload = state.canCancelSavedOperation()
    TextButton(onClick = if (canCancelDownload) onCancel else onDismiss) {
        Text(
            stringResource(
                if (canCancelDownload) R.string.common_action_cancel else R.string.common_action_close,
            ),
        )
    }
}

@Composable
@Suppress("LongParameterList") // Bundle-content controls stay bound to the download selection state.
private fun PhoneOfflineBundleContentScreen(
    onBack: () -> Unit,
    onDismiss: () -> Unit,
    allowMapAndPoi: Boolean,
    includeMap: Boolean,
    onIncludeMapChanged: (Boolean) -> Unit,
    poi: PhoneOfflineBundlePoiChoice,
    onPoiChanged: (PhoneOfflineBundlePoiChoice) -> Unit,
    includeRouting: Boolean,
    onIncludeRoutingChanged: (Boolean) -> Unit,
    includeDem: Boolean,
    onIncludeDemChanged: (Boolean) -> Unit,
    includeRefugesInfo: Boolean,
    onIncludeRefugesInfoChanged: (Boolean) -> Unit,
    demSource: PhoneOfflineDemSource,
    onDemSourceChanged: (PhoneOfflineDemSource) -> Unit,
) {
    PhoneMapPopupDialog(
        title = stringResource(R.string.map_bundle_content_title),
        onDismiss = onDismiss,
        titleAction = {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.map_bundle_action_back_to_download),
                )
            }
        },
        text = {
            bundleOptions(
                allowMapAndPoi = allowMapAndPoi,
                includeMap = includeMap,
                onIncludeMapChanged = onIncludeMapChanged,
                poi = poi,
                onPoiChanged = onPoiChanged,
                includeRouting = includeRouting,
                onIncludeRoutingChanged = onIncludeRoutingChanged,
                includeDem = includeDem,
                onIncludeDemChanged = onIncludeDemChanged,
                includeRefugesInfo = includeRefugesInfo,
                onIncludeRefugesInfoChanged = onIncludeRefugesInfoChanged,
                demSource = demSource,
                onDemSourceChanged = onDemSourceChanged,
            )
        },
        confirmButton = {
            TextButton(onClick = onBack) {
                Text(stringResource(R.string.common_action_done))
            }
        },
    )
}

@Composable
private fun PhoneOfflineBundleRefreshResults(
    checks: List<PhoneOfflineBundleUpdateCheck>,
    selectedAreaIds: Set<String>,
    onToggleSelection: (String) -> Unit,
    onBack: () -> Unit,
) {
    Column {
        Text(stringResource(R.string.map_bundle_refresh_results))
        LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
            items(checks, key = { it.bundle.areaId }) { check ->
                val selectable = check.canRefresh()
                ListItem(
                    headlineContent = { Text(check.bundle.areaLabel) },
                    supportingContent = {
                        Column {
                            Text(check.status.refreshLabel())
                            PhoneOfflineBundleOsmPoiFetchedLine(check.bundle)
                        }
                    },
                    trailingContent = {
                        Switch(
                            checked = check.bundle.areaId in selectedAreaIds,
                            onCheckedChange = { onToggleSelection(check.bundle.areaId) },
                            enabled = selectable,
                        )
                    },
                )
            }
        }
        TextButton(onClick = onBack) {
            Text(stringResource(R.string.map_bundle_action_back_to_download))
        }
    }
}

@Composable
private fun PhoneOfflineBundleUpdateStatus.refreshLabel(): String {
    val textResources = LocalResources.current
    return when (this) {
        PhoneOfflineBundleUpdateStatus.REPAIR_NEEDED -> textResources.getString(R.string.offline_bundle_repair_needed)
        PhoneOfflineBundleUpdateStatus.UPDATE_AVAILABLE ->
            textResources.getString(
                R.string.offline_bundle_update_available,
            )
        PhoneOfflineBundleUpdateStatus.UP_TO_DATE -> textResources.getString(R.string.offline_bundle_up_to_date)
        PhoneOfflineBundleUpdateStatus.UNKNOWN ->
            textResources.getString(
                R.string.offline_bundle_could_not_verify_retry_refresh,
            )
    }
}

@Composable
@Suppress(
    "LongMethod",
    "LongParameterList",
    "CyclomaticComplexMethod",
) // Dialog content renders the existing download state machine without changing its transitions.
private fun phoneOfflineBundleDialogContent(
    state: PhoneOfflineBundleDownloadState,
    selectorState: PhoneOfflineBundleSelectorState,
    onQueryChanged: (String) -> Unit,
    onAreaSelected: (String) -> Unit,
    onFolderSelected: (String) -> Unit,
    onFolderCleared: () -> Unit,
) {
    val textResources = LocalResources.current
    Column {
        when (state) {
            is PhoneOfflineBundleDownloadState.Downloading -> {
                Text(stringResource(state.progress.statusResource()))
                if (state.progress.detail.isNotBlank()) Text(state.progress.detail)
                BundleProgress(state.progress)
            }
            is PhoneOfflineBundleDownloadState.Paused -> {
                Text(stringResource(R.string.map_bundle_status_paused))
                if (state.progress.detail.isNotBlank()) Text(state.progress.detail)
                BundleProgress(state.progress)
            }
            is PhoneOfflineBundleDownloadState.Stopped -> {
                Text(stringResource(R.string.map_bundle_status_stopped))
                if (state.progress.detail.isNotBlank()) Text(state.progress.detail)
                BundleProgress(state.progress)
            }
            is PhoneOfflineBundleDownloadState.Completed -> {
                Text(stringResource(state.statusResource(), state.bundle.areaLabel))
                val unavailableCount =
                    state.bundle.unavailableRoutingFileNames.size +
                        state.bundle.unavailableDemTileIds.size
                if (unavailableCount > 0) {
                    Text(
                        textResources.getString(
                            R.string.offline_bundle_value_optional_coverage_tile_s_unavailable,
                            unavailableCount,
                        ),
                    )
                }
            }
            is PhoneOfflineBundleDownloadState.Failed -> {
                Text(stringResource(R.string.map_bundle_status_retry))
                state.context?.let { context ->
                    Text(stringResource(context.component.stringResource()))
                    context.fileName?.takeIf(String::isNotBlank)?.let { fileName -> Text(fileName) }
                    context.detail.takeIf(String::isNotBlank)?.let { detail ->
                        Text(detail)
                    } ?: Text(stringResource(state.reason.stringResource()))
                } ?: Text(stringResource(state.reason.stringResource()))
            }
            PhoneOfflineBundleDownloadState.Cancelled ->
                Text(stringResource(R.string.map_bundle_status_cancelled))
            PhoneOfflineBundleDownloadState.Idle ->
                run {
                    var websitesExpanded by rememberSaveable { mutableStateOf(false) }
                    PhoneOfflineBundleSourceLine()
                    PhoneOfflineBundleAreaSelector(
                        selectorState = selectorState,
                        onQueryChanged = onQueryChanged,
                        onAreaSelected = onAreaSelected,
                        onFolderSelected = onFolderSelected,
                        onFolderCleared = onFolderCleared,
                        listMaxHeight = if (websitesExpanded) 180.dp else 360.dp,
                    )
                    PhoneOfflineBundleOtherWebsites(
                        expanded = websitesExpanded,
                        onExpandedChange = { websitesExpanded = it },
                    )
                }
        }
    }
}

@Composable
@Suppress("LongParameterList", "ComplexCondition") // Each option remains directly bound to its control.
private fun bundleOptions(
    allowMapAndPoi: Boolean,
    includeMap: Boolean,
    onIncludeMapChanged: (Boolean) -> Unit,
    poi: PhoneOfflineBundlePoiChoice,
    onPoiChanged: (PhoneOfflineBundlePoiChoice) -> Unit,
    includeRouting: Boolean,
    onIncludeRoutingChanged: (Boolean) -> Unit,
    includeDem: Boolean,
    onIncludeDemChanged: (Boolean) -> Unit,
    includeRefugesInfo: Boolean,
    onIncludeRefugesInfoChanged: (Boolean) -> Unit,
    demSource: PhoneOfflineDemSource,
    onDemSourceChanged: (PhoneOfflineDemSource) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (allowMapAndPoi) {
            PhoneOfflineBundleCard {
                PhoneOfflineBundleSwitchRow(
                    title = stringResource(R.string.map_bundle_content_map),
                    checked = includeMap,
                    onCheckedChange = onIncludeMapChanged,
                )
            }
            PhoneOfflineBundlePoiOption(poi = poi, onPoiChanged = onPoiChanged)
        }
        if (allowMapAndPoi && !includeMap && (includeRouting || includeDem || includeRefugesInfo)) {
            Text(stringResource(R.string.offline_bundle_maps_must_be_installed_before_routing_elevation))
        }
        // Places from other sites, each with its own switch: they add to the POI choice and do not depend on it.
        PhoneOfflineBundleCard {
            PhoneOfflineBundleSwitchRow(
                title = "Refuges.info",
                detail = stringResource(R.string.offline_bundle_download_refuges_and_mountain_poi_for_this),
                checked = includeRefugesInfo,
                onCheckedChange = onIncludeRefugesInfoChanged,
            )
        }
        PhoneOfflineBundleCard {
            PhoneOfflineBundleSwitchRow(
                title = stringResource(R.string.offline_bundle_brouter_routing),
                detail = stringResource(R.string.offline_bundle_download_routing_packs_for_this_map),
                checked = includeRouting,
                onCheckedChange = onIncludeRoutingChanged,
            )
        }
        PhoneOfflineBundleCard {
            PhoneOfflineBundleSwitchRow(
                title = stringResource(R.string.map_tools_gpx_color_mode_elevation),
                detail = stringResource(demSource.labelResource()),
                checked = includeDem,
                onCheckedChange = onIncludeDemChanged,
            )
            if (includeDem) {
                Column(modifier = Modifier.selectableGroup()) {
                    PhoneOfflineDemSource.entries.forEach { source ->
                        PhoneOfflineBundleChoiceRow(
                            title = stringResource(source.shortLabelResource()),
                            detail = stringResource(source.detailLabelResource()),
                            selected = source == demSource,
                            onSelect = { onDemSourceChanged(source) },
                        )
                    }
                }
            }
        }
    }
}

internal val PHONE_BUNDLE_COUNTRY_FOLDERS = setOf("Canada", "Germany", "Russia", "USA")

internal fun phoneOfflineBundleAreaFolders(areas: List<OamDownloadArea>): List<Pair<String, List<OamDownloadArea>>> =
    areas
        .groupBy { it.continent }
        .toSortedMap()
        .map { (continent, folderAreas) -> continent to folderAreas.sortedBy { it.region } }

@Composable
private fun BundleProgress(progress: PhoneOfflineBundleProgress) {
    val context = LocalContext.current
    progress.percent?.let { percent ->
        LinearProgressIndicator(
            progress = { percent / 100f },
            modifier = Modifier.fillMaxWidth(),
        )
        Text("$percent%")
        return
    }
    val current = Formatter.formatFileSize(context, progress.bytesDownloaded)
    val totalBytes = progress.totalBytes
    if (progress.checking) {
        // Only files on the phone are being looked at, so there are no bytes to count.
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    } else if (totalBytes == null) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        Text(stringResource(R.string.map_bundle_progress_unknown, current))
    } else {
        val total = Formatter.formatFileSize(context, totalBytes)
        LinearProgressIndicator(
            progress = { (progress.bytesDownloaded.toFloat() / totalBytes).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth(),
        )
        Text(stringResource(R.string.map_bundle_progress_known, current, total))
    }
}

private fun PhoneOfflineBundleFailure.stringResource(): Int =
    when (this) {
        PhoneOfflineBundleFailure.NETWORK -> R.string.map_bundle_error_network
        PhoneOfflineBundleFailure.HTTP -> R.string.map_bundle_error_http
        PhoneOfflineBundleFailure.STORAGE -> R.string.map_bundle_error_storage
        PhoneOfflineBundleFailure.ARCHIVE -> R.string.map_bundle_error_archive
        PhoneOfflineBundleFailure.INVALID_MAP -> R.string.map_bundle_error_invalid_map
        PhoneOfflineBundleFailure.INVALID_POI -> R.string.map_bundle_error_invalid_poi
        PhoneOfflineBundleFailure.INVALID_REFUGES_INFO -> R.string.map_bundle_error_invalid_refuges
        PhoneOfflineBundleFailure.CANCELLED -> R.string.map_bundle_status_cancelled
    }

private fun PhoneOfflineBundleComponent.stringResource(): Int =
    when (this) {
        PhoneOfflineBundleComponent.MAP -> R.string.map_bundle_failure_map
        PhoneOfflineBundleComponent.POI -> R.string.map_bundle_failure_poi
        PhoneOfflineBundleComponent.ROUTING -> R.string.map_bundle_failure_routing
        PhoneOfflineBundleComponent.DEM -> R.string.map_bundle_failure_dem
        PhoneOfflineBundleComponent.REFUGES_INFO -> R.string.map_bundle_failure_refuges
    }
