package com.glancemap.glancemapcompanionapp.map.offline

import android.graphics.Bitmap
import com.glancemap.glancemapcompanionapp.map.terrain.DemReliefElevations
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneElevationRepository
import com.glancemap.glancemapcompanionapp.map.terrain.ReliefArea
import com.glancemap.glancemapcompanionapp.map.terrain.ReliefTile
import com.glancemap.glancemapcompanionapp.map.terrain.TERRARIUM_TILE_SIZE
import com.glancemap.glancemapcompanionapp.map.terrain.hillshadeTileElevations
import com.glancemap.glancemapcompanionapp.map.terrain.hillshadeTileZoom
import com.glancemap.glancemapcompanionapp.map.terrain.reliefTilesCovering
import com.glancemap.glancemapcompanionapp.map.terrain.terrariumPixel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.util.Collections

/** Lowest zoom of the local DEM tiles; the hillshade is not drawn further out. */
internal const val MBTILES_HILLSHADE_MIN_ZOOM = 9

/**
 * What one pass over the visible area did. [needsRefresh] means a tile was written while it was in view, possibly
 * after MapLibre had asked for it, in this pass or in one cancelled since the source was last refreshed.
 */
internal data class MbtilesHillshadePass(
    val generated: Int,
    val cached: Int,
    val needsRefresh: Boolean,
)

/**
 * Terrarium PNG tiles made from the phone's `.hgt` files, kept under [directory] for MapLibre's raster-dem source
 * to read through `file://`. MapLibre reads a tile once and never asks again, so tiles are written before they
 * are shown: the visible area at the zoom MapLibre will ask for, then a ring around it, so a short pan finds its
 * tiles ready. A tile with no DEM under it is never written and the hillshade leaves that area plain.
 */
internal class MbtilesHillshadeTiles(
    private val directory: File,
    private val repository: PhoneElevationRepository,
    val maxZoom: Int,
) {
    val tileUrl: String = "file://${directory.absolutePath}/{z}/{x}/{y}.png"
    private val empty: MutableSet<ReliefTile> = Collections.synchronizedSet(HashSet())
    private var writtenSinceTrim = 0

    @Volatile private var writtenInView = false

    /** Writes the missing tiles for [area] seen at [cameraZoom]; cancelling stops between two tiles. */
    suspend fun prepare(
        area: ReliefArea,
        cameraZoom: Double,
    ): MbtilesHillshadePass {
        val zoom =
            hillshadeTileZoom(cameraZoom, MBTILES_HILLSHADE_MIN_ZOOM, maxZoom)
                ?: return MbtilesHillshadePass(generated = 0, cached = 0, needsRefresh = writtenInView)
        val visible = reliefTilesCovering(area, zoom)
        val ring = reliefTilesCovering(area, zoom, margin = PREFETCH_RING) - visible.toSet()
        val elevations = DemReliefElevations(repository)
        val writer = TerrariumPngWriter()
        var generated = 0
        var cached = 0
        try {
            (visible + ring).forEachIndexed { index, tile ->
                currentCoroutineContext().ensureActive()
                when {
                    tile in empty || file(tile).isFile -> cached += 1
                    write(tile, elevations, writer) -> {
                        generated += 1
                        if (index < visible.size) writtenInView = true
                    }
                    else -> empty += tile
                }
            }
        } finally {
            writer.recycle()
        }
        writtenSinceTrim += generated
        if (writtenSinceTrim >= TRIM_EVERY_TILES) {
            writtenSinceTrim = 0
            trimMbtilesHillshadeCache(requireNotNull(directory.parentFile))
        }
        return MbtilesHillshadePass(generated, cached, writtenInView)
    }

    /** The source was added again, so MapLibre will ask for every visible tile anew. */
    fun markSourceRefreshed() {
        writtenInView = false
    }

    private fun file(tile: ReliefTile): File = File(directory, "${tile.path}.png")

    private fun write(
        tile: ReliefTile,
        elevations: DemReliefElevations,
        writer: TerrariumPngWriter,
    ): Boolean {
        val values = hillshadeTileElevations(tile, elevations) ?: return false
        val target = file(tile)
        val folder = requireNotNull(target.parentFile)
        // MapLibre may read the tile as soon as it exists, so it appears complete or not at all.
        val temporary = File(folder, "${tile.y}.png.tmp")
        val written =
            (folder.isDirectory || folder.mkdirs()) &&
                runCatching { writer.write(values, temporary) }.getOrDefault(false)
        val published = written && temporary.renameTo(target)
        if (!published) temporary.delete()
        return published
    }
}

/** One reusable bitmap per pass rather than one per tile. */
private class TerrariumPngWriter {
    private val pixels = IntArray(TERRARIUM_TILE_SIZE * TERRARIUM_TILE_SIZE)
    private val bitmap = Bitmap.createBitmap(TERRARIUM_TILE_SIZE, TERRARIUM_TILE_SIZE, Bitmap.Config.ARGB_8888)

    fun write(
        values: FloatArray,
        target: File,
    ): Boolean {
        for (index in pixels.indices) pixels[index] = terrariumPixel(values[index])
        bitmap.setPixels(pixels, 0, TERRARIUM_TILE_SIZE, 0, 0, TERRARIUM_TILE_SIZE, TERRARIUM_TILE_SIZE)
        // PNG is lossless; the quality argument is ignored.
        return target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    fun recycle() = bitmap.recycle()
}

/**
 * Keeps all local DEM tiles under [root], every data version included, within [MBTILES_HILLSHADE_CACHE_BYTES],
 * dropping the oldest first. Android may also clear the cache folder at any time; tiles are then made again.
 */
internal fun trimMbtilesHillshadeCache(
    root: File,
    budgetBytes: Long = MBTILES_HILLSHADE_CACHE_BYTES,
) {
    val tiles =
        root
            .walkTopDown()
            .filter { it.isFile }
            .sortedByDescending(File::lastModified)
            .toList()
    var used = 0L
    tiles.forEach { tile ->
        used += tile.length()
        if (used > budgetBytes) tile.delete()
    }
}

/** Under `cacheDir`; one folder per DEM data version inside it. */
internal const val MBTILES_HILLSHADE_CACHE_DIRECTORY = "mbtiles-relief-dem"
private const val MBTILES_HILLSHADE_CACHE_BYTES = 96L * 1024 * 1024
private const val TRIM_EVERY_TILES = 64
private const val PREFETCH_RING = 1
