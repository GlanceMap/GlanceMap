package com.glancemap.glancemapcompanionapp.map.routetools

import android.app.Application
import android.os.SystemClock
import com.glancemap.glancemapcompanionapp.brouter.BRouterTileMath
import com.glancemap.glancemapcompanionapp.brouter.PhoneBRouterRoutePlanner
import com.glancemap.glancemapcompanionapp.brouter.RoutingBBox
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryActivity
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryItem
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryOrganizationStore
import com.glancemap.glancemapcompanionapp.library.pacing
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettingsPreferences
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorage
import com.glancemap.glancemapcompanionapp.routes.CompanionGpxRouteParser
import com.glancemap.glancemapcompanionapp.routes.ParsedCompanionRoute
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRepository
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryUpdates
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import com.glancemap.trailcore.routing.BRouterRouteOutput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException

/**
 * The 5° routing files the recording's box spans, missing from [routingDirectory]. With all of them Snap to trails
 * routes on the phone; otherwise it needs online routing.
 */
internal fun phoneSnapMissingRoutingFiles(
    points: List<GeoPoint>,
    routingDirectory: File,
): List<String> {
    if (points.isEmpty()) return emptyList()
    val box =
        RoutingBBox(
            minLon = points.minOf { it.longitude },
            minLat = points.minOf { it.latitude },
            maxLon = points.maxOf { it.longitude } + BOX_PAD_DEGREES,
            maxLat = points.maxOf { it.latitude } + BOX_PAD_DEGREES,
        )
    return BRouterTileMath.tileFileNamesForBbox(box).filterNot { name ->
        File(routingDirectory, name).let { it.isFile && it.length() > 0L }
    }
}

internal fun phoneSnapTrailsDependencies(application: Application): PhoneSnapTrailsDependencies {
    val planner = PhoneBRouterRoutePlanner(application)
    val repository = RouteLibraryRepository(application)
    val storage = PhoneOfflineStorage(application)
    val routeTools = PhoneRouteToolsPreferences(application)
    val settings = PhoneGeneralSettingsPreferences(application)
    return PhoneSnapTrailsDependencies(
        files =
            PhoneSnapTrailsFiles(
                loadRecording = { source ->
                    withContext(Dispatchers.IO) { readRecording(application, repository, source) }
                },
                routingFilesMissing = { points ->
                    withContext(Dispatchers.IO) {
                        phoneSnapMissingRoutingFiles(points, storage.routingDirectory()).isNotEmpty()
                    }
                },
                save = { save -> saveSnappedRoute(application, repository, save) },
            ),
        routing =
            PhoneSnapTrailsRouting(
                route = { request -> planner.createOfflinePreview(request, SNAP_LEG_TITLE).points },
                options = { activity ->
                    val bike = activity == PhoneLibraryActivity.BIKE
                    routeTools.loadOptions(if (bike) PhoneActivityProfile.BIKE else PhoneActivityProfile.HIKE)
                },
                online =
                    PhoneSnapTrailsOnline(
                        isEnabled = settings::isOnlineRoutingEnabled,
                        enable = { settings.setOnlineRoutingEnabled(true) },
                        route = { request -> planner.createOnlineRoute(request, SNAP_LEG_TITLE).points },
                    ),
            ),
        text = application::getString,
        log = { line -> PhoneDebugCapture.log(PHONE_SNAP_TAG, line) },
        clock = SystemClock::elapsedRealtime,
    )
}

/** The recording's points; a file that must be checked and holds a planned route is refused. */
private fun readRecording(
    application: Application,
    repository: RouteLibraryRepository,
    source: PhoneSnapTrailsSource,
): List<TrailPoint> {
    val uri = source.routeId?.let(repository::contentUriFor) ?: source.uri
    val input = uri?.let(application.contentResolver::openInputStream) ?: throw FileNotFoundException()
    val parsed = input.use(CompanionGpxRouteParser::parse)
    if (source.mustCheckRecording && !parsed.isRecording()) throw PhoneSnapNotRecordingException()
    return parsed.points
}

/** A recording carries the watch's or phone's activity statistics, or a time on its points. */
internal fun ParsedCompanionRoute.isRecording(): Boolean = activityStatistics != null || points.any { it.hasTimestamp }

/** A new Library route with the recording's Hike/Bike type, selected, then filed in its folder. */
private suspend fun saveSnappedRoute(
    application: Application,
    repository: RouteLibraryRepository,
    save: PhoneSnapTrailsSave,
) {
    val output =
        BRouterRouteOutput(
            fileName = "snapped-${System.currentTimeMillis()}.gpx",
            title = save.title,
            gpxBytes = save.gpxBytes,
            points = save.points,
        )
    val saved = withContext(Dispatchers.IO) { repository.saveGeneratedRoute(output, save.activity.pacing()) }
    val route = checkNotNull(saved.selectedRoute) { "The snapped route was not saved." }
    val item = PhoneLibraryItem.Gpx(route)
    withContext(Dispatchers.IO) {
        PhoneLibraryOrganizationStore(application).update { current ->
            val folder = save.folderId?.takeIf { current.folder(it) != null }
            current.move(item, folder)
        }
    }
    RouteLibraryUpdates.notifyChanged()
}

private const val PHONE_SNAP_TAG = "PhoneSnap"
private const val SNAP_LEG_TITLE = "Snap to trails"

/** Keeps a box of one point from being empty. */
private const val BOX_PAD_DEGREES = 1e-6
