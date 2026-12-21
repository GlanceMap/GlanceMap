package com.glancemap.glancemapcompanionapp.map.terrain

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineDemSource
import com.glancemap.glancemapcompanionapp.map.offline.bundle.decodeMapterhornHeights
import com.glancemap.trailcore.dem.MapterhornTileId
import java.io.File
import java.util.Locale
import kotlin.math.floor

/** Decoded tiles take 1 MB each; a relief tile or a 3D grid at zoom 11 touches up to about twelve. */
private const val FINE_DECODED_TILES = 16
private const val FINE_OPEN_FILES = 4
private val NO_TILE = FloatArray(0)

/** Fine elevation for the map's readers, from the phone's `elevation/mapterhorn_fine` folder. */
internal fun phoneFineElevation(context: Context): PhoneFineElevation {
    val store = PhoneElevationStore(context)
    return PhoneFineElevation { store.directory(PhoneOfflineDemSource.FINE) }
}

/** A Fine elevation file (`mapterhorn_fine/N45/N45E006.mbtiles`), listed and deleted like the HGT files. */
internal fun File.isPhoneFineDemFile(): Boolean {
    val sourceFolder = parentFile?.parentFile?.name
    return name.endsWith(".mbtiles", ignoreCase = true) && sourceFolder == PhoneOfflineDemSource.FINE.id
}

/** Fine elevation as [PhoneElevationRepository] reads it. */
internal interface PhoneFineElevationSource {
    /** True when Fine data exists for the 1° tile. */
    fun coversTile(
        latitudeTile: Int,
        longitudeTile: Int,
    ): Boolean

    /** The Fine height, or null where it has no data there. */
    fun elevationAt(
        latitude: Double,
        longitude: Double,
    ): Double?

    fun invalidate()
}

/**
 * What [PhoneElevationRepository.loadTile] returns for a 1° tile Fine data covers: it holds no samples, only Fine's
 * axis length, and [PhoneElevationRepository.elevationAtUsingTile] reads Fine, then HGT, for it.
 */
internal val PHONE_FINE_DEM_TILE = PhoneDemTile(PHONE_FINE_DEM_AXIS, 0, java.nio.ShortBuffer.allocate(0))

/**
 * Reads the phone's Fine elevation files: one MBTiles file per 1° tile
 * (`elevation/mapterhorn_fine/N45/N45E006.mbtiles`) holding Mapterhorn's zoom-12 Terrarium WebP tiles as downloaded.
 * Used by the map's elevation readings, measure,
 * 3D and offline slope through [PhoneElevationRepository]; recording does not read it.
 */
internal class PhoneFineElevation(
    private val directory: () -> File,
) : PhoneFineElevationSource {
    private val covered = mutableMapOf<String, File?>()
    private val decoded =
        object : LinkedHashMap<MapterhornTileId, FloatArray>(FINE_DECODED_TILES, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<MapterhornTileId, FloatArray>?): Boolean {
                val full = size > FINE_DECODED_TILES
                return full
            }
        }
    private val databases =
        object : LinkedHashMap<File, SQLiteDatabase>(FINE_OPEN_FILES, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<File, SQLiteDatabase>?): Boolean {
                if (size <= FINE_OPEN_FILES) return false
                eldest?.value?.let { runCatching { it.close() } }
                return true
            }
        }

    /** True when a Fine file exists for the 1° tile; remembered until [invalidate]. */
    override fun coversTile(
        latitudeTile: Int,
        longitudeTile: Int,
    ): Boolean = fileFor(latitudeTile, longitudeTile) != null

    override fun elevationAt(
        latitude: Double,
        longitude: Double,
    ): Double? {
        val file = fileFor(floor(latitude).toInt(), floor(longitude).toInt()) ?: return null
        return phoneFineElevationAt(latitude, longitude) { tile -> heights(file, tile) }
    }

    override fun invalidate() {
        synchronized(covered) { covered.clear() }
        synchronized(decoded) { decoded.clear() }
        synchronized(databases) {
            databases.values.forEach { runCatching { it.close() } }
            databases.clear()
        }
    }

    private fun fileFor(
        latitudeTile: Int,
        longitudeTile: Int,
    ): File? {
        val tileId = phoneDemTileId(latitudeTile, longitudeTile)
        synchronized(covered) { if (covered.containsKey(tileId)) return covered[tileId] }
        val file =
            File(File(directory(), tileId.substring(0, 3)), "${tileId.uppercase(Locale.ROOT)}.mbtiles")
                .takeIf { it.isFile && it.length() > 0L }
        synchronized(covered) { covered[tileId] = file }
        return file
    }

    private fun heights(
        file: File,
        tile: MapterhornTileId,
    ): FloatArray? {
        synchronized(decoded) { decoded[tile]?.let { return it.takeIf(FloatArray::isNotEmpty) } }
        // A tile the file does not hold (no data there) or cannot decode is remembered as empty.
        val bytes = runCatching { tileBytes(file, tile) }.getOrNull()
        val heights = bytes?.let { decodeMapterhornHeights(it) } ?: NO_TILE
        synchronized(decoded) { decoded[tile] = heights }
        return heights.takeIf(FloatArray::isNotEmpty)
    }

    private fun tileBytes(
        file: File,
        tile: MapterhornTileId,
    ): ByteArray? {
        val database =
            synchronized(databases) {
                databases.getOrPut(file) {
                    SQLiteDatabase.openDatabase(
                        file.absolutePath,
                        null,
                        SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
                    )
                }
            }
        val tmsRow = (1 shl tile.zoom) - 1 - tile.y
        return database
            .rawQuery(
                "SELECT tile_data FROM tiles WHERE zoom_level = ? AND tile_column = ? AND tile_row = ?",
                arrayOf(tile.zoom.toString(), tile.x.toString(), tmsRow.toString()),
            ).use { cursor -> if (cursor.moveToFirst()) cursor.getBlob(0) else null }
    }
}
