package com.glancemap.glancemapcompanionapp.map.offline

import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.graphics.Color
import java.io.ByteArrayOutputStream
import java.io.File

internal data class MbtilesTestTile(
    val zoom: Int,
    val column: Int,
    val row: Int,
    val bytes: ByteArray,
)

/** A small MBTiles file, written here so that the tests need no downloaded map. */
internal fun writeTestMbtiles(
    file: File,
    metadata: Map<String, String>,
    tiles: List<MbtilesTestTile>,
    indexed: Boolean = true,
): File {
    SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
        db.execSQL("CREATE TABLE metadata (name TEXT, value TEXT)")
        db.execSQL("CREATE TABLE tiles (zoom_level INTEGER, tile_column INTEGER, tile_row INTEGER, tile_data BLOB)")
        if (indexed) db.execSQL("CREATE UNIQUE INDEX tile_index ON tiles (zoom_level, tile_column, tile_row)")
        metadata.forEach { (name, value) -> db.execSQL("INSERT INTO metadata VALUES (?, ?)", arrayOf(name, value)) }
        tiles.forEach {
            db.execSQL("INSERT INTO tiles VALUES (?, ?, ?, ?)", arrayOf<Any>(it.zoom, it.column, it.row, it.bytes))
        }
    }
    return file
}

internal fun testTileImage(
    size: Int = 256,
    format: Bitmap.CompressFormat = Bitmap.CompressFormat.PNG,
): ByteArray {
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    bitmap.eraseColor(Color.RED)
    return ByteArrayOutputStream().use { output ->
        bitmap.compress(format, 100, output)
        bitmap.recycle()
        output.toByteArray()
    }
}

/** A vector tile with one square that covers it, in [layer], encoded as the MVT 2.1 spec describes. */
internal fun testVectorTile(layer: String): ByteArray {
    val outside = 64
    val side = 4096 + 2 * outside
    // MoveTo one point, LineTo three, ClosePath; coordinates are zigzag deltas, rings run clockwise.
    val geometry =
        listOf(9, zigzag(-outside), zigzag(-outside), 26, zigzag(side), 0, 0, zigzag(side), zigzag(-side), 0, 15)
    val feature =
        protobufVarint(3, 3) + // POLYGON
            protobufBytes(4, geometry.fold(ByteArray(0)) { bytes, value -> bytes + varint(value.toLong()) })
    val vectorLayer =
        protobufVarint(15, 2) +
            protobufBytes(1, layer.toByteArray()) +
            protobufBytes(2, feature) +
            protobufVarint(5, 4096)
    return protobufBytes(3, vectorLayer)
}

/** The `vector_layers` metadata of a file whose layers are [layers]. */
internal fun testVectorLayersJson(vararg layers: String): String {
    val entries = layers.joinToString(",") { """{"id":"$it","fields":{}}""" }
    return """{"vector_layers":[$entries]}"""
}

private fun zigzag(value: Int): Int = (value shl 1) xor (value shr 31)

private fun protobufVarint(
    field: Int,
    value: Long,
): ByteArray = varint((field shl 3).toLong()) + varint(value)

private fun protobufBytes(
    field: Int,
    bytes: ByteArray,
): ByteArray = varint(((field shl 3) or 2).toLong()) + varint(bytes.size.toLong()) + bytes

private fun varint(value: Long): ByteArray {
    val output = ByteArrayOutputStream()
    var remaining = value
    while (remaining >= 0x80) {
        output.write(((remaining and 0x7f) or 0x80).toInt())
        remaining = remaining ushr 7
    }
    output.write(remaining.toInt())
    return output.toByteArray()
}
