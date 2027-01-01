package com.glancemap.glancemapcompanionapp.map.routetools

import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxItem
import java.util.concurrent.atomic.AtomicReference

/**
 * A GPX another page (the Library's Edit GPX) asked the route builder to edit. It is set just before GPX tools
 * opens on the map and taken once by the builder as it opens, so it never outlives that opening.
 */
internal object PhoneRouteEditRequest {
    private val pending = AtomicReference<String?>(null)

    fun request(routeId: String) {
        pending.set(routeId)
    }

    fun take(): String? = pending.getAndSet(null)
}

/** Opens the builder on Modify route with [routeId] chosen, as if picked in the GPX tools panel. */
internal fun PhoneRouteToolsViewModel.startEditing(
    editableRoutes: List<PhoneMapGpxItem>,
    routeId: String,
) {
    openBuilder(editableRoutes)
    chooseToolKind(PhoneRouteToolKind.MODIFY)
    selectRoute(routeId)
}
