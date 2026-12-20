package com.glancemap.glancemapcompanionapp.library

import android.net.Uri
import androidx.annotation.StringRes
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.MapLibraryAction
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxItem
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneInstalledBundle
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundleHealth
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoi
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSource
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorageLocation
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRoute
import com.glancemap.glancemapcompanionapp.routes.Trip
import org.mapsforge.core.model.BoundingBox
import java.io.File

internal enum class PhoneLibraryFilter(
    @StringRes val label: Int,
    val tool: MapTool?,
) {
    GPX(R.string.library_routes_label, MapTool.GPX),
    POIS(R.string.library_filter_pois, MapTool.POI),
    MAPS(R.string.map_tool_maps_title, MapTool.MAPS),
    BUNDLES(R.string.library_filter_bundles, null),
}

internal sealed interface PhoneLibraryItem {
    val key: String
    val title: String
    val filter: PhoneLibraryFilter

    data class Gpx(
        val route: RouteLibraryRoute,
        /** The estimate for its Hike | Bike when the saved one is for the other activity; null shows the saved one. */
        val activityEstimateSeconds: Double? = null,
    ) : PhoneLibraryItem {
        override val key = "gpx/${route.id}"
        override val title = route.displayName
        override val filter = PhoneLibraryFilter.GPX
    }

    data class FolderGpx(
        val item: PhoneMapGpxItem,
        val summary: PhoneLibraryGpxSummary? = null,
    ) : PhoneLibraryItem {
        override val key = "gpx/${item.id}"
        override val title = item.displayName
        override val filter = PhoneLibraryFilter.GPX
    }

    data class ReceivedGpx(
        val file: File,
        val sizeBytes: Long,
        val modifiedMillis: Long,
        val summary: PhoneLibraryGpxSummary? = null,
    ) : PhoneLibraryItem {
        // A later export may reuse a filename after the old received copy is removed.
        val exportId = "${file.name}:$sizeBytes:$modifiedMillis"
        override val key = "received/${file.absolutePath}"
        override val title = file.name
        override val filter = PhoneLibraryFilter.GPX
    }

    data class Pois(
        val source: PhoneMapPoiSource,
    ) : PhoneLibraryItem {
        override val key = "poi/${source.fileName}"
        override val title = source.fileName
        override val filter = PhoneLibraryFilter.POIS
    }

    data class OfflineMap(
        val map: PhoneOfflineMap,
        val sizeBytes: Long?,
        val coverage: PhoneLibraryMapCoverage? = null,
    ) : PhoneLibraryItem {
        override val key = "offline/${map.selectionIdentity}"
        override val title = map.displayName
        override val filter = PhoneLibraryFilter.MAPS
    }

    data class Bundle(
        val bundle: PhoneInstalledBundle,
        val health: PhoneOfflineBundleHealth,
        val map: PhoneOfflineMap?,
        val capabilities: List<PhoneLibraryOfflineCapability> = emptyList(),
    ) : PhoneLibraryItem {
        override val key = "bundle/${bundle.areaId}"
        override val title = bundle.areaLabel
        override val filter = PhoneLibraryFilter.BUNDLES
    }

    data class OfflineData(
        val file: File,
        val relativePath: String,
        val section: PhoneLibraryOfflineSection,
        val sizeBytes: Long,
        val modifiedMillis: Long,
        val isUsable: Boolean,
        val coverage: BoundingBox?,
        val areaNames: List<String>,
        val storageLocation: PhoneOfflineStorageLocation,
    ) : PhoneLibraryItem {
        override val key = "offline-data/${section.name}/$relativePath"
        override val title = file.name
        override val filter = PhoneLibraryFilter.BUNDLES
    }
}

internal data class PhoneLibraryRowState(
    val item: PhoneLibraryItem,
    val enabled: Boolean,
    val organization: PhoneLibraryOrganization = PhoneLibraryOrganization(),
    val guidanceEnabled: Boolean = false,
    val guidanceLoading: Boolean = false,
    /** Null outside selection mode; otherwise whether this row is ticked. */
    val selected: Boolean? = null,
    val onToggleSelected: (PhoneLibraryItem) -> Unit = {},
    val onSelect: ((PhoneLibraryItem) -> Unit)? = null,
    val onMoveToFolder: ((PhoneLibraryItem) -> Unit)? = null,
    val watchKnown: Boolean = true,
    /** A paired watch holds this GPX. */
    val onWatch: Boolean = false,
    val routeUri: suspend (String) -> Uri? = { null },
    val onStartGuidance: (PhoneLibraryItem) -> Unit = {},
    val onSendGpx: (PhoneLibraryItem) -> Unit = {},
    val onOpenGpxInNewHikeTab: ((PhoneLibraryItem) -> Unit)? = null,
    val onGpxAppearance: ((PhoneLibraryItem) -> Unit)? = null,
    val onRenameRoute: suspend (String, String) -> Unit = { _, _ -> },
    val onDeleteRoute: suspend (String) -> Unit = {},
)

internal data class PhoneLibraryListState(
    val items: List<PhoneLibraryItem>,
    val filter: PhoneLibraryFilter,
    val isLoading: Boolean = false,
    val isImporting: Boolean = false,
    val message: String? = null,
    val organization: PhoneLibraryOrganization = PhoneLibraryOrganization(),
    val searchOpen: Boolean = false,
    /** The Routes tab is showing Trips, whose ⋮ keeps only the actions that do not act on the route list. */
    val tripsShown: Boolean = false,
)

internal data class PhoneLibraryHeaderActions(
    val searchOpen: Boolean = false,
    val onToggleSearch: () -> Unit = {},
    val onSettings: (MapTool) -> Unit = {},
    /** The open tab's list menu, drawn after settings. */
    val menu: PhoneLibraryHeaderMenuSlot? = null,
)

internal data class PhoneLibraryActions(
    val onRefresh: () -> Unit,
    val onImportGpx: (Uri, Boolean, String?) -> Unit,
    val onOpenMapTools: (MapTool) -> Unit,
    val onOpenSettings: (MapTool) -> Unit,
    val onMapAction: (MapLibraryAction) -> Unit,
    val onSendGpx: (PhoneLibraryItem) -> Unit,
    val onFilterChanged: (PhoneLibraryFilter) -> Unit,
    /** Where the open tab's list menu is drawn: the header row beside search and settings. */
    val headerMenu: PhoneLibraryHeaderMenuSlot? = null,
    /** Watch activity sync; null while the menu's Watch switch is off. */
    val watchSync: PhoneLibraryWatchSync? = null,
    val organization: PhoneLibraryOrganizationActions = PhoneLibraryOrganizationActions(),
    val onMoveItem: (PhoneLibraryItem) -> Unit = {},
    val onSelectItem: (PhoneLibraryItem) -> Unit = {},
    val onPoiCategoriesVisible: (String, Set<Int>, Boolean) -> Unit = { _, _, _ -> },
    /** A category's "Show from far away" switch, applied to it and its sub-categories. */
    val onPoiCategoriesFar: (String, Set<Int>, Boolean) -> Unit = { _, _, _ -> },
    val loadCategoryPois: suspend (String, Set<Int>) -> List<PhoneMapPoi> = { _, _ -> emptyList() },
    val onPoiVisible: suspend (PhoneMapPoi, Boolean) -> Unit = { _, _ -> },
    val onRenameUserPoi: suspend (PhoneMapPoi, String) -> Unit = { _, _ -> },
    /** Deletes in the background; the callback runs if it failed and the POI is back. */
    val onDeleteUserPoi: (PhoneMapPoi, onFailed: () -> Unit) -> Unit = { _, _ -> },
    val onGpxAppearance: (PhoneLibraryItem) -> Unit = {},
    val onFolderGpxAppearance: (PhoneLibraryFolder) -> Unit = {},
    val onImportOfflineFiles: (List<Uri>, PhoneLibraryOfflineSection) -> Unit = { _, _ -> },
    val guidanceStartingKey: String? = null,
    val guidanceActive: Boolean = false,
    val watchKnown: Boolean = true,
    val routeUri: suspend (String) -> Uri? = { null },
    val onStartGuidance: (PhoneLibraryItem) -> Unit = {},
    val onOpenGpxInNewHikeTab: ((PhoneLibraryItem) -> Unit)? = null,
    /** Opens a trip as Activity's trip tab, from a folder the trip made. */
    val onOpenTrip: ((Trip) -> Unit)? = null,
    val onRenameRoute: suspend (String, String) -> Unit = { _, _ -> },
    val onDeleteRoute: suspend (String) -> Unit = {},
    val trips: PhoneLibraryTrips? = null,
    /** Snap to trails for a recording, with its folder and Hike/Bike type as the Library shows them. */
    val onSnapToTrails: ((PhoneLibraryItem, PhoneLibraryEntryOrganization) -> Unit)? = null,
)

internal fun phoneLibraryItems(
    routes: List<RouteLibraryRoute>,
    localFiles: List<PhoneLibraryItem>,
    pois: List<PhoneMapPoiSource>,
    gpxItems: List<PhoneMapGpxItem> = emptyList(),
): List<PhoneLibraryItem> {
    val importedExports = routes.mapNotNull(RouteLibraryRoute::sourceExportId).toSet()
    val managedIds = routes.map(RouteLibraryRoute::id).toSet()
    return routes.sortedByDescending(RouteLibraryRoute::importedAtMillis).map(PhoneLibraryItem::Gpx) +
        gpxItems.filterNot { it.id in managedIds }.map(PhoneLibraryItem::FolderGpx) +
        localFiles.filterNot { it is PhoneLibraryItem.ReceivedGpx && it.exportId in importedExports } +
        pois.map(PhoneLibraryItem::Pois)
}

internal fun filterPhoneLibraryItems(
    items: List<PhoneLibraryItem>,
    filter: PhoneLibraryFilter,
    query: String,
): List<PhoneLibraryItem> =
    items.filter { item ->
        (item.filter == filter) &&
            item.title.contains(query.trim(), ignoreCase = true)
    }

internal fun receivedPhoneLibraryFiles(directory: File): List<PhoneLibraryItem.ReceivedGpx> =
    directory
        .listFiles()
        .orEmpty()
        .filter { it.isFile && !it.isHidden && it.extension.equals("gpx", ignoreCase = true) }
        .sortedByDescending(File::lastModified)
        .map { PhoneLibraryItem.ReceivedGpx(it, it.length(), it.lastModified()) }
