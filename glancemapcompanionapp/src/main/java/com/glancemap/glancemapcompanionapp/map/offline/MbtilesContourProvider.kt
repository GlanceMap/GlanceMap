package com.glancemap.glancemapcompanionapp.map.offline

import android.os.SystemClock
import com.glancemap.glancemapcompanionapp.map.terrain.ContourTileCache
import com.glancemap.glancemapcompanionapp.map.terrain.ContourTileKey
import com.glancemap.glancemapcompanionapp.map.terrain.ContourTileLine
import com.glancemap.glancemapcompanionapp.map.terrain.DemReliefElevations
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneElevationRepository
import com.glancemap.glancemapcompanionapp.map.terrain.contourIntervalMeters
import com.glancemap.glancemapcompanionapp.map.terrain.contourTileLines
import com.glancemap.glancemapcompanionapp.map.terrain.reliefTileAt
import com.google.gson.JsonObject
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.style.sources.GeometryTileProvider
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

internal const val CONTOUR_ELEVATION_PROPERTY = "ele"
internal const val CONTOUR_INDEX_PROPERTY = "index"

/**
 * Contour tiles for a MapLibre custom geometry source. MapLibre calls it on its own worker threads, one call per
 * tile it needs, keeps the tiles it has, and drops queued tiles that panned out of view before they start;
 * rotation needs no new tiles. Traced tiles also stay in [cache], so a tile MapLibre evicted comes back without
 * tracing it again.
 */
internal class MbtilesContourProvider(
    private val repository: PhoneElevationRepository,
    private val dataKey: String,
    private val cache: ContourTileCache,
    private val counters: MbtilesReliefCounters,
) : GeometryTileProvider {
    override fun getFeaturesForBounds(
        bounds: LatLngBounds,
        zoom: Int,
    ): FeatureCollection {
        val interval = contourIntervalMeters(zoom) ?: return EMPTY
        val centre = bounds.center
        val key = ContourTileKey(reliefTileAt(zoom, centre.latitude, centre.longitude), interval, dataKey)
        val cached = cache.get(key)
        val lines =
            if (cached != null) {
                counters.contourHit()
                cached
            } else {
                trace(key)
            }
        return FeatureCollection.fromFeatures(lines.map(::contourFeature))
    }

    private fun trace(key: ContourTileKey): List<ContourTileLine> {
        val started = SystemClock.elapsedRealtime()
        // A failed tile draws nothing rather than taking MapLibre's worker thread down; it is traced again later.
        val lines =
            runCatching { contourTileLines(key.tile, key.interval, DemReliefElevations(repository)) }
                .onSuccess { cache.put(key, it) }
                .getOrDefault(emptyList())
        counters.contourTraced(SystemClock.elapsedRealtime() - started)
        return lines
    }
}

private fun contourFeature(line: ContourTileLine): Feature {
    val coordinates = line.coordinates
    val points = List(coordinates.size / 2) { Point.fromLngLat(coordinates[it * 2], coordinates[it * 2 + 1]) }
    val properties =
        JsonObject().apply {
            addProperty(CONTOUR_ELEVATION_PROPERTY, line.elevation)
            addProperty(CONTOUR_INDEX_PROPERTY, line.index)
        }
    return Feature.fromGeometry(LineString.fromLngLats(points), properties)
}

private val EMPTY: FeatureCollection = FeatureCollection.fromFeatures(emptyList<Feature>())
