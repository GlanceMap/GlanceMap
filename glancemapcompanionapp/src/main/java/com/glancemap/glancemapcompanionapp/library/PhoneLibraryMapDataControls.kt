package com.glancemap.glancemapcompanionapp.library

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.QuestionMark
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.PhoneMapDataRequest
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineDemSource
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsMapsActions
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsMapsState

/** Elevation and routing status for one offline map; tapping either opens the download dialog. */
@Composable
internal fun LibraryMapDataBadges(
    item: PhoneLibraryItem.OfflineMap,
    source: PhoneOfflineDemSource,
    enabled: Boolean,
    onOpen: () -> Unit,
) {
    val coverage = item.coverage
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        MapDataBadge(
            PhoneLibraryMapDataBadge(
                R.string.library_offline_elevation,
                Icons.Filled.Landscape,
                coverage?.requiredElevationTiles,
                coverage?.availableElevationTiles ?: 0,
                "library-map-data-elevation-${item.key}",
                coverage?.elevationSources?.get(source)?.unavailableNowhereElse ?: 0,
            ),
            enabled,
            onOpen,
        )
        MapDataBadge(
            PhoneLibraryMapDataBadge(
                R.string.library_offline_routing,
                Icons.AutoMirrored.Filled.AltRoute,
                coverage?.requiredRoutingFiles,
                coverage?.availableRoutingFiles ?: 0,
                "library-map-data-routing-${item.key}",
                coverage?.unavailableRoutingFiles ?: 0,
            ),
            enabled,
            onOpen,
        )
    }
}

@Composable
internal fun LibraryMapDataDialog(
    item: PhoneLibraryItem.OfflineMap,
    state: MapToolsMapsState,
    actions: MapToolsMapsActions,
    onDismiss: () -> Unit,
) {
    val coverage = item.coverage
    val source = state.settings.demSource
    val needs = remember(coverage, source) { coverage?.dataNeeds(source) ?: PhoneLibraryMapDataNeeds() }
    var request by remember(item.key, coverage, source) {
        mutableStateOf(
            PhoneMapDataRequest(
                includeElevation = needs.elevationIncomplete && needs.missingElevation > 0,
                includeRouting = needs.routingIncomplete,
            ),
        )
    }
    var startFailed by remember(item.key) { mutableStateOf(false) }
    val hasBounds = coverage?.bounds != null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.library_map_data_title, item.title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LibraryMapDataChoices(PhoneLibraryMapDataChoice(coverage, source, needs, request)) { request = it }
                if (coverage?.hasDataOnPhone(source) == true) {
                    LibraryMapDataUpdateSection(
                        LibraryMapDataUpdateTarget(coverage.bounds, source, !state.offlineDataDownloadBusy) { update ->
                            if (actions.onDownloadMapData(item.map, update)) onDismiss() else startFailed = true
                        },
                    )
                }
                if (!hasBounds) Text(stringResource(R.string.library_map_data_no_bounds))
                if (state.offlineDataDownloadBusy || startFailed) Text(stringResource(R.string.library_map_data_busy))
            }
        },
        confirmButton = {
            TextButton(
                enabled =
                    needs.action(request) == PhoneLibraryMapDataAction.DOWNLOAD &&
                        hasBounds &&
                        !state.offlineDataDownloadBusy,
                modifier = Modifier.testTag("library-map-data-start"),
                onClick = { if (actions.onDownloadMapData(item.map, request)) onDismiss() else startFailed = true },
            ) { Text(stringResource(R.string.library_map_data_download)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) }
        },
    )
}

private data class PhoneLibraryMapDataChoice(
    val coverage: PhoneLibraryMapCoverage?,
    val source: PhoneOfflineDemSource,
    val needs: PhoneLibraryMapDataNeeds,
    val request: PhoneMapDataRequest,
)

@Composable
private fun LibraryMapDataChoices(
    choice: PhoneLibraryMapDataChoice,
    onChange: (PhoneMapDataRequest) -> Unit,
) {
    val request = choice.request
    val needs = choice.needs
    LibraryMapCoverageLabels(choice.coverage, choice.source)
    MapDataSwitch(stringResource(R.string.library_offline_elevation), request.includeElevation, "elevation") {
        onChange(request.copy(includeElevation = it))
    }
    MapDataSwitch(stringResource(R.string.library_map_data_brouter), request.includeRouting, "routing") {
        onChange(request.copy(includeRouting = it))
    }
    val unavailable = needs.unavailableSelected(request)
    if (unavailable > 0) {
        MapDataSwitch(
            pluralStringResource(R.plurals.library_map_data_retry_unavailable, unavailable, unavailable),
            request.retryUnavailable,
            "retry",
        ) { onChange(request.copy(retryUnavailable = it)) }
    }
    if (choice.coverage?.bounds != null && needs.action(request) == PhoneLibraryMapDataAction.ALREADY_ON_PHONE) {
        Text(
            stringResource(R.string.library_map_data_already_on_phone),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.testTag("library-map-data-already"),
        )
    }
    Text(stringResource(R.string.library_map_data_shared), style = MaterialTheme.typography.bodySmall)
}

private data class PhoneLibraryMapDataBadge(
    @StringRes val label: Int,
    val icon: ImageVector,
    val required: Int?,
    val available: Int,
    val tag: String,
    val unavailable: Int = 0,
)

// The symbol carries the status so it never depends on colour alone.
private fun PhoneLibraryMapDataStatus.icon(): ImageVector =
    when (this) {
        PhoneLibraryMapDataStatus.READY -> Icons.Filled.Check
        PhoneLibraryMapDataStatus.PARTIAL -> Icons.Filled.Contrast
        PhoneLibraryMapDataStatus.MISSING -> Icons.Filled.Download
        PhoneLibraryMapDataStatus.NOT_REQUIRED -> Icons.Filled.Remove
        PhoneLibraryMapDataStatus.UNKNOWN -> Icons.Filled.QuestionMark
        PhoneLibraryMapDataStatus.UNAVAILABLE -> Icons.Filled.Remove
    }

@Composable
private fun MapDataBadge(
    badge: PhoneLibraryMapDataBadge,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val description =
        libraryMapCoverageText(stringResource(badge.label), badge.required, badge.available, badge.unavailable)
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.testTag(badge.tag).semantics { contentDescription = description },
    ) {
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Icon(badge.icon, contentDescription = null, modifier = Modifier.size(16.dp))
            Icon(
                phoneLibraryMapDataStatus(badge.required, badge.available, badge.unavailable).icon(),
                contentDescription = null,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@Composable
private fun MapDataSwitch(
    label: String,
    checked: Boolean,
    tag: String,
    onChange: (Boolean) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange, modifier = Modifier.testTag("library-map-data-$tag"))
    }
}

/**
 * Scans again when an offline download stops being busy. A run that changed no file does not bump the offline
 * data version, yet it may have learned which files the servers do not have.
 */
@Composable
internal fun LibraryOfflineDownloadFinishedEffect(
    busy: Boolean,
    onFinished: () -> Unit,
) {
    var wasBusy by remember { mutableStateOf(busy) }
    LaunchedEffect(busy) {
        if (wasBusy && !busy) onFinished()
        wasBusy = busy
    }
}
