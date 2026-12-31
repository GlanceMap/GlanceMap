package com.glancemap.glancemapcompanionapp.routes

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

private const val WATCH_ROUTE_EXPORT_PREFIX = "watch:"

/** Lets open screens reload when a background receive adds a route. */
internal object RouteLibraryUpdates {
    private val changed =
        MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val changes = changed.asSharedFlow()

    fun notifyChanged() {
        changed.tryEmit(Unit)
    }
}

internal sealed interface WatchRouteImport {
    val route: RouteLibraryRoute

    data class Added(
        override val route: RouteLibraryRoute,
    ) : WatchRouteImport

    data class AlreadyInLibrary(
        override val route: RouteLibraryRoute,
    ) : WatchRouteImport

    /** Release builds rename these classes, so diagnostics log this label instead of the class name. */
    val diagnosticLabel: String
        get() =
            when (this) {
                is Added -> "added"
                is AlreadyInLibrary -> "already_in_library"
            }
}

/** What makes a file received from the watch a recording, whether it was imported on its own or by hand. */
internal val ParsedCompanionRoute.isWatchRecording: Boolean
    get() = activityStatistics != null

/** The watch sends a checksum with every file, so the same content always maps to one route. */
internal fun watchRouteExportId(sha256: String): String = WATCH_ROUTE_EXPORT_PREFIX + sha256.lowercase()

internal fun List<RouteLibraryRoute>.findWatchRoute(sha256: String): RouteLibraryRoute? {
    val exportId = watchRouteExportId(sha256)
    return firstOrNull { it.sourceExportId == exportId }
}

/** The watch file checksum a route was imported from, or null when it did not come from watch sync. */
internal val RouteLibraryRoute.watchSha256: String?
    get() = sourceExportId?.takeIf { it.startsWith(WATCH_ROUTE_EXPORT_PREFIX) }?.removePrefix(WATCH_ROUTE_EXPORT_PREFIX)
