package com.glancemap.glancemapcompanionapp.library

import com.glancemap.glancemapcompanionapp.map.routetools.PhoneRouteEditRequest
import com.glancemap.glancemapcompanionapp.map.tools.MapTool

/**
 * The route builder's id for a GPX it can change: a saved route, recordings included, or a folder GPX the app may
 * write; null for a GPX received from the watch or a read-only folder file.
 */
internal fun PhoneLibraryItem.editableRouteId(): String? =
    when (this) {
        is PhoneLibraryItem.Gpx -> route.id
        is PhoneLibraryItem.FolderGpx -> item.id.takeIf { item.isEditable }
        else -> null
    }

/**
 * Edit GPX: opens GPX tools on the map with the builder already modifying [item]. Opening the tool replaces the
 * Library panel, so the Library closes with it.
 */
internal fun editLibraryGpx(
    item: PhoneLibraryItem,
    openTool: (MapTool) -> Unit,
) {
    val routeId = item.editableRouteId() ?: return
    PhoneRouteEditRequest.request(routeId)
    openTool(MapTool.GPX_TOOLS)
}
