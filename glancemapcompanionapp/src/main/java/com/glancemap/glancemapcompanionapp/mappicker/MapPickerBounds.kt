package com.glancemap.glancemapcompanionapp.mappicker

import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import java.util.Locale
import kotlin.math.abs

private const val MAP_LATITUDE_LIMIT = 85.0

internal const val MIN_PICKER_SPAN = 0.02

internal data class MapPickerBounds(
    val west: Double,
    val south: Double,
    val east: Double,
    val north: Double,
) {
    val lonSpan: Double = abs(east - west)
    val latSpan: Double = abs(north - south)
    val areaDegrees: Double = lonSpan * latSpan

    fun toBboxString(): String =
        listOf(west, south, east, north)
            .joinToString(",") { coordinate ->
                String
                    .format(Locale.US, "%.5f", coordinate)
                    .trimEnd('0')
                    .trimEnd('.')
            }

    fun center(): LatLng = LatLng((south + north) / 2.0, (west + east) / 2.0)

    fun movedTo(
        latitude: Double,
        longitude: Double,
    ): MapPickerBounds =
        safe(
            west = longitude - lonSpan / 2.0,
            south = latitude - latSpan / 2.0,
            east = longitude + lonSpan / 2.0,
            north = latitude + latSpan / 2.0,
        )

    fun toMapLibreBounds(): LatLngBounds {
        val renderSouth = south.coerceIn(-MAP_LATITUDE_LIMIT, MAP_LATITUDE_LIMIT)
        val renderNorth = north.coerceIn(-MAP_LATITUDE_LIMIT, MAP_LATITUDE_LIMIT)
        return LatLngBounds
            .Builder()
            .include(LatLng(renderSouth, west))
            .include(LatLng(renderNorth, east))
            .build()
    }

    companion object {
        fun parseOrNull(input: String): MapPickerBounds? {
            val values =
                input
                    .split(',')
                    .map { it.trim().toDoubleOrNull() }
            val bounds =
                if (values.size == 4 && values.none { it == null }) {
                    MapPickerBounds(
                        west = values[0] ?: 0.0,
                        south = values[1] ?: 0.0,
                        east = values[2] ?: 0.0,
                        north = values[3] ?: 0.0,
                    )
                } else {
                    null
                }

            return bounds?.takeIf { candidate ->
                val longitudeValid = candidate.west in -180.0..180.0 && candidate.east in -180.0..180.0
                val latitudeValid = candidate.south in -90.0..90.0 && candidate.north in -90.0..90.0
                val ordered = candidate.west < candidate.east && candidate.south < candidate.north
                longitudeValid && latitudeValid && ordered
            }
        }

        fun safe(
            west: Double,
            south: Double,
            east: Double,
            north: Double,
            minSpan: Double = MIN_PICKER_SPAN,
        ): MapPickerBounds {
            var safeWest = west.coerceIn(-180.0, 180.0)
            var safeEast = east.coerceIn(-180.0, 180.0)
            var safeSouth = south.coerceIn(-MAP_LATITUDE_LIMIT, MAP_LATITUDE_LIMIT)
            var safeNorth = north.coerceIn(-MAP_LATITUDE_LIMIT, MAP_LATITUDE_LIMIT)
            if (safeWest > safeEast) {
                val oldWest = safeWest
                safeWest = safeEast
                safeEast = oldWest
            }
            if (safeSouth > safeNorth) {
                val oldSouth = safeSouth
                safeSouth = safeNorth
                safeNorth = oldSouth
            }
            if (safeEast - safeWest < minSpan) {
                val center = (safeWest + safeEast) / 2.0
                safeWest = (center - minSpan / 2.0).coerceIn(-180.0, 180.0 - minSpan)
                safeEast = safeWest + minSpan
            }
            if (safeNorth - safeSouth < minSpan) {
                val center = (safeSouth + safeNorth) / 2.0
                safeSouth = (center - minSpan / 2.0).coerceIn(-MAP_LATITUDE_LIMIT, MAP_LATITUDE_LIMIT - minSpan)
                safeNorth = safeSouth + minSpan
            }
            return MapPickerBounds(safeWest, safeSouth, safeEast, safeNorth)
        }

        fun defaultAround(
            latitude: Double,
            longitude: Double,
        ): MapPickerBounds =
            safe(
                west = longitude - 0.35,
                south = latitude - 0.25,
                east = longitude + 0.35,
                north = latitude + 0.25,
            )
    }
}
