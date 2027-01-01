package com.glancemap.glancemapcompanionapp.map.offline.bundle

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cottage
import androidx.compose.material.icons.filled.Festival
import androidx.compose.material.icons.filled.LocalParking
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.Wc
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.refuges.CompanionFilterChipColors
import com.glancemap.glancemapcompanionapp.refuges.defaultOsmPoiCategoryIds
import com.glancemap.glancemapcompanionapp.refuges.osmPoiImportCategories

/** The POI switch's value and where its file comes from, passed to the contents page as one value. */
internal data class PhoneOfflineBundlePoiChoice(
    val include: Boolean,
    val source: PhoneOfflineBundlePoiSource,
)

/**
 * The POI choice on the contents page. Until the user picks one it follows the paused download, or else the saved
 * choice of the selected installed bundle, so reopening the page for that bundle shows what it was made with.
 */
@Stable
internal class PhoneOfflineBundlePoiSourceState {
    var chosen by mutableStateOf<PhoneOfflineBundlePoiSource?>(null)

    fun current(
        paused: PhoneOfflineBundlePoiSource?,
        saved: PhoneOfflineBundlePoiSource?,
    ): PhoneOfflineBundlePoiSource = chosen ?: paused ?: saved ?: PhoneOfflineBundlePoiSource.ALL

    companion object {
        /** The kind, then its categories, so a choice with every type switched off is kept as it is. */
        val Saver =
            listSaver<PhoneOfflineBundlePoiSourceState, String>(
                save = { state -> state.chosen?.let { listOf(it.kind.name) + it.osmCategoryIds }.orEmpty() },
                restore = { saved ->
                    PhoneOfflineBundlePoiSourceState().apply {
                        val kind = PhoneOfflineBundlePoiSourceKind.valueOf(saved.first())
                        chosen = PhoneOfflineBundlePoiSource(kind, saved.drop(1).toSet())
                    }
                },
            )
    }
}

@Composable
internal fun rememberPhoneOfflineBundlePoiSourceState(
    optionKey: String?,
    editingPaused: Boolean,
): PhoneOfflineBundlePoiSourceState =
    rememberSaveable(optionKey, editingPaused, saver = PhoneOfflineBundlePoiSourceState.Saver) {
        PhoneOfflineBundlePoiSourceState()
    }

/** The POI card: its switch and, while it is on, where the POI file comes from. */
@Composable
internal fun PhoneOfflineBundlePoiOption(
    poi: PhoneOfflineBundlePoiChoice,
    onPoiChanged: (PhoneOfflineBundlePoiChoice) -> Unit,
) {
    PhoneOfflineBundleCard {
        PhoneOfflineBundleSwitchRow(
            title = stringResource(R.string.transfer_download_poi_label),
            detail = if (poi.include) poi.source.summary() else null,
            checked = poi.include,
            onCheckedChange = { onPoiChanged(poi.copy(include = it)) },
        )
        if (poi.include) {
            PhoneOfflineBundlePoiSourceOptions(
                source = poi.source,
                onSourceChanged = { onPoiChanged(poi.copy(source = it)) },
            )
        }
    }
}

@Composable
private fun PhoneOfflineBundlePoiSource.summary(): String =
    if (isOsm) {
        stringResource(R.string.map_bundle_poi_type_count, osmCategoryIds.size, osmPoiImportCategories().size)
    } else {
        stringResource(R.string.map_bundle_poi_source_all)
    }

/** Every place from OpenAndroMaps, or chosen types from OpenStreetMap with a chip for each. */
@Composable
internal fun PhoneOfflineBundlePoiSourceOptions(
    source: PhoneOfflineBundlePoiSource,
    onSourceChanged: (PhoneOfflineBundlePoiSource) -> Unit,
) {
    var lastOsmCategoryIds by remember {
        mutableStateOf(source.osmCategoryIds.ifEmpty { defaultOsmPoiCategoryIds() })
    }
    Column(modifier = Modifier.selectableGroup()) {
        PhoneOfflineBundleChoiceRow(
            title = stringResource(R.string.map_bundle_poi_source_all),
            detail = stringResource(R.string.map_bundle_poi_from, OPEN_ANDRO_MAPS_NAME),
            selected = !source.isOsm,
            onSelect = { onSourceChanged(PhoneOfflineBundlePoiSource.ALL) },
            modifier = Modifier.testTag("bundle-poi-source-all"),
        )
        PhoneOfflineBundleChoiceRow(
            title = stringResource(R.string.map_bundle_poi_source_osm),
            detail = stringResource(R.string.map_bundle_poi_from, "OpenStreetMap"),
            selected = source.isOsm,
            onSelect = { onSourceChanged(PhoneOfflineBundlePoiSource.osm(lastOsmCategoryIds)) },
            modifier = Modifier.testTag("bundle-poi-source-osm"),
        )
    }
    if (source.isOsm) {
        PhoneOfflineBundleOsmCategoryChips(
            selectedIds = source.osmCategoryIds,
            onSelectedIdsChanged = { ids ->
                lastOsmCategoryIds = ids
                onSourceChanged(PhoneOfflineBundlePoiSource.osm(ids))
            },
        )
    }
}

/** The OpenStreetMap import categories; the last selected one cannot be turned off. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PhoneOfflineBundleOsmCategoryChips(
    selectedIds: Set<String>,
    onSelectedIdsChanged: (Set<String>) -> Unit,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        osmPoiImportCategories().forEach { category ->
            val selected = category.id in selectedIds
            FilterChip(
                selected = selected,
                onClick = {
                    val updated = if (selected) selectedIds - category.id else selectedIds + category.id
                    if (updated.isNotEmpty()) onSelectedIdsChanged(updated)
                },
                label = { Text(stringResource(category.labelResource)) },
                leadingIcon = {
                    Icon(
                        imageVector = osmPoiCategoryIcon(category.id),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
                colors = CompanionFilterChipColors(),
                modifier = Modifier.testTag("bundle-poi-category-${category.id}"),
            )
        }
    }
}

/** In the update results: when an OpenStreetMap POI file was last fetched. */
@Composable
internal fun PhoneOfflineBundleOsmPoiFetchedLine(bundle: PhoneInstalledBundle) {
    if (!bundle.poiSource.isOsm) return
    val fetchedAt = bundle.poiFetchedAtMillis ?: return
    val date = DateFormat.getMediumDateFormat(LocalContext.current).format(fetchedAt)
    Text(
        text = stringResource(R.string.map_bundle_poi_osm_fetched_on, date),
        style = MaterialTheme.typography.bodySmall,
    )
}

private fun osmPoiCategoryIcon(categoryId: String): ImageVector =
    when (categoryId) {
        "huts" -> Icons.Filled.Cottage
        "water" -> Icons.Filled.WaterDrop
        "toilets" -> Icons.Filled.Wc
        "food" -> Icons.Filled.Restaurant
        "parking" -> Icons.Filled.LocalParking
        "peaks" -> Icons.Filled.Terrain
        "camping" -> Icons.Filled.Festival
        "viewpoints" -> Icons.Filled.Visibility
        else -> Icons.Filled.Place
    }
