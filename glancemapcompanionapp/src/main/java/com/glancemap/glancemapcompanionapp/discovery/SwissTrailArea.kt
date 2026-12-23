package com.glancemap.glancemapcompanionapp.discovery

import com.glancemap.trailcore.geo.GeoPoint

/**
 * Whether the searched area reaches Switzerland or Liechtenstein, the ground of the Swiss routes, or comes within
 * 3 km of them. Nothing is asked elsewhere.
 */
internal fun touchesSwissTrails(query: TrailDiscoveryQuery): Boolean {
    val area = query.bounds(OUTLINE_ERROR_METERS)
    return swissOutlines.any(area::touches)
}

/** The outlines below are at most this far from the real border. */
private const val OUTLINE_ERROR_METERS = 3000.0

/** Latitude and longitude, simplified from swisstopo's swissBOUNDARIES3D. */
private const val SWITZERLAND =
    "46.43,6.07 46.55,6.16 46.58,6.11 46.77,6.45 46.93,6.43 47.05,6.72 47.08,6.70 47.24,6.96 " +
        "47.29,6.94 47.33,7.06 47.37,7.02 47.35,6.88 47.45,7.00 47.49,6.98 47.49,7.20 47.44,7.17 " +
        "47.42,7.25 47.44,7.40 47.47,7.46 47.50,7.43 47.49,7.50 47.54,7.50 47.59,7.59 47.60,7.69 " +
        "47.56,7.63 47.53,7.69 47.59,7.82 47.54,7.94 47.56,8.09 47.62,8.21 47.57,8.33 47.57,8.46 " +
        "47.63,8.52 47.60,8.58 47.65,8.63 47.67,8.56 47.64,8.47 47.67,8.41 47.81,8.57 47.76,8.63 " +
        "47.80,8.66 47.76,8.73 47.69,8.73 47.68,8.79 47.74,8.81 47.65,8.89 47.69,9.02 47.66,9.26 " +
        "47.54,9.56 47.38,9.67 47.27,9.53 47.05,9.48 47.06,9.68 47.02,9.88 46.93,9.88 46.84,10.11 " +
        "46.87,10.23 46.93,10.24 46.93,10.32 47.00,10.38 46.94,10.49 46.68,10.38 46.64,10.40 46.62,10.49 " +
        "46.54,10.47 46.55,10.30 46.64,10.24 46.61,10.10 46.54,10.04 46.44,10.04 46.41,10.17 46.33,10.10 " +
        "46.26,10.18 46.23,10.15 46.23,10.04 46.38,9.96 46.35,9.74 46.29,9.71 46.29,9.63 46.31,9.54 " +
        "46.41,9.46 46.51,9.46 46.47,9.41 46.51,9.36 46.50,9.28 46.43,9.25 46.33,9.30 46.23,9.25 " +
        "46.04,9.01 45.97,8.99 45.90,9.09 45.82,9.02 45.83,8.91 45.87,8.95 45.96,8.89 45.99,8.79 " +
        "46.08,8.85 46.12,8.74 46.10,8.71 46.12,8.61 46.22,8.53 46.25,8.44 46.46,8.45 46.43,8.31 " +
        "46.38,8.31 46.27,8.09 46.15,8.16 46.10,8.03 46.01,8.01 46.00,7.91 45.92,7.87 45.92,7.72 " +
        "45.98,7.66 45.99,7.55 45.90,7.39 45.92,7.29 45.86,7.19 45.86,7.10 46.06,6.94 46.05,6.87 " +
        "46.12,6.90 46.14,6.80 46.28,6.86 46.35,6.77 46.43,6.82 46.46,6.52 46.40,6.34 46.31,6.22 " +
        "46.25,6.26 46.26,6.31 46.23,6.29 46.14,6.14 46.13,5.96 46.21,5.97 46.25,6.12 46.37,6.17 " +
        "46.43,6.07"

private const val LIECHTENSTEIN =
    "47.27,9.53 47.21,9.58 47.17,9.56 47.15,9.62 47.09,9.64 47.06,9.61 47.05,9.48 47.10,9.52 " +
        "47.18,9.49 47.27,9.53"

private val swissOutlines: List<List<GeoPoint>> by lazy { listOf(SWITZERLAND, LIECHTENSTEIN).map(::outline) }

private fun outline(points: String): List<GeoPoint> =
    points.split(' ').map { point ->
        val (latitude, longitude) = point.split(',').map(String::toDouble)
        GeoPoint(latitude, longitude)
    }
