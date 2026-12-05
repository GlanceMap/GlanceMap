package com.glancemap.glancemapcompanionapp.map.mapsforge

import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.geo.haversineDistanceMeters
import com.glancemap.trailcore.poi.PoiSemantics
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot

/** A confirmed single tap on an offline map, with everything needed to look up what is drawn there. */
internal data class PhoneOfflineMapFeatureQuery(
    val mapFile: File,
    val point: PhoneMapCoordinate,
    val zoom: Byte,
    val tileSizePx: Int,
    val toleranceMeters: Double,
)

internal enum class PhoneOfflineMapFeatureKind { POINT, LINE, AREA }

/** A named feature read from the offline map file under a tap. */
internal data class PhoneOfflineMapFeature(
    val kind: PhoneOfflineMapFeatureKind,
    val type: PhoneOfflineMapFeatureType,
    val name: String,
    val location: GeoPoint,
    val elevationMeters: Int?,
    val roadNumber: String? = null,
    val houseNumber: String? = null,
)

/** One named item from the map file: a point is a single ring with one coordinate. */
internal data class PhoneOfflineMapFeatureCandidate(
    val tags: Map<String, String>,
    val rings: List<List<GeoPoint>>,
    val isPoint: Boolean,
)

/**
 * Picks the feature a tap most likely meant: the nearest point feature within the tolerance, then
 * the nearest line, then the smallest area that contains the tap. With nothing named there, a house
 * number is a feature of its own.
 */
internal fun pickPhoneOfflineMapFeature(
    candidates: List<PhoneOfflineMapFeatureCandidate>,
    tap: GeoPoint,
    toleranceMeters: Double,
): PhoneOfflineMapFeature? {
    if (!toleranceMeters.isFinite() || toleranceMeters <= 0.0) return null
    val projection = PhoneLocalProjection(tap)
    val hits = candidates.mapNotNull { candidate -> candidate.hitOrNull(projection, tap, toleranceMeters) }
    val byKindThenRank =
        compareBy<PhoneOfflineMapFeatureHit> { hit -> hit.feature.kind.ordinal }.thenBy { hit -> hit.rank }
    val feature = hits.minWithOrNull(byKindThenRank)?.feature
    // A named point only shows its own number: a neighbour's would look like its address.
    return if (feature?.kind == PhoneOfflineMapFeatureKind.POINT) {
        feature
    } else {
        feature.withNearestHouseNumber(candidates, tap, toleranceMeters)
    }
}

/** Looks up and picks the feature under [query], or null when nothing named is drawn there. */
internal fun identifyPhoneOfflineMapFeature(query: PhoneOfflineMapFeatureQuery): PhoneOfflineMapFeature? =
    pickPhoneOfflineMapFeature(
        candidates = readPhoneOfflineMapFeatureCandidates(query),
        tap = GeoPoint(query.point.latitude, query.point.longitude),
        toleranceMeters = query.toleranceMeters,
    )

/**
 * A plain map tap that no tool claimed. Mapsforge confirms single taps a moment after the touch
 * ends, so the later feature tap is honoured only when it is this same tap.
 */
internal data class PhoneMapIdleTap(
    val point: PhoneMapCoordinate,
    val atUptimeMillis: Long,
    val toggledToolbar: Boolean,
)

internal fun PhoneMapIdleTap.matches(
    query: PhoneOfflineMapFeatureQuery,
    nowUptimeMillis: Long,
): Boolean =
    nowUptimeMillis - atUptimeMillis in 0..PHONE_MAP_IDLE_TAP_MATCH_WINDOW_MS &&
        haversineDistanceMeters(
            GeoPoint(point.latitude, point.longitude),
            GeoPoint(query.point.latitude, query.point.longitude),
        ) <= query.toleranceMeters

private data class PhoneOfflineMapFeatureHit(
    val feature: PhoneOfflineMapFeature,
    /** Distance in metres for points and lines, area in square metres for areas. */
    val rank: Double,
)

private fun PhoneOfflineMapFeatureCandidate.hitOrNull(
    projection: PhoneLocalProjection,
    tap: GeoPoint,
    toleranceMeters: Double,
): PhoneOfflineMapFeatureHit? {
    val kind = kind()?.takeIf { tags.keys.none { key -> key in EXCLUDED_KEYS } }
    val name = kind?.let(::featureName)
    if (kind == null || name == null) return null
    val type = phoneOfflineMapFeatureType(tags)
    return locate(kind, projection, tap, toleranceMeters)?.let { (location, rank) ->
        PhoneOfflineMapFeatureHit(
            feature =
                PhoneOfflineMapFeature(
                    kind = kind,
                    type = type,
                    name = name,
                    location = location,
                    elevationMeters = elevationMeters(),
                    roadNumber = roadNumber(type, name),
                    houseNumber = houseNumber(),
                ),
            rank = rank,
        )
    }
}

/** Where the tap meets this candidate and how well, or null when it misses. */
private fun PhoneOfflineMapFeatureCandidate.locate(
    kind: PhoneOfflineMapFeatureKind,
    projection: PhoneLocalProjection,
    tap: GeoPoint,
    toleranceMeters: Double,
): Pair<GeoPoint, Double>? {
    val projected = rings.map { ring -> ring.map(projection::project) }
    return when (kind) {
        PhoneOfflineMapFeatureKind.POINT -> {
            val point = projected.first().first()
            val distance = hypot(point.x, point.y)
            (rings.first().first() to distance).takeIf { distance <= toleranceMeters }
        }
        PhoneOfflineMapFeatureKind.LINE ->
            nearestOnRings(projected)
                ?.takeIf { (_, distance) -> distance <= toleranceMeters }
                ?.let { (point, distance) -> projection.unproject(point) to distance }
        PhoneOfflineMapFeatureKind.AREA ->
            (tap to abs(ringArea(projected.first()))).takeIf { containsOrigin(projected) }
    }
}

private fun PhoneOfflineMapFeatureCandidate.featureName(kind: PhoneOfflineMapFeatureKind): String? =
    PoiSemantics.displayName(tags)
        ?: tags["ref"]
            ?.trim()
            ?.takeIf { ref -> kind == PhoneOfflineMapFeatureKind.LINE && ref.isNotBlank() }

private fun PhoneOfflineMapFeatureCandidate.elevationMeters(): Int? =
    tags["ele"]
        ?.trim()
        ?.toDoubleOrNull()
        ?.takeIf(Double::isFinite)
        ?.let(Math::round)
        ?.toInt()

private fun PhoneOfflineMapFeatureCandidate.kind(): PhoneOfflineMapFeatureKind? {
    val outer = rings.firstOrNull().orEmpty()
    return when {
        outer.isEmpty() -> null
        isPoint -> PhoneOfflineMapFeatureKind.POINT
        outer.size < 2 -> null
        outer.isClosedRing() && tags.looksLikeArea() -> PhoneOfflineMapFeatureKind.AREA
        else -> PhoneOfflineMapFeatureKind.LINE
    }
}

private fun List<GeoPoint>.isClosedRing(): Boolean = size >= MIN_AREA_RING_POINTS && first() == last()

private fun Map<String, String>.looksLikeArea(): Boolean {
    val area = this["area"]?.trim()?.lowercase(Locale.ROOT)
    return area == "yes" || (area != "no" && keys.none { key -> key in LINE_KEYS })
}

/** Covers the double-tap timeout Mapsforge waits for, with headroom for a busy main thread. */
private const val PHONE_MAP_IDLE_TAP_MATCH_WINDOW_MS = 1_500L
private const val MIN_AREA_RING_POINTS = 4

/** Administrative outlines are drawn as context, not things people tap to identify. */
private val EXCLUDED_KEYS = setOf("boundary", "admin_level")

/** Closed ways with these keys are loops (a roundabout, a fence), not filled areas. */
private val LINE_KEYS = setOf("highway", "barrier", "waterway", "railway", "power", "aerialway", "piste:type")
