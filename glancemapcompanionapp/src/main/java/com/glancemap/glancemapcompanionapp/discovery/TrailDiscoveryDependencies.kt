package com.glancemap.glancemapcompanionapp.discovery

import android.app.Application
import com.glancemap.glancemapcompanionapp.BuildConfig
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRepository
import com.glancemap.trailcore.profile.TrailPoint
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/**
 * Everything [TrailDiscoveryViewModel] reads or starts outside itself. [trailDiscoveryDependencies] builds it
 * from the app; tests pass in-memory stand-ins and a test dispatcher.
 */
internal class TrailDiscoveryDependencies(
    val sourceSettings: TrailDiscoverySourceSettings,
    /** Builds the provider search for the given Route Sources settings. */
    val repositoryFor: (RouteSourceSettings) -> TrailDiscoveryRepository,
    val offline: TrailDiscoveryOfflineLibrary,
    /** A string resource, as the app shows it. */
    val text: (Int) -> String,
    val io: CoroutineDispatcher = Dispatchers.IO,
)

/** The saved Route Sources settings; [save] returns them as stored. */
internal class TrailDiscoverySourceSettings(
    val load: () -> RouteSourceSettings,
    val save: (RouteSourceSettings) -> RouteSourceSettings,
)

/** Trails kept for offline use, and the route library their geometry is saved in. */
internal class TrailDiscoveryOfflineLibrary(
    val load: () -> List<OfflinePublishedTrail>,
    /** The routes the Library still has. */
    val libraryRouteIds: suspend () -> Set<String>,
    val routePoints: suspend (libraryRouteId: String) -> List<TrailPoint>?,
    val download: suspend (PublishedTrail) -> List<OfflinePublishedTrail>,
)

internal fun trailDiscoveryDependencies(application: Application): TrailDiscoveryDependencies {
    val preferences = RouteSourcePreferences(application)
    val http = TrailDiscoveryHttp()
    val library = RouteLibraryRepository(application)
    val offlineStore = OfflinePublishedTrailStore(application.filesDir)
    return TrailDiscoveryDependencies(
        sourceSettings = TrailDiscoverySourceSettings(load = preferences::load, save = preferences::save),
        repositoryFor = { settings -> trailDiscoveryRepository(settings, http) },
        offline =
            TrailDiscoveryOfflineLibrary(
                load = offlineStore::load,
                libraryRouteIds = {
                    library
                        .load()
                        .routes
                        .map { it.id }
                        .toSet()
                },
                routePoints = { routeId -> library.routeDetails(routeId)?.profile?.points },
                download = { trail -> downloadPublishedTrail(trail, library, offlineStore) },
            ),
        text = application::getString,
    )
}

private fun trailDiscoveryRepository(
    settings: RouteSourceSettings,
    http: TrailDiscoveryHttp,
): TrailDiscoveryRepository {
    val geotrek = runCatching { parseGeotrekRegistry(settings.geotrekRegistry) }.getOrDefault(emptyList())
    return TrailDiscoveryRepository(
        listOf(
            WaymarkedPublishedTrailProvider(http),
            OsmPublishedTrailProvider(settings.overpassUrl, http),
            UnavailableTrailProvider(
                TrailProvider.WANDERER,
                "No approved instance configured. Wanderer catalogues and content rights are per server; " +
                    "global search is unavailable.",
            ),
            DatatourismePublishedTrailProvider(BuildConfig.DATATOURISME_API_KEY, http),
        ) +
            if (geotrek.isEmpty()) {
                listOf(
                    UnavailableTrailProvider(
                        TrailProvider.GEOTREK,
                        "Add a public Geotrek instance and its licence in Route Sources.",
                    ),
                )
            } else {
                geotrek.map { GeotrekPublishedTrailProvider(it, http) }
            },
    )
}
