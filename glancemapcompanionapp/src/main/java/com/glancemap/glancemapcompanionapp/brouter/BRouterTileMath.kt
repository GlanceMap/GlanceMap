package com.glancemap.glancemapcompanionapp.brouter

import kotlin.math.abs
import kotlin.math.floor

internal object BRouterTileMath {
    private const val TILE_DEGREES = 5
    private const val BBOX_EPSILON = 1e-9

    fun parseBbox(input: String): RoutingBBox {
        val parts =
            input
                .split(",")
                .map { it.trim() }
                .filter { it.isNotBlank() }
        require(parts.size == 4) {
            "BBox must be west,south,east,north."
        }

        val minLon = parts[0].toDoubleOrNull() ?: error("Invalid west value in bbox.")
        val minLat = parts[1].toDoubleOrNull() ?: error("Invalid south value in bbox.")
        val maxLon = parts[2].toDoubleOrNull() ?: error("Invalid east value in bbox.")
        val maxLat = parts[3].toDoubleOrNull() ?: error("Invalid north value in bbox.")

        require(minLon < maxLon && minLat < maxLat) {
            "BBox is invalid. West/south must be smaller than east/north."
        }

        return RoutingBBox(
            minLon = minLon.coerceIn(-180.0, 180.0),
            minLat = minLat.coerceIn(-90.0, 90.0),
            maxLon = maxLon.coerceIn(-180.0, 180.0),
            maxLat = maxLat.coerceIn(-90.0, 90.0),
        )
    }

    fun tileFileNamesForBbox(bboxInput: String): List<String> = tileFileNamesForBbox(parseBbox(bboxInput))

    fun tileFileNamesForBbox(bbox: RoutingBBox): List<String> {
        val lonStart = tileOrigin(bbox.minLon)
        val lonEnd = tileOrigin(bbox.maxLon - BBOX_EPSILON)
        val latStart = tileOrigin(bbox.minLat)
        val latEnd = tileOrigin(bbox.maxLat - BBOX_EPSILON)

        val result = linkedSetOf<String>()
        var lat = latStart
        while (lat <= latEnd) {
            var lon = lonStart
            while (lon <= lonEnd) {
                result += tileFileName(swLon = lon, swLat = lat)
                lon += TILE_DEGREES
            }
            lat += TILE_DEGREES
        }
        return result.toList()
    }

    private fun tileOrigin(coordinate: Double): Int = floor(coordinate / TILE_DEGREES.toDouble()).toInt() * TILE_DEGREES

    private fun tileFileName(
        swLon: Int,
        swLat: Int,
    ): String = "${formatTileCoord(swLon, 'E', 'W')}_${formatTileCoord(swLat, 'N', 'S')}.rd5"

    private fun formatTileCoord(
        value: Int,
        positivePrefix: Char,
        negativePrefix: Char,
    ): String {
        val prefix = if (value < 0) negativePrefix else positivePrefix
        return "$prefix${abs(value)}"
    }
}

internal fun formatCoord(value: Double): String = "%1$.5f".format(value)
