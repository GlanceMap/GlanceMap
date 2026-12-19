package com.glancemap.glancemapcompanionapp.map.overlays

import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapMarkerStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin

// The GPS accuracy circle shared by the online, offline and 3D maps. It is drawn only when it reaches past the
// location marker, so a visible circle always means "the position could be off by this much".

/** The offline map's blue fill and outline, used on every map. */
internal const val PHONE_ACCURACY_CIRCLE_FILL_ARGB: Int = 0x2A1976D2
internal const val PHONE_ACCURACY_CIRCLE_OUTLINE_ARGB: Int = 0xA01976D2.toInt()
internal const val PHONE_ACCURACY_CIRCLE_OUTLINE_WIDTH_DP = 1.5f

/** MapLibre's world is 512 dp wide at zoom 0. */
internal const val PHONE_MAPLIBRE_WORLD_SIZE_DP = 512.0

/** Web Mercator's equatorial circumference. */
private const val EARTH_CIRCUMFERENCE_METERS = 40_075_016.686
private const val EARTH_RADIUS_METERS = 6_378_137.0
private const val DEGREES_TO_RADIANS = PI / 180.0
private const val ACCURACY_CIRCLE_SEGMENTS = 64

/**
 * The visible marker's radius in dp, in drawable units: the dot's outer edge (7.68 + half its 1.92 stroke) and the
 * triangle's farthest corner from its centre, both at the shared marker scale. The compass cone is not counted.
 */
internal fun phoneLocationMarkerRadiusDp(style: PhoneMapMarkerStyle): Float =
    when (style) {
        PhoneMapMarkerStyle.DOT, PhoneMapMarkerStyle.DOT_ONLY -> DOT_MARKER_RADIUS_UNITS
        PhoneMapMarkerStyle.TRIANGLE -> TRIANGLE_MARKER_RADIUS_UNITS
    } * PHONE_LOCATION_MARKER_SCALE

private const val DOT_MARKER_RADIUS_UNITS = 8.64f
private const val TRIANGLE_MARKER_RADIUS_UNITS = 15.5f

/** A usable accuracy radius, or null when the fix has none. */
internal fun phoneAccuracyCircleRadiusMeters(accuracy: Float?): Float? = accuracy?.takeIf { it.isFinite() && it > 0f }

/** Ground metres per screen pixel on a Web Mercator map whose world is [worldSizePx] wide at zoom 0. */
internal fun phoneMapMetersPerPixel(
    latitudeDegrees: Double,
    zoom: Double,
    worldSizePx: Double,
): Double = EARTH_CIRCUMFERENCE_METERS * cos(latitudeDegrees * DEGREES_TO_RADIANS) / (worldSizePx * 2.0.pow(zoom))

/** True when a circle of [accuracyMeters] reaches past a marker of [markerRadiusPx] at [metersPerPixel]. */
internal fun phoneAccuracyCircleVisible(
    accuracyMeters: Float?,
    metersPerPixel: Double,
    markerRadiusPx: Float,
): Boolean {
    val radius = phoneAccuracyCircleRadiusMeters(accuracyMeters)
    val usableScale = metersPerPixel.isFinite() && metersPerPixel > 0.0
    return radius != null && usableScale && radius / metersPerPixel > markerRadiusPx
}

/**
 * The zoom from which the circle reaches past the marker; below it the circle is hidden. Zooming in only makes the
 * circle larger, so one minimum zoom per fix replaces a check on every camera move.
 */
internal fun phoneAccuracyCircleMinZoom(
    accuracyMeters: Float,
    latitudeDegrees: Double,
    markerRadiusPx: Float,
    worldSizePx: Double,
): Double {
    val metersPerPixelAtZoomZero = phoneMapMetersPerPixel(latitudeDegrees, zoom = 0.0, worldSizePx = worldSizePx)
    return ln(markerRadiusPx * metersPerPixelAtZoomZero / accuracyMeters) / ln(2.0)
}

/**
 * The circle's ring as longitude/latitude pairs, closed. A local flat-earth step is exact enough for a radius of a
 * few hundred metres.
 */
internal fun phoneAccuracyCircleRing(
    latitudeDegrees: Double,
    longitudeDegrees: Double,
    radiusMeters: Double,
    segments: Int = ACCURACY_CIRCLE_SEGMENTS,
): List<Pair<Double, Double>> {
    val latitudeStep = radiusMeters / EARTH_RADIUS_METERS / DEGREES_TO_RADIANS
    val longitudeStep = latitudeStep / cos(latitudeDegrees * DEGREES_TO_RADIANS)
    return (0..segments).map { index ->
        val angle = 2.0 * PI * (index % segments) / segments
        (longitudeDegrees + longitudeStep * cos(angle)) to (latitudeDegrees + latitudeStep * sin(angle))
    }
}
