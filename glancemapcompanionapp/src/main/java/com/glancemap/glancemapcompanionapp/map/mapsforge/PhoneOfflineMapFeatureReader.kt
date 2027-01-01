package com.glancemap.glancemapcompanionapp.map.mapsforge

import com.glancemap.trailcore.geo.GeoPoint
import org.mapsforge.core.model.Tile
import org.mapsforge.core.util.MercatorProjection
import org.mapsforge.map.datastore.MapReadResult
import org.mapsforge.map.reader.MapFile
import kotlin.math.cos

/**
 * Reads the named items around the tap from the map's data at the current zoom. It opens its own
 * [MapFile] so a lookup never shares, or outlives, the renderer's file across a map swap.
 */
internal fun readPhoneOfflineMapFeatureCandidates(
    query: PhoneOfflineMapFeatureQuery,
): List<PhoneOfflineMapFeatureCandidate> {
    val mapFile = MapFile(query.mapFile)
    try {
        val info = mapFile.mapFileInfo
        val zoom = query.zoom.coerceIn(info.zoomLevelMin, info.zoomLevelMax)
        val latitude = query.point.latitude.coerceIn(-MAX_MERCATOR_LATITUDE, MAX_MERCATOR_LATITUDE)
        val longitude = query.point.longitude
        val latitudeDelta = query.toleranceMeters / PHONE_METERS_PER_DEGREE_LATITUDE
        val longitudeDelta =
            query.toleranceMeters /
                (PHONE_METERS_PER_DEGREE_LATITUDE * cos(Math.toRadians(latitude)).coerceAtLeast(PHONE_MIN_COSINE))
        val maxTile = Tile.getMaxTileNumber(zoom)
        val upperLeft =
            Tile(
                tileX(longitude - longitudeDelta, zoom, maxTile),
                tileY(latitude + latitudeDelta, zoom, maxTile),
                zoom,
                query.tileSizePx,
            )
        val lowerRight =
            Tile(
                tileX(longitude + longitudeDelta, zoom, maxTile),
                tileY(latitude - latitudeDelta, zoom, maxTile),
                zoom,
                query.tileSizePx,
            )
        return mapFile.readNamedItems(upperLeft, lowerRight)?.toPhoneOfflineMapFeatureCandidates().orEmpty()
    } finally {
        mapFile.close()
    }
}

private fun MapReadResult.toPhoneOfflineMapFeatureCandidates(): List<PhoneOfflineMapFeatureCandidate> {
    val points =
        pois.mapNotNull { poi ->
            runCatching {
                PhoneOfflineMapFeatureCandidate(
                    tags = poi.tags.associate { tag -> tag.key to tag.value },
                    rings = listOf(listOf(GeoPoint(poi.position.latitude, poi.position.longitude))),
                    isPoint = true,
                )
            }.getOrNull()
        }
    val lines =
        ways.mapNotNull { way ->
            runCatching {
                PhoneOfflineMapFeatureCandidate(
                    tags = way.tags.associate { tag -> tag.key to tag.value },
                    rings =
                        way.latLongs.map { ring ->
                            ring.map { point -> GeoPoint(point.latitude, point.longitude) }
                        },
                    isPoint = false,
                )
            }.getOrNull()
        }
    return points + lines
}

private fun tileX(
    longitude: Double,
    zoom: Byte,
    maxTile: Int,
): Int = MercatorProjection.longitudeToTileX(longitude.coerceIn(-180.0, 180.0), zoom).coerceIn(0, maxTile)

private fun tileY(
    latitude: Double,
    zoom: Byte,
    maxTile: Int,
): Int =
    MercatorProjection
        .latitudeToTileY(latitude.coerceIn(-MAX_MERCATOR_LATITUDE, MAX_MERCATOR_LATITUDE), zoom)
        .coerceIn(0, maxTile)

private const val MAX_MERCATOR_LATITUDE = 85.05
