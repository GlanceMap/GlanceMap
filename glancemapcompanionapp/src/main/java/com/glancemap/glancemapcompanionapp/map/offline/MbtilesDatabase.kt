package com.glancemap.glancemapcompanionapp.map.offline

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.graphics.BitmapFactory
import java.io.ByteArrayInputStream
import java.io.File
import java.util.zip.GZIPInputStream

/** Read the required MBTiles tables without changing the imported database. */
internal fun readMbtilesMetadata(file: File): MbtilesMetadata? =
    runCatching {
        SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            val values = db.mbtilesValues()
            val metadata = mbtilesMetadata(values) ?: return@use null
            if (!db.mbtilesZoomsValid(values)) return@use null
            val query = "SELECT zoom_level, tile_column, tile_row, length(tile_data) FROM tiles LIMIT 1"
            db.rawQuery(query, null).use { cursor -> cursor.mbtilesSample(metadata, db) }
        }
    }.getOrNull()

private fun SQLiteDatabase.mbtilesValues(): Map<String, String> {
    val values = mutableMapOf<String, String>()
    rawQuery("SELECT name, value FROM metadata", null).use { cursor ->
        while (cursor.moveToNext()) {
            if (!cursor.isNull(0) && !cursor.isNull(1)) values[cursor.getString(0)] = cursor.getString(1)
        }
    }
    return values
}

private fun SQLiteDatabase.mbtilesZoomsValid(values: Map<String, String>): Boolean {
    if (values["minzoom"] != null && values["maxzoom"] != null) return true
    return rawQuery("SELECT MIN(zoom_level), MAX(zoom_level) FROM tiles", null).use { cursor ->
        if (!cursor.moveToFirst() || cursor.isNull(0) || cursor.isNull(1)) {
            false
        } else {
            validMbtilesZoomRange(cursor.getString(0), cursor.getString(1))
        }
    }
}

private fun Cursor.mbtilesSample(
    metadata: MbtilesMetadata,
    database: SQLiteDatabase,
): MbtilesMetadata? {
    if (!moveToFirst() || (0..3).any(::isNull)) return null
    val zoom = getLong(0)
    val positionValid =
        zoom in 0..30 &&
            getLong(1) in 0 until (1L shl zoom.toInt()) &&
            getLong(2) in 0 until (1L shl zoom.toInt())
    val length = getLong(3)
    return if (positionValid && length > 0 && length <= MAX_SAMPLE_BYTES) {
        val bytes = database.mbtilesTileBytes(zoom, getLong(1), getLong(2), length.toInt())
        if (metadata.format == MbtilesFormat.VECTOR) {
            metadata.takeIf { validMbtilesVectorTile(bytes) }
        } else {
            rasterTileSize(bytes)?.let { metadata.copy(tileSize = it) }
        }
    } else {
        null
    }
}

private fun SQLiteDatabase.mbtilesTileBytes(
    zoom: Long,
    x: Long,
    y: Long,
    size: Int,
): ByteArray {
    val bytes = ByteArray(size)
    val query =
        "SELECT substr(tile_data, ?, ?) FROM tiles " +
            "WHERE zoom_level = CAST(? AS INTEGER) AND tile_column = CAST(? AS INTEGER) " +
            "AND tile_row = CAST(? AS INTEGER) LIMIT 1"
    var offset = 0
    while (offset < size) {
        val count = minOf(SAMPLE_CHUNK_BYTES, size - offset)
        val parameters = arrayOf((offset + 1).toString(), count.toString(), zoom.toString(), x.toString(), y.toString())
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

private fun rasterTileSize(bytes: ByteArray): Int? {
    val decoded =
        if (bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()) {
            GZIPInputStream(ByteArrayInputStream(bytes)).use { readLimitedMbtilesBytes(it, MAX_SAMPLE_BYTES) }
        } else {
            bytes
        }
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(decoded, 0, decoded.size, options)
    return options.outWidth.takeIf { it == options.outHeight && it in SUPPORTED_TILE_SIZES }
}

private const val MAX_SAMPLE_BYTES = 16 * 1024 * 1024
private const val SAMPLE_CHUNK_BYTES = 512 * 1024
private val SUPPORTED_TILE_SIZES = setOf(256, 512)
