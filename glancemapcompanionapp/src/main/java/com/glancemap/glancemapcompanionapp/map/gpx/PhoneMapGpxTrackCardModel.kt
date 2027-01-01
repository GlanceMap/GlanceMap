package com.glancemap.glancemapcompanionapp.map.gpx

import com.glancemap.glancemapcompanionapp.library.LibraryRouteStats
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryGpxSummary
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryItem
import com.glancemap.glancemapcompanionapp.library.PhoneLibrarySummaryKey
import com.glancemap.glancemapcompanionapp.library.canSendToWatch
import com.glancemap.glancemapcompanionapp.library.libraryRouteStats
import com.glancemap.glancemapcompanionapp.library.withSummary
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRoute
import com.glancemap.glancemapcompanionapp.routes.TripOverviewMapStage
import com.glancemap.trailcore.geo.GeoPoint
import kotlin.math.roundToInt

/** Where a tapped track comes from, which decides what its card opens, sends and hides. */
internal sealed interface PhoneMapGpxTrackSource {
    /** A Route Library or GPX folder track, by its map GPX id. */
    data class Library(
        val itemId: String,
    ) : PhoneMapGpxTrackSource

    /** A day of the trip open in the Trip tab. */
    data class TripStage(
        val stage: TripOverviewMapStage,
    ) : PhoneMapGpxTrackSource
}

/** The open GPX track card: what was tapped, and where. */
internal data class PhoneMapGpxTrackSelection(
    val source: PhoneMapGpxTrackSource,
    val title: String,
    val colorArgb: Int,
    val hit: PhoneMapGpxTrackHit,
)

/** The overlay prefix of the Activity's route, drawn in place of its Library track. */
internal const val PHONE_MAP_HIKE_OVERLAY_PREFIX = "hike/"

/**
 * What a drawn overlay is, or null for lines that are not a saved track: the live recording, route previews,
 * discovered trails and GPX files only opened for a look. The Activity's route stands for its Library track
 * ([hikeTrackId]); a trip day is a stage of [tripStages].
 */
internal fun phoneMapGpxTrackSource(
    overlayId: String,
    itemIds: Set<String>,
    hikeTrackId: String?,
    tripStages: Map<String, TripOverviewMapStage>,
): PhoneMapGpxTrackSource? {
    val itemId = if (overlayId.startsWith(PHONE_MAP_HIKE_OVERLAY_PREFIX)) hikeTrackId else overlayId
    return tripStages[overlayId]?.let { PhoneMapGpxTrackSource.TripStage(it) }
        ?: itemId?.takeIf { it in itemIds }?.let { PhoneMapGpxTrackSource.Library(it) }
}

/** Trip name and day for a trip stage's subtitle. */
internal data class PhoneMapGpxTripLabel(
    val tripName: String?,
    val dayNumber: Int,
)

/** Everything the GPX track card shows, ready for the UI. */
internal data class PhoneMapGpxTrackCardModel(
    val title: String,
    val colorArgb: Int,
    /** Only for a trip stage. */
    val trip: PhoneMapGpxTripLabel?,
    /** The Library's figures for the route, or the stage's planned section; null until they are known. */
    val stats: LibraryRouteStats?,
    val distanceFromStartMeters: Double,
    /** Null where the track has no elevation at the tapped point: the elevation chip is left out. */
    val elevationMeters: Int?,
    /** False when no watch is known or watch use is off, or the track cannot be sent. */
    val showSendToWatch: Boolean,
)

/** What the GPX track card's buttons do. */
internal data class PhoneMapGpxTrackCardActions(
    val onDismiss: () -> Unit,
    val onOpenInActivity: () -> Unit,
    val onSendToWatch: () -> Unit,
    /** The Show on map switch turned off (false) or back on (true); the card stays open either way. */
    val onShownOnMap: (Boolean) -> Unit,
)

/**
 * The Library row behind a tapped track's map GPX id: the saved route, with the figures it was saved with, else the
 * GPX folder file, whose figures are still to be read.
 */
internal fun phoneMapGpxLibraryItem(
    itemId: String?,
    items: List<PhoneMapGpxItem>,
    libraryRoute: (String) -> RouteLibraryRoute?,
): PhoneLibraryItem? =
    itemId?.let { id ->
        libraryRoute(id)?.let { PhoneLibraryItem.Gpx(it) }
            ?: items.firstOrNull { it.id == id }?.let { PhoneLibraryItem.FolderGpx(it) }
    }

/** The figures last read for the card, and the track and Hike | Bike ([key]) they belong to. */
internal data class PhoneMapGpxReadFigures(
    val key: PhoneLibrarySummaryKey,
    val summary: PhoneLibraryGpxSummary?,
)

/**
 * Fills in [figures] as the Library does, only when they are the ones this item needs ([key]), not those of the
 * track tapped before it or of its other activity.
 */
internal fun PhoneLibraryItem.withReadFigures(
    key: PhoneLibrarySummaryKey?,
    figures: PhoneMapGpxReadFigures?,
): PhoneLibraryItem = if (figures != null && figures.key == key) withSummary(figures.summary) else this

/** [libraryItem] is the Library row of a Library track, as the Library builds it; ignored for a trip stage. */
internal fun phoneMapGpxTrackCardModel(
    selection: PhoneMapGpxTrackSelection,
    libraryItem: PhoneLibraryItem?,
    watchAvailable: Boolean,
): PhoneMapGpxTrackCardModel {
    val stage = (selection.source as? PhoneMapGpxTrackSource.TripStage)?.stage
    val hit = selection.hit
    val elevation =
        hit.elevationMeters
            ?: stage?.let { phoneMapProfileElevationAt(it.profile, hit.distanceFromStartMeters) }
    return PhoneMapGpxTrackCardModel(
        title = selection.title,
        colorArgb = selection.colorArgb,
        trip = stage?.let { PhoneMapGpxTripLabel(it.tripName?.takeIf(String::isNotBlank), it.day.dayNumber) },
        stats = if (stage != null) stage.sectionStats() else libraryItem?.libraryRouteStats(),
        distanceFromStartMeters = hit.distanceFromStartMeters,
        elevationMeters = elevation?.takeIf { it.isFinite() }?.roundToInt(),
        showSendToWatch = watchAvailable && (stage != null || libraryItem?.canSendToWatch() == true),
    )
}

private fun TripOverviewMapStage.sectionStats(): LibraryRouteStats =
    LibraryRouteStats(
        distanceMeters = section.distanceMeters,
        ascentMeters = section.ascentMeters.roundToInt(),
        descentMeters = section.descentMeters.roundToInt(),
        durationSeconds = section.estimatedDurationSeconds.takeIf { it > 0.0 },
        estimated = true,
    )

/** Finger room around a drawn track, beyond half its line width. */
internal const val PHONE_MAP_GPX_TAP_TOLERANCE_DP = 16.0

/** The drawn tracks a tap can open, and what each of them is. */
internal data class PhoneMapGpxTapTargets(
    val overlays: List<PhoneMapGpxOverlay>,
    val itemIds: Set<String>,
    val hikeTrackId: String?,
    val tripStages: Map<String, TripOverviewMapStage>,
    /** For overlays without their own appearance. */
    val general: PhoneMapGpxSettings,
) {
    /**
     * The track within [PHONE_MAP_GPX_TAP_TOLERANCE_DP] of the drawn line's edge at [tap], the nearest one when
     * tracks overlap; [metersPerDp] is the map scale at the tap.
     */
    fun selectionAt(
        tap: GeoPoint,
        metersPerDp: Double,
    ): PhoneMapGpxTrackSelection? {
        if (!metersPerDp.isFinite() || metersPerDp <= 0.0) return null
        val sources =
            overlays.mapNotNull { overlay ->
                phoneMapGpxTrackSource(overlay.id, itemIds, hikeTrackId, tripStages)?.let { overlay to it }
            }
        val hit =
            phoneMapGpxTrackHit(sources.map { it.first }, tap) { overlay ->
                (PHONE_MAP_GPX_TAP_TOLERANCE_DP + (overlay.settings ?: general).trackWidth / 2.0) * metersPerDp
            }
        return hit?.let {
            val (overlay, source) = sources.first { (overlay, _) -> overlay.id == hit.overlayId }
            PhoneMapGpxTrackSelection(source, overlay.displayName, (overlay.settings ?: general).trackColorArgb, hit)
        }
    }
}
