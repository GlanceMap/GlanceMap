package com.glancemap.glancemapcompanionapp.map.gpx

import com.glancemap.glancemapcompanionapp.library.PhoneLibraryOrganization
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryRouteSortFacts
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingUiState
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.routes.RecordedActivityStatistics
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import kotlin.collections.AbstractList

private const val PHONE_RECORDING_OVERLAY_ID = "phone-recording"

/** The watch's recording trace: the same green and, so it reads over a followed route, about the same opacity. */
internal const val PHONE_RECORDING_TRACK_COLOR_ARGB: Int = 0xFF00C853.toInt()
private const val PHONE_RECORDING_TRACK_OPACITY_PERCENT = 94

/** Semantic GPX geometry supplied to the phone map after companion parsing has completed. */
internal data class PhoneMapGpxTrack(
    val id: String,
    val points: List<TrailPoint>,
) {
    init {
        require(id.isNotBlank())
    }
}

/** A Route Library GPX item whose map visibility is independent from every other item. */
internal data class PhoneMapGpxItem(
    val id: String,
    val displayName: String,
    val track: PhoneMapGpxTrack,
    val enabled: Boolean,
    val isEditable: Boolean = true,
    val isRecording: Boolean = false,
    val libraryKey: String = "gpx/$id",
    val activityStatistics: RecordedActivityStatistics? = null,
    /** Lets an unmoved route take its preset folder's appearance; null keeps the saved placement only. */
    val sortFacts: PhoneLibraryRouteSortFacts? = null,
    /** Its own Hike | Bike in the Library, which paces its times. */
    val activity: PhoneActivityProfile = PhoneActivityProfile.HIKE,
) {
    init {
        require(id.isNotBlank())
        require(displayName.isNotBlank())
        require(track.id == id)
    }
}

/** One independently enabled track prepared for any phone-map renderer. */
internal data class PhoneMapGpxOverlay(
    val id: String,
    val displayName: String,
    val segments: List<PhoneMapRouteSegment>,
    /** Non-null only for the live recording overlay, avoiding full-history list equality. */
    val renderRevision: Long? = null,
    val renderBaseRevision: Long? = null,
    val renderStartIndex: Int = 0,
    val settings: PhoneMapGpxSettings? = null,
    /** Set for the lines of Find trails only. */
    val trailLook: PhoneMapTrailLook? = null,
) {
    /** The first point of a live recording that differs from [previous]; 0 when nothing is known to be the same. */
    fun firstChangedSince(previous: PhoneMapGpxOverlay?): Int {
        val follows = renderRevision != null && previous?.renderRevision == renderBaseRevision
        return if (follows) renderStartIndex else 0
    }

    override fun equals(other: Any?): Boolean =
        if (this === other) {
            true
        } else if (other !is PhoneMapGpxOverlay || id != other.id || displayName != other.displayName) {
            false
        } else if (settings != other.settings || trailLook != other.trailLook) {
            false
        } else if (renderRevision != null || other.renderRevision != null) {
            renderRevision == other.renderRevision
        } else {
            segments == other.segments
        }

    override fun hashCode(): Int =
        31 * (
            31 * (31 * id.hashCode() + displayName.hashCode()) +
                (renderRevision?.hashCode() ?: segments.hashCode())
        ) + 31 * (settings?.hashCode() ?: 0) + (trailLook?.hashCode() ?: 0)
}

/** Small route metadata passed into the phone map without coupling its panel UI to Route Library. */
internal data class PhoneMapGpxSource(
    val id: String,
    val displayName: String,
    val isRecording: Boolean = false,
    val libraryKey: String = "gpx/$id",
    val sortFacts: PhoneLibraryRouteSortFacts? = null,
    /** When the Library last saved this route's file; the map re-reads the route only when it changes. */
    val revision: Long? = null,
) {
    init {
        require(id.isNotBlank())
        require(displayName.isNotBlank())
    }
}

/**
 * Tracks keep their in-session choice, then the choice saved in an earlier session; [initiallyEnabledId]
 * turns one more track on.
 */
internal fun mergePhoneMapGpxItems(
    previous: List<PhoneMapGpxItem>,
    loaded: List<PhoneMapGpxItem>,
    initiallyEnabledId: String?,
    savedEnabledIds: Set<String>? = null,
): List<PhoneMapGpxItem> {
    val enabledById = previous.associate { item -> item.id to item.enabled }
    return loaded.map { item ->
        val saved = savedEnabledIds?.contains(item.id) == true
        item.copy(enabled = enabledById[item.id] ?: (saved || item.id == initiallyEnabledId))
    }
}

internal fun List<PhoneMapGpxItem>.toggleEnabled(id: String): List<PhoneMapGpxItem> =
    map { item ->
        if (item.id == id) item.copy(enabled = !item.enabled) else item
    }

internal fun List<PhoneMapGpxItem>.enabledOverlays(
    globalVisible: Boolean,
    showSavedActivities: Boolean = true,
    customization: PhoneGpxCustomizationState = PhoneGpxCustomizationState(),
    generalSettings: PhoneMapGpxSettings = PhoneMapGpxSettings(),
    organization: PhoneLibraryOrganization = PhoneLibraryOrganization(),
): List<PhoneMapGpxOverlay> =
    if (!globalVisible) {
        emptyList()
    } else {
        filter { item -> item.enabled && (showSavedActivities || !item.isRecording) }
            .map { item ->
                PhoneMapGpxOverlay(
                    id = item.id,
                    displayName = item.displayName,
                    segments = item.track.toRouteSegments(),
                )
            }.withAppearance(this, customization, generalSettings, organization)
    }

/** [itemId] names the Library route a line belongs to, for a line that is drawn under an id of its own. */
internal fun List<PhoneMapGpxOverlay>.withAppearance(
    items: List<PhoneMapGpxItem>,
    customization: PhoneGpxCustomizationState,
    generalSettings: PhoneMapGpxSettings,
    organization: PhoneLibraryOrganization,
    itemId: (PhoneMapGpxOverlay) -> String = PhoneMapGpxOverlay::id,
): List<PhoneMapGpxOverlay> {
    val itemsById = items.associateBy(PhoneMapGpxItem::id)
    return map { overlay ->
        val id = itemId(overlay)
        val item = itemsById[id]
        val key = item?.libraryKey ?: "gpx/$id"
        val settings =
            customization
                .settingsForFile(key, generalSettings, organization, item?.sortFacts)
                .takeIf { it != generalSettings }
        if (overlay.settings == settings) overlay else overlay.copy(settings = settings)
    }
}

/** A renderable contiguous GPX segment, deliberately independent from a map SDK. */
internal data class PhoneMapRouteSegment(
    val points: List<GeoPoint>,
    val elevationMeters: List<Double?> = emptyList(),
    val recordingStartIndex: Int? = null,
    val isGap: Boolean = false,
) {
    init {
        require(elevationMeters.isEmpty() || elevationMeters.size == points.size)
    }
}

/** The live recording keeps its own colour; width and direction arrows follow the general GPX [this]. */
private fun PhoneMapGpxSettings.forLiveRecording(): PhoneMapGpxSettings =
    copy(
        trackColorArgb = PHONE_RECORDING_TRACK_COLOR_ARGB,
        colorMode = PhoneMapGpxColorMode.SOLID,
        trackOpacityPercent = PHONE_RECORDING_TRACK_OPACITY_PERCENT,
    )

/** Mapsforge/MapLibre receive lazy coordinate views over the service-owned point objects. */
internal fun phoneRecordingOverlay(
    state: PhoneRecordingUiState,
    displayName: String,
    generalSettings: PhoneMapGpxSettings = PhoneMapGpxSettings(),
): PhoneMapGpxOverlay? {
    if (!state.session.isActive || state.points.size < 2) return null
    val starts = (state.segmentStartIndices + 0).distinct().sorted().filter { it in state.points.indices }
    val segments =
        buildList {
            starts.forEachIndexed { segmentIndex, startIndex ->
                val endIndex = starts.getOrNull(segmentIndex + 1) ?: state.points.size
                if (segmentIndex > 0) {
                    val previousPoint = state.points[startIndex - 1]
                    val nextPoint = state.points[startIndex]
                    add(
                        PhoneMapRouteSegment(
                            points = listOf(previousPoint.location, nextPoint.location),
                            recordingStartIndex = startIndex - 1,
                            isGap = true,
                        ),
                    )
                }
                val segmentSize = endIndex - startIndex
                if (segmentSize >= 2) {
                    add(
                        PhoneMapRouteSegment(
                            points = RecordingGeoPointView(state.points, startIndex, segmentSize),
                            elevationMeters = RecordingElevationView(state.points, startIndex, segmentSize),
                            recordingStartIndex = startIndex,
                        ),
                    )
                }
            }
        }
    return segments.takeIf { it.isNotEmpty() }?.let { renderSegments ->
        PhoneMapGpxOverlay(
            id = PHONE_RECORDING_OVERLAY_ID,
            displayName = displayName,
            segments = renderSegments,
            renderRevision = state.pointsRevision,
            renderBaseRevision = state.pointsBaseRevision,
            renderStartIndex = state.pointsChangedFromIndex,
            settings = generalSettings.forLiveRecording(),
        )
    }
}

private class RecordingGeoPointView(
    private val points: List<com.glancemap.trailcore.recording.RecordingPoint>,
    private val startIndex: Int,
    override val size: Int,
) : AbstractList<GeoPoint>() {
    override fun get(index: Int): GeoPoint = points[startIndex + index].location
}

private class RecordingElevationView(
    private val points: List<com.glancemap.trailcore.recording.RecordingPoint>,
    private val startIndex: Int,
    override val size: Int,
) : AbstractList<Double?>() {
    override fun get(index: Int): Double? = points[startIndex + index].elevationMeters
}

internal fun PhoneMapGpxTrack.toRouteSegments(): List<PhoneMapRouteSegment> {
    val segments = mutableListOf<List<TrailPoint>>()
    var currentSegment = mutableListOf<TrailPoint>()
    points.forEach { point ->
        if (point.startsNewSegment && currentSegment.isNotEmpty()) {
            segments += currentSegment
            currentSegment = mutableListOf()
        }
        currentSegment += point
    }
    if (currentSegment.isNotEmpty()) {
        segments += currentSegment
    }
    return buildList {
        segments.forEachIndexed { index, segment ->
            if (index > 0) {
                val previousPoint = segments[index - 1].lastOrNull()
                val nextPoint = segment.firstOrNull()
                if (previousPoint != null && nextPoint != null) {
                    add(
                        PhoneMapRouteSegment(
                            points = listOf(previousPoint.location, nextPoint.location),
                            isGap = true,
                        ),
                    )
                }
            }
            if (segment.size >= MINIMUM_RENDERABLE_SEGMENT_POINTS) {
                add(
                    PhoneMapRouteSegment(
                        points = segment.map(TrailPoint::location),
                        elevationMeters = segment.map(TrailPoint::elevationMeters),
                    ),
                )
            }
        }
    }
}

internal data class PhoneMapRouteBounds(
    val west: Double,
    val south: Double,
    val east: Double,
    val north: Double,
)

internal fun List<PhoneMapRouteSegment>.boundsOrNull(): PhoneMapRouteBounds? {
    val points = flatMap(PhoneMapRouteSegment::points)
    if (points.size < MINIMUM_RENDERABLE_SEGMENT_POINTS) return null
    return PhoneMapRouteBounds(
        west = points.minOf(GeoPoint::longitude),
        south = points.minOf(GeoPoint::latitude),
        east = points.maxOf(GeoPoint::longitude),
        north = points.maxOf(GeoPoint::latitude),
    )
}

private const val MINIMUM_RENDERABLE_SEGMENT_POINTS = 2
