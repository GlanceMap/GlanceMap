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
