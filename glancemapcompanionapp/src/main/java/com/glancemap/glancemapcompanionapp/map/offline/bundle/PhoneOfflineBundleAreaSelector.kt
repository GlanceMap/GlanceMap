package com.glancemap.glancemapcompanionapp.map.offline.bundle

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.trailcore.oam.OamDownloadArea
import com.glancemap.trailcore.oam.OamDownloadCatalog
import com.glancemap.trailcore.oam.areasForLocation

@Suppress(
    "CyclomaticComplexMethod",
    "LongMethod",
    "LongParameterList",
) // Keeps the existing branch order, explicit inputs unchanged.
@Composable
internal fun PhoneOfflineBundleAreaSelector(
    selectorState: PhoneOfflineBundleSelectorState,
    onQueryChanged: (String) -> Unit,
    onAreaSelected: (String) -> Unit,
    onFolderSelected: (String) -> Unit,
    onFolderCleared: () -> Unit,
    listMaxHeight: Dp = 360.dp,
) {
    val areaFolders =
        remember { phoneOfflineBundleAreaFolders(OamDownloadCatalog.areas) }
    val areaSearchQueryNormalized = selectorState.query.trim()
    val matchingAreas =
        remember(areaSearchQueryNormalized, selectorState.selectedAreaFolder) {
            OamDownloadCatalog.areas
                .asSequence()
                .filter { area ->
                    selectorState.selectedAreaFolder == null ||
                        area.continent == selectorState.selectedAreaFolder
                }.filter { area ->
                    areaSearchQueryNormalized.isBlank() ||
                        area.region.contains(areaSearchQueryNormalized, ignoreCase = true) ||
                        area.continent.contains(areaSearchQueryNormalized, ignoreCase = true)
                }.sortedWith(compareBy<OamDownloadArea> { it.continent }.thenBy { it.region })
                .toList()
        }
    val showingAreaResults = areaSearchQueryNormalized.isNotBlank() || selectorState.selectedAreaFolder != null
    val countriesLabel = stringResource(R.string.map_bundle_countries)
    val regionsLabel = stringResource(R.string.map_bundle_regions)
    TextField(
        value = selectorState.query,
        onValueChange = onQueryChanged,
        label = { Text(stringResource(R.string.map_bundle_search_label)) },
        modifier = Modifier.fillMaxWidth(),
    )
    LazyColumn(modifier = Modifier.heightIn(max = listMaxHeight)) {
        if (!showingAreaResults) {
            phoneOfflineBundleSuggestedGroup(selectorState, onAreaSelected)
            val (countryFolders, regionFolders) =
                areaFolders.partition { (folder, _) -> folder in PHONE_BUNDLE_COUNTRY_FOLDERS }
            phoneOfflineBundleFolderGroup(
                label = countriesLabel,
                folders = countryFolders,
                selectedAreaId = selectorState.selectedAreaId,
                onFolderSelected = onFolderSelected,
            )
            phoneOfflineBundleFolderGroup(
                label = regionsLabel,
                folders = regionFolders,
                selectedAreaId = selectorState.selectedAreaId,
                onFolderSelected = onFolderSelected,
            )
        } else {
            if (selectorState.selectedAreaFolder != null) {
                item {
                    TextButton(onClick = onFolderCleared) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = null,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.map_bundle_back_to_folders))
                    }
                }
            }
            items(matchingAreas, key = { it.id }) { area ->
                val isSelected = area.id == selectorState.selectedAreaId
                TextButton(
                    onClick = { onAreaSelected(area.id) },
                    modifier = Modifier.fillMaxWidth(),
                    colors =
                        ButtonDefaults.textButtonColors(
                            containerColor =
                                if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                            contentColor =
                                if (isSelected) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                        ),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(area.region)
                            Text(
                                stringResource(
                                    R.string.map_bundle_area_sizes,
                                    area.mapSizeLabel,
                                    area.poiSizeLabel,
                                ),
                            )
                            if (area.id in selectorState.installedAreaIds) {
                                Text(stringResource(R.string.map_bundle_area_installed))
                            } else if (
                                selectorState.statusByAreaId[area.id]?.status ==
                                PhoneOfflineBundleStatus.RECOVERY_NEEDED
                            ) {
                                Text(stringResource(R.string.map_bundle_area_recovery))
                            } else if (selectorState.statusByAreaId[area.id]?.status ==
                                PhoneOfflineBundleStatus.PARTIAL
                            ) {
                                Text(stringResource(R.string.map_bundle_area_partial))
                            }
                        }
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = stringResource(R.string.map_bundle_area_selected),
                            )
                        }
                    }
                }
            }
        }
    }
    if (showingAreaResults && matchingAreas.isEmpty()) {
        Text(
            text = stringResource(R.string.map_bundle_no_areas),
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

/**
 * The areas covering the user's location, smallest first, above the folders, like the watch's suggested
 * bundles. Nothing shows without a location, so the manual list stays as it was.
 */
private fun LazyListScope.phoneOfflineBundleSuggestedGroup(
    selectorState: PhoneOfflineBundleSelectorState,
    onAreaSelected: (String) -> Unit,
) {
    if (selectorState.suggestedAreas.isEmpty()) return
    item(key = "suggested-label") {
        Text(text = stringResource(R.string.map_bundle_suggested_for_location), modifier = Modifier.fillMaxWidth())
    }
    items(selectorState.suggestedAreas, key = { "suggested-${it.id}" }) { area ->
        ListItem(
            headlineContent = { Text(area.region) },
            supportingContent = {
                Text(stringResource(R.string.map_bundle_area_sizes, area.mapSizeLabel, area.poiSizeLabel))
            },
            leadingContent = { Icon(imageVector = Icons.Filled.MyLocation, contentDescription = null) },
            trailingContent = {
                if (area.id == selectorState.selectedAreaId) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = stringResource(R.string.map_bundle_area_selected),
                    )
                }
            },
            modifier = Modifier.fillMaxWidth().clickable { onAreaSelected(area.id) },
        )
    }
}

/** The bundle areas covering a location, or none when the location is unknown. */
internal fun phoneOfflineBundleSuggestedAreas(
    latitude: Double?,
    longitude: Double?,
): List<OamDownloadArea> =
    if (latitude == null || longitude == null) {
        emptyList()
    } else {
        OamDownloadCatalog.areasForLocation(latitude, longitude)
    }

private fun LazyListScope.phoneOfflineBundleFolderGroup(
    label: String,
    folders: List<Pair<String, List<OamDownloadArea>>>,
    selectedAreaId: String?,
    onFolderSelected: (String) -> Unit,
) {
    if (folders.isEmpty()) return
    item { Text(text = label, modifier = Modifier.fillMaxWidth()) }
    folders.forEach { (folder, folderAreas) ->
        val hasSelectedArea = folderAreas.any { it.id == selectedAreaId }
        item {
            ListItem(
                headlineContent = { Text(folder) },
                supportingContent = {
                    Text(
                        stringResource(
                            if (hasSelectedArea) {
                                R.string.map_bundle_folder_area_count_selected
                            } else {
                                R.string.map_bundle_folder_area_count
                            },
                            folderAreas.size,
                        ),
                    )
                },
                leadingContent = {
                    Icon(imageVector = Icons.Filled.Folder, contentDescription = null)
                },
                modifier = Modifier.fillMaxWidth().clickable { onFolderSelected(folder) },
            )
        }
    }
}

internal data class PhoneOfflineBundleSelectorState(
    val query: String,
    val selectedAreaId: String?,
    val selectedAreaFolder: String?,
    val installedAreaIds: Set<String>,
    val statusByAreaId: Map<String, PhoneOfflineBundleHealth>,
    /** The areas covering the user's location, shown first; empty without a location. */
    val suggestedAreas: List<OamDownloadArea> = emptyList(),
)
