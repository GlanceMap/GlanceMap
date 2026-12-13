package com.glancemap.glancemapcompanionapp.map.offline

import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(AndroidJUnit4::class)
class MbtilesMetadataTest {
    @Test
    fun readsRasterMetadataAndRejectsEmptyOrUnsupportedArchives() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val file = File.createTempFile("mbtiles-test", ".db", context.cacheDir)
        try {
            SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
                db.execSQL("CREATE TABLE metadata (name TEXT, value TEXT)")
                db.execSQL(
                    "CREATE TABLE tiles (zoom_level INTEGER, tile_column INTEGER, tile_row INTEGER, tile_data BLOB)",
                )
                db.execSQL("INSERT INTO metadata VALUES ('format', 'png')")
                assertNull(readMbtilesMetadata(file))
                db.execSQL("INSERT INTO tiles VALUES (0, 0, 0, X'01')")
                assertNull(readMbtilesMetadata(file))
                val bitmap = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
                val bytes =
                    ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
                bitmap.recycle()
                db.execSQL("UPDATE tiles SET tile_data = ?", arrayOf(bytes))
                assertEquals(MbtilesFormat.RASTER, readMbtilesMetadata(file)?.format)
                assertEquals(512, readMbtilesMetadata(file)?.tileSize)
                db.execSQL("UPDATE tiles SET zoom_level = 31")
                assertNull(readMbtilesMetadata(file))
                db.execSQL("UPDATE tiles SET zoom_level = 0")
                db.execSQL("UPDATE metadata SET value = 'pbf' WHERE name = 'format'")
                db.execSQL("UPDATE tiles SET tile_data = X'01'")
                assertNull(readMbtilesMetadata(file))
                val vector = byteArrayOf(0x1a, 5, 0x0a, 1, 'x'.code.toByte(), 0x78, 2)
                db.execSQL("UPDATE tiles SET tile_data = ?", arrayOf(vector))
                assertEquals(MbtilesFormat.VECTOR, readMbtilesMetadata(file)?.format)
                db.execSQL("UPDATE metadata SET value = 'unknown' WHERE name = 'format'")
                assertNull(readMbtilesMetadata(file))
            }
        } finally {
            file.delete()
        }
    }
}
