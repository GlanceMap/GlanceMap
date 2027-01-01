package com.glancemap.glancemapcompanionapp.map.offline.bundle

import android.database.sqlite.SQLiteDatabase
import com.glancemap.trailcore.dem.HgtTileId
import com.glancemap.trailcore.dem.MAPTERHORN_ATTRIBUTION_URL
import com.glancemap.trailcore.dem.MapterhornTileId
import com.glancemap.trailcore.dem.mapterhornHgtMarker
import java.io.File
import java.io.FileInputStream
import java.io.IOException

private val SQLITE_HEADER = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)

/**
 * Writes one Fine elevation file: an MBTiles database holding the downloaded Mapterhorn tiles of a 1° tile as they
 * are (WebP, Terrarium encoding, rows in TMS order). Tiles the server did not have are simply absent.
 */
internal fun writePhoneFineDemMbtiles(
    output: File,
    tile: HgtTileId,
    zoom: Int,
    tiles: List<Pair<MapterhornTileId, File>>,
) {
    if (output.exists() && !output.delete()) throw IOException("Cannot replace ${output.name}")
    val bounds = "${tile.westLongitude},${tile.southLatitude},${tile.westLongitude + 1},${tile.southLatitude + 1}"
    val metadata =
        listOf(
            "name" to "${tile.name} elevation",
            "format" to "webp",
            "type" to "baselayer",
            "encoding" to "terrarium",
            "minzoom" to zoom.toString(),
            "maxzoom" to zoom.toString(),
            "bounds" to bounds,
            "attribution" to "<a href=\"$MAPTERHORN_ATTRIBUTION_URL\">© Mapterhorn</a>",
            "description" to mapterhornHgtMarker(zoom),
        )
    val database = SQLiteDatabase.openOrCreateDatabase(output, null)
    try {
        database.execSQL("CREATE TABLE metadata (name TEXT, value TEXT)")
        database.execSQL(
            "CREATE TABLE tiles (zoom_level INTEGER, tile_column INTEGER, tile_row INTEGER, tile_data BLOB)",
        )
        database.execSQL("CREATE UNIQUE INDEX tile_index ON tiles (zoom_level, tile_column, tile_row)")
        database.beginTransaction()
        try {
            database.insertMetadata(metadata)
            database.insertTiles(tiles)
            database.setTransactionSuccessful()
        } finally {
            database.endTransaction()
        }
    } finally {
        database.close()
    }
}

private fun SQLiteDatabase.insertMetadata(metadata: List<Pair<String, String>>) =
    compileStatement("INSERT INTO metadata (name, value) VALUES (?, ?)").use { insert ->
        metadata.forEach { (name, value) ->
            insert.bindString(1, name)
            insert.bindString(2, value)
            insert.executeInsert()
        }
    }

private const val INSERT_TILE = "INSERT INTO tiles (zoom_level, tile_column, tile_row, tile_data) VALUES (?, ?, ?, ?)"

private fun SQLiteDatabase.insertTiles(tiles: List<Pair<MapterhornTileId, File>>) =
    compileStatement(INSERT_TILE).use { insert ->
        tiles.forEach { (id, file) ->
            insert.bindLong(1, id.zoom.toLong())
            insert.bindLong(2, id.x.toLong())
            insert.bindLong(3, ((1 shl id.zoom) - 1 - id.y).toLong())
            insert.bindBlob(4, file.readBytes())
            insert.executeInsert()
        }
    }

/** A Fine file is an SQLite database; the full check of its tiles happens when it is read. */
internal fun validatePhoneFineDemFile(file: File) {
    val header = ByteArray(SQLITE_HEADER.size)
    val read = FileInputStream(file).use { it.read(header) }
    check(read == header.size && header.contentEquals(SQLITE_HEADER)) { "Invalid Fine elevation file." }
}
