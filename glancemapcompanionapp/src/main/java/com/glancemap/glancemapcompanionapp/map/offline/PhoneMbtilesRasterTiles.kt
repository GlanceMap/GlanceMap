package com.glancemap.glancemapcompanionapp.map.offline

import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.util.zip.GZIPInputStream

/** What a raster MBTiles file offers the 3D view: the zooms it has tiles for, where, and its cleaned credit. */
internal data class PhoneMbtilesRasterInfo(
    val zooms: IntRange,
    val bounds: MbtilesBounds?,
    val credit: String?,
)

/** MBTiles rows count from the south (TMS); map tiles count from the north (XYZ). The flip is its own inverse. */
internal fun phoneMbtilesTmsRow(
    zoom: Int,
    row: Int,
): Int = (1 shl zoom) - 1 - row

/** The TMS row to read for the XYZ tile, or null when the file has no zoom or no row for it. */
internal fun phoneMbtilesStoredRow(
    zooms: IntRange,
    zoom: Int,
    column: Int,
    row: Int,
): Int? {
    val count = if (zoom in 0..MAX_MBTILES_ZOOM) 1 shl zoom else 0
    return phoneMbtilesTmsRow(zoom, row).takeIf { zoom in zooms && column in 0 until count && row in 0 until count }
}

/** The declared zooms; a file that leaves one out is asked for the zooms of its tiles. Null when unusable. */
internal fun phoneMbtilesZooms(
    minimum: String?,
    maximum: String?,
    lowestTile: () -> Int?,
    highestTile: () -> Int?,
): IntRange? {
    if (!validMbtilesZoomRange(minimum, maximum)) return null
    val lowest = minimum?.toInt() ?: lowestTile()
    val highest = maximum?.toInt() ?: highestTile()
    return if (lowest == null || highest == null || lowest > highest) null else lowest..highest
}

/** The image inside [bytes], unzipped when a file stores its tiles gzipped; throws past [MAX_SAMPLE_BYTES]. */
internal fun phoneMbtilesImageBytes(bytes: ByteArray): ByteArray {
    if (bytes.size < 2 || bytes[0] != 0x1f.toByte() || bytes[1] != 0x8b.toByte()) return bytes
    val output = ByteArrayOutputStream()
    GZIPInputStream(ByteArrayInputStream(bytes)).use { input ->
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            require(output.size() + count <= MAX_SAMPLE_BYTES)
            output.write(buffer, 0, count)
        }
    }
    return output.toByteArray()
}

/** The metadata table of an MBTiles file, or null when it cannot be read. */
internal fun readPhoneMbtilesMetadata(file: File): Map<String, String>? {
    val read = runCatching { openPhoneMbtilesDatabase(file).use { it.phoneMbtilesValues() } }
    return read.getOrNull()
}

/** The bounds the file declares, without looking at its tiles. */
internal fun readPhoneMbtilesDeclaredBounds(file: File): MbtilesBounds? {
    val values = readPhoneMbtilesMetadata(file) ?: return null
    return mbtilesMetadata(values)?.bounds
}

/**
 * Raster tiles read in place from an MBTiles file, for the 3D view. The file is opened read-only and stays
 * open until [close]; Android's database serialises the reads, so tiles can be asked for from any thread.
 */
internal class PhoneMbtilesRasterTiles private constructor(
    private val database: SQLiteDatabase,
    val info: PhoneMbtilesRasterInfo,
) : Closeable {
    /** The stored image of the XYZ tile, or null when the file has none or is closed. */
    fun tile(
        zoom: Int,
        column: Int,
        row: Int,
    ): ByteArray? {
        val stored = phoneMbtilesStoredRow(info.zooms, zoom, column, row) ?: return null
        return runCatching {
            database
                .rawQuery(TILE_QUERY, arrayOf(zoom.toString(), column.toString(), stored.toString()))
                .use { cursor -> if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getBlob(0) else null }
        }.getOrNull()
    }

    override fun close() = database.close()

    companion object {
        /** Opens [file] when it is a raster MBTiles map; null for vector, damaged or unreadable files. */
        fun open(file: File): PhoneMbtilesRasterTiles? {
            val database = runCatching { openPhoneMbtilesDatabase(file) }.getOrNull() ?: return null
            val info = runCatching { database.phoneMbtilesRasterInfo() }.getOrNull()
            if (info == null) database.close()
            return info?.let { PhoneMbtilesRasterTiles(database, it) }
        }
    }
}

private fun SQLiteDatabase.phoneMbtilesRasterInfo(): PhoneMbtilesRasterInfo? {
    val values = phoneMbtilesValues().takeIf { phoneMbtilesKind(it) == PhoneMbtilesKind.RASTER } ?: return null
    val zooms =
        phoneMbtilesZooms(
            values["minzoom"],
            values["maxzoom"],
            lowestTile = { tileZoom("ASC") },
            highestTile = { tileZoom("DESC") },
        )
    val credit = mbtilesCredit(values["attribution"])
    return zooms?.let { PhoneMbtilesRasterInfo(it, mbtilesMetadata(values)?.bounds, credit) }
}

private fun SQLiteDatabase.tileZoom(order: String): Int? =
    rawQuery("SELECT zoom_level FROM tiles ORDER BY zoom_level $order LIMIT 1", null).use { cursor ->
        if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getInt(0) else null
    }

private fun SQLiteDatabase.phoneMbtilesValues(): Map<String, String> {
    val values = mutableMapOf<String, String>()
    rawQuery("SELECT name, value FROM metadata", null).use { cursor ->
        while (cursor.moveToNext()) {
            if (!cursor.isNull(0) && !cursor.isNull(1)) values[cursor.getString(0)] = cursor.getString(1)
        }
    }
    return values
}

private fun openPhoneMbtilesDatabase(file: File): SQLiteDatabase {
    val flags = SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
    return SQLiteDatabase.openDatabase(file.absolutePath, null, flags, KEEP_DAMAGED_FILE)
}

/** Android's default handler deletes a damaged database, which here is the user's map. */
private val KEEP_DAMAGED_FILE = DatabaseErrorHandler { }

/** The casts keep the lookup working when `tiles` is a view, whose columns have no integer affinity. */
private const val TILE_QUERY =
    "SELECT tile_data FROM tiles WHERE zoom_level = CAST(? AS INTEGER) " +
        "AND tile_column = CAST(? AS INTEGER) AND tile_row = CAST(? AS INTEGER) LIMIT 1"

private const val MAX_MBTILES_ZOOM = 30
