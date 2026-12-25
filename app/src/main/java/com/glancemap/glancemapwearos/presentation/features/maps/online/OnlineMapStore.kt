package com.glancemap.glancemapwearos.presentation.features.maps.online

import com.glancemap.glancemapwearos.core.maps.isOnlineMapSelection
import com.glancemap.glancemapwearos.presentation.features.maps.WearHillshadeMapFile
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.Tile
import org.mapsforge.core.util.LatLongUtils
import org.mapsforge.core.util.MercatorProjection
import org.mapsforge.map.datastore.MapDataStore
import org.mapsforge.map.datastore.MapReadResult
import org.mapsforge.map.datastore.MultiMapDataStore
import org.mapsforge.map.layer.Layer
import org.mapsforge.map.layer.Layers
import org.mapsforge.map.reader.MapFile
import java.io.File

/** Hill shading and 3D read a map file for its area. An online map has none, so it covers the world, empty. */
internal fun openMapStore(mapFile: File): MapDataStore {
    val online = isOnlineMapSelection(mapFile.path)
    return if (online) EmptyWorldStore() else MapFile(mapFile)
}

/** [openMapStore] for the hill shading layer, whose cache must know when each tile is started. */
internal fun openHillshadeStore(
    mapFile: File,
    onTileStarted: (Tile) -> Unit,
): MapDataStore {
    val online = isOnlineMapSelection(mapFile.path)
    return if (online) EmptyWorldStore(onTileStarted) else WearHillshadeMapFile(mapFile, onTileStarted)
}

/** Where a layer belongs that is drawn directly over the map, whether that is [offlineLayer] or an online one. */
internal fun Layers.indexAboveMap(offlineLayer: Layer?): Int {
    val hasMap = size() > 0 && (offlineLayer != null || get(0) is OnlineTileLayer)
    return if (hasMap) 1 else 0
}

private class EmptyWorldStore(
    private val onTileStarted: (Tile) -> Unit = {},
) : MultiMapDataStore(DataPolicy.RETURN_FIRST) {
    override fun boundingBox() =
        BoundingBox(
            MercatorProjection.LATITUDE_MIN,
            LatLongUtils.LONGITUDE_MIN,
            MercatorProjection.LATITUDE_MAX,
            LatLongUtils.LONGITUDE_MAX,
        )

    override fun getDataTimestamp(tile: Tile) = 0L

    override fun readMapData(tile: Tile): MapReadResult {
        onTileStarted(tile)
        return MapReadResult()
    }

    override fun supportsTile(tile: Tile) = true

    override fun supportsFullTile(tile: Tile) = true

    override fun supportsArea(
        boundingBox: BoundingBox,
        zoomLevel: Byte,
    ) = true

    override fun supportsFullArea(
        boundingBox: BoundingBox,
        zoomLevel: Byte,
    ) = true
}
