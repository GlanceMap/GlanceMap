package com.glancemap.glancemapcompanionapp.map.offline

import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import java.io.File

/** Checks an MBTiles file from its metadata and one tile, without reading the rest or changing it. */
internal fun readMbtiles(file: File): MbtilesContent =
    readMbtilesDatabase(file) { db ->
        val values = db.mbtilesValues()
        if (isVectorMbtiles(values)) {
            db.vectorMbtiles(values)
        } else {
            val metadata = rasterMbtilesMetadata(values)
            val zooms = metadata?.let { db.mbtilesZooms(values) }
            val tileSize = zooms?.let { db.mbtilesSample() }
            if (zooms == null || tileSize == null) {
                null
            } else {
                MbtilesContent.Raster(metadata.copy(tileSize = tileSize, minZoom = zooms.first))
            }
        }
    } ?: MbtilesContent.Invalid

/** Where the map opens: its declared bounds, else the area its tiles cover. */
internal fun readMbtilesStartBounds(file: File): MbtilesBounds? =
    readMbtilesDatabase(file) { db ->
        val index = MbtilesDatabaseIndex(db)
        mbtilesMetadata(db.mbtilesValues())?.bounds
            ?: if (file.length() <= MAX_UNINDEXED_BYTES || index.isIndexed()) {
                mbtilesTileBounds(index)
            } else {
                db.firstMbtilesTile()?.let { mbtilesBounds(it.zoom.toInt(), it.x..it.x, it.y..it.y) }
            }
    }

/**
 * The area the map really covers, or null when that is unknown. Unlike [readMbtilesStartBounds] it is not a guess
 * to open the map at: elevation and routing files are downloaded for all of it. Files made for a small area often
 * declare the whole world, so then their tiles are asked instead.
 */
internal fun readMbtilesCoverage(file: File): MbtilesBounds? =
    readMbtilesDatabase(file) { db ->
        val index = MbtilesDatabaseIndex(db)
        val declared = mbtilesMetadata(db.mbtilesValues())?.bounds
        declared?.takeUnless { it.isWholeWorld() }
            ?: index
                .takeIf { file.length() <= MAX_UNINDEXED_BYTES || it.isIndexed() }
                ?.let(::mbtilesTileBounds)
                ?.takeUnless { it.isWholeWorld() }
    }

private fun <T> readMbtilesDatabase(
    file: File,
    read: (SQLiteDatabase) -> T?,
): T? =
    runCatching {
        val flags = SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
        SQLiteDatabase.openDatabase(file.absolutePath, null, flags, KEEP_DAMAGED_FILE).use(read)
    }.getOrNull()

/** Android's default handler deletes a damaged database, which here is the user's map. */
private val KEEP_DAMAGED_FILE = DatabaseErrorHandler { }

private fun SQLiteDatabase.mbtilesValues(): Map<String, String> {
    val values = mutableMapOf<String, String>()
    rawQuery("SELECT name, value FROM metadata", null).use { cursor ->
        while (cursor.moveToNext()) {
            if (!cursor.isNull(0) && !cursor.isNull(1)) values[cursor.getString(0)] = cursor.getString(1)
        }
    }
    return values
}

/** Vector tiles are not decoded here: MapLibre reads them, and the layer list picks the style. */
private fun SQLiteDatabase.vectorMbtiles(values: Map<String, String>): MbtilesContent.Vector? {
    val metadata = mbtilesMetadata(values)
    val layers = mbtilesVectorLayers(values["json"])
    val zooms = mbtilesZooms(values)?.takeIf { firstMbtilesTile() != null }
    return if (metadata == null || layers == null || zooms == null) {
        null
    } else {
        // MapLibre draws vector tiles as 512-pixel tiles, so the file opens from its own lowest zoom.
        MbtilesContent.Vector(metadata.copy(tileSize = VECTOR_TILE_SIZE, minZoom = zooms.first), layers)
    }
}

/** The declared zooms; files that leave one out are asked for the zooms of their tiles. */
private fun SQLiteDatabase.mbtilesZooms(values: Map<String, String>): IntRange? {
    val index = MbtilesDatabaseIndex(this)
    val lowest = values["minzoom"]?.toIntOrNull() ?: index.lowestZoom()
    val highest = values["maxzoom"]?.toIntOrNull() ?: index.highestZoom()
    return if (lowest == null || highest == null) {
        null
    } else {
        (lowest..highest).takeIf { validMbtilesZoomRange("$lowest", "$highest") }
    }
}

private class MbtilesTile(
    val zoom: Long,
    val x: Long,
    val y: Long,
    val bytes: Long,
)

private fun SQLiteDatabase.firstMbtilesTile(): MbtilesTile? {
    val query = "SELECT zoom_level, tile_column, tile_row, length(tile_data) FROM tiles LIMIT 1"
    return rawQuery(query, null).use { cursor ->
        if (!cursor.moveToFirst() || (0..3).any(cursor::isNull)) {
            null
        } else {
            MbtilesTile(cursor.getLong(0), cursor.getLong(1), cursor.getLong(2), cursor.getLong(3))
                .takeIf { it.zoom in 0..30 && it.x in 0 until (1L shl it.zoom.toInt()) }
                ?.takeIf { it.y in 0 until (1L shl it.zoom.toInt()) }
        }
    }
}

/** The tile size, from the first tile; null when that is not an image the map can show. */
private fun SQLiteDatabase.mbtilesSample(): Int? =
    firstMbtilesTile()
        ?.takeIf { it.bytes in 1..MAX_SAMPLE_BYTES }
        ?.let { rasterTileSize(mbtilesTileBytes(it)) }

private fun SQLiteDatabase.mbtilesTileBytes(tile: MbtilesTile): ByteArray {
    val size = tile.bytes.toInt()
    val bytes = ByteArray(size)
    val query =
        "SELECT substr(tile_data, ?, ?) FROM tiles " +
            "WHERE zoom_level = CAST(? AS INTEGER) AND tile_column = CAST(? AS INTEGER) " +
            "AND tile_row = CAST(? AS INTEGER) LIMIT 1"
    val position = arrayOf(tile.zoom.toString(), tile.x.toString(), tile.y.toString())
    var offset = 0
    while (offset < size) {
        val count = minOf(SAMPLE_CHUNK_BYTES, size - offset)
        val parameters = arrayOf((offset + 1).toString(), count.toString()) + position
        val chunk =
            requireNotNull(
                rawQuery(query, parameters).use { cursor ->
                    if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getBlob(0) else null
                },
            )
        require(chunk.size == count)
        chunk.copyInto(bytes, offset)
        offset += count
    }
    return bytes
}

/** Sorted one-row lookups: SQLite answers them from the index, also when `tiles` is a view. */
private class MbtilesDatabaseIndex(
    private val database: SQLiteDatabase,
) : MbtilesTileIndex {
    /** Without an index every lookup reads and sorts the whole file. */
    fun isIndexed(): Boolean =
        database.rawQuery("EXPLAIN QUERY PLAN $HIGHEST_ZOOM", null).use { plan ->
            val detail = plan.getColumnIndex("detail")
            generateSequence { if (plan.moveToNext()) plan.getString(detail) else null }.none { "TEMP B-TREE" in it }
        }

    fun lowestZoom(): Int? = number("SELECT zoom_level FROM tiles ORDER BY zoom_level LIMIT 1")?.toInt()

    override fun highestZoom(): Int? = number(HIGHEST_ZOOM)?.toInt()

    override fun columns(zoom: Int): LongRange? = range("tile_column", "zoom_level = $zoom")

    override fun columnFrom(
        zoom: Int,
        column: Long,
    ): Long? = number(first("tile_column", "zoom_level = $zoom AND tile_column >= $column"))

    override fun rows(
        zoom: Int,
        column: Long,
    ): LongRange? = range("tile_row", "zoom_level = $zoom AND tile_column = $column")

    private fun range(
        name: String,
        filter: String,
    ): LongRange? {
        val lowest = number(first(name, filter))
        val highest = number("SELECT $name FROM tiles WHERE $filter ORDER BY $name DESC LIMIT 1")
        return if (lowest == null || highest == null) null else lowest..highest
    }

    private fun first(
        name: String,
        filter: String,
    ): String = "SELECT $name FROM tiles WHERE $filter ORDER BY $name LIMIT 1"

    private fun number(query: String): Long? =
        database.rawQuery(query, null).use { cursor ->
            if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else null
        }

    private companion object {
        const val HIGHEST_ZOOM = "SELECT zoom_level FROM tiles ORDER BY zoom_level DESC LIMIT 1"
    }
}

internal const val MAX_SAMPLE_BYTES = 16 * 1024 * 1024
private const val SAMPLE_CHUNK_BYTES = 512 * 1024

/** Small enough to look through without an index. */
private const val MAX_UNINDEXED_BYTES = 64L * 1024 * 1024
private const val VECTOR_TILE_SIZE = 512
