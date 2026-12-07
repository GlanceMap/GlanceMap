package com.glancemap.glancemapcompanionapp.hike

import android.net.Uri
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryItem
import com.glancemap.glancemapcompanionapp.routes.MissionPlanDay
import com.glancemap.glancemapcompanionapp.routes.MissionRouteSource
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRoute
import kotlin.math.abs

/** The Activity's Send to Watch button. */
internal enum class PhoneHikeSendToWatchState {
    /** The watch is off, or the tab does not show a Library GPX. */
    HIDDEN,
    READY,

    /** A mission day is being cut from its GPX for the watch. */
    PREPARING,
}

/** What the watch receives for the open activity: a whole Library GPX, or the mission [day] cut from it. */
internal data class PhoneHikeWatchTarget(
    val routeId: String,
    val day: MissionPlanDay? = null,
)

/** The part of the Library GPX that an activity tab shows. */
internal data class PhoneHikeTabSection(
    val trackId: String,
    val offsetMeters: Double,
    val distanceMeters: Double,
)

internal fun PhoneHikeRouteModel.tabSection(): PhoneHikeTabSection {
    val offset = route.routeOffsetMeters
    return PhoneHikeTabSection(route.trackId, offset, totalDistanceMeters)
}

/**
 * The GPX to send for the open activity, or null when it is not a Library GPX or its mission day is not in the
 * selected adventure. A first day and its whole GPX start at the same place, so the length tells them apart.
 */
internal fun phoneHikeWatchTarget(
    section: PhoneHikeTabSection,
    routes: List<RouteLibraryRoute>,
    days: List<MissionPlanDay>,
): PhoneHikeWatchTarget? {
    val route = routes.firstOrNull { "gpx/${it.id}" == section.trackId } ?: return null
    val total = route.summary.distanceMeters
    val candidates =
        buildList {
            if (abs(section.offsetMeters) < SAME_START_METERS) add(PhoneHikeWatchTarget(route.id) to total)
            days
                .filter { it.routeId == route.id && !it.isRestDay }
                .filter { abs(it.startDistanceMeters - section.offsetMeters) < SAME_START_METERS }
                .forEach { day ->
                    val length = (day.endDistanceMeters ?: total) - day.startDistanceMeters
                    add(PhoneHikeWatchTarget(route.id, day) to length)
                }
        }
    return candidates.minByOrNull { (_, length) -> abs(length - section.distanceMeters) }?.first
}

/**
 * An activity tab showing a GPX that is not a saved Library route: one from the GPX folder picked in storage, or one
 * received from the watch. Its tab key is the Library row key, so the file is known without asking the Library.
 */
internal sealed interface PhoneHikeGpxFile {
    data class Folder(
        val documentUri: String,
    ) : PhoneHikeGpxFile

    data class Received(
        val path: String,
    ) : PhoneHikeGpxFile
}

internal fun phoneHikeGpxFile(trackId: String): PhoneHikeGpxFile? =
    when {
        trackId.startsWith(FOLDER_TRACK_PREFIX) ->
            PhoneHikeGpxFile.Folder(trackId.removePrefix(FOLDER_TRACK_PREFIX)).takeIf { it.documentUri.isNotBlank() }
        trackId.startsWith(RECEIVED_TRACK_PREFIX) ->
            PhoneHikeGpxFile.Received(trackId.removePrefix(RECEIVED_TRACK_PREFIX)).takeIf { it.path.isNotBlank() }
        else -> null
    }

internal fun PhoneHikeGpxFile.uri(): Uri =
    when (this) {
        is PhoneHikeGpxFile.Folder -> Uri.parse(documentUri)
        is PhoneHikeGpxFile.Received -> Uri.fromFile(java.io.File(path))
    }

/** Saved to the Library first; a received copy keeps its export id, so the Library lists it once, as after Save. */
internal fun PhoneHikeGpxFile.missionSource(): MissionRouteSource.File =
    when (this) {
        is PhoneHikeGpxFile.Folder -> MissionRouteSource.File(uri())
        is PhoneHikeGpxFile.Received -> {
            val file = java.io.File(path)
            val received = PhoneLibraryItem.ReceivedGpx(file, file.length(), file.lastModified())
            MissionRouteSource.File(uri(), received.exportId)
        }
    }

/** The header's Send to Watch icon; with the watch turned off, the Send to Watch screen is not reachable either. */
internal fun phoneHikeSendToWatchState(
    watchEnabled: Boolean,
    hasGpx: Boolean,
    preparing: Boolean,
): PhoneHikeSendToWatchState =
    when {
        !watchEnabled || !hasGpx -> PhoneHikeSendToWatchState.HIDDEN
        preparing -> PhoneHikeSendToWatchState.PREPARING
        else -> PhoneHikeSendToWatchState.READY
    }

private const val SAME_START_METERS = 1.0
private const val FOLDER_TRACK_PREFIX = "gpx/folder:"
private const val RECEIVED_TRACK_PREFIX = "received/"
