package com.glancemap.glancemapcompanionapp.routes

import android.net.Uri

/** The route library as [RouteLibraryViewModel] uses it; [RouteLibraryRepository] keeps it in app storage. */
interface RouteLibrarySource {
    suspend fun load(): RouteLibraryUiState

    suspend fun importRoute(
        uri: Uri,
        isRecording: Boolean = false,
        sourceExportId: String? = null,
    ): RouteLibraryUiState

    suspend fun selectRoute(routeId: String): RouteLibraryUiState

    suspend fun renameRoute(
        routeId: String,
        newTitle: String,
    ): RouteLibraryUiState

    suspend fun deleteRoute(routeId: String): RouteLibraryUiState

    fun contentUriFor(routeId: String): Uri?

    /** The source GPX for a full day, or a disposable GPX export for a route segment. */
    suspend fun contentUriFor(day: MissionPlanDay): Uri?

    suspend fun routeDetails(routeId: String): RouteLibraryRouteDetails?
}
