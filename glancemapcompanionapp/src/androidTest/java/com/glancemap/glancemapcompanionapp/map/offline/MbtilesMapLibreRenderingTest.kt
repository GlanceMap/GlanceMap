package com.glancemap.glancemapcompanionapp.map.offline

import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.viewinterop.AndroidView
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.map.maplibre.ensureMapLibreConfigured
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

@RunWith(AndroidJUnit4::class)
class MbtilesMapLibreRenderingTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun rendersLocalRasterTile() = renderTile("png", rasterTile())

    @Test
    fun rendersLocalVectorTile() = renderTile("pbf", vectorTile())

    @Test
    fun rendersNonLatinLabelFromLocalGlyphRange() = renderTile("pbf", vectorTile("Ж"), glyphs = true)

    private fun renderTile(
        format: String,
        tile: ByteArray,
        glyphs: Boolean = false,
    ) {
        val context = composeRule.activity
        val directory =
            java.nio.file.Files
                .createTempDirectory(context.cacheDir.toPath(), "mbtiles-render")
                .toFile()
        val file = File(directory, "test.mbtiles")
        createDatabase(file, format, tile)
        if (glyphs) {
            val font = File(directory, "fonts/Test").apply { mkdirs() }
            File(font, "0-255.pbf").writeBytes(glyphRange("0-255", 65))
            File(font, "1024-1279.pbf").writeBytes(glyphRange("1024-1279", 1046))
        }
        val style =
            if (format == "png") {
                mbtilesRasterStyle(file, "Test map")
            } else {
                requireNotNull(mbtilesVectorStyle(file, if (glyphs) GLYPH_STYLE else VECTOR_STYLE, directory))
            }
        val view = AtomicReference<MapView>()
        val redPixel = AtomicBoolean(false)
        val styleFile = File(directory, "style.json").apply { writeText(style) }
        val styleUri = "file://" + styleFile.toURI().toASCIIString().removePrefix("file:")
        showMap(styleUri, view, redPixel)
        try {
            composeRule.waitUntil(30_000) { redPixel.get() }
            assertTrue("The local $format tile should be visible", redPixel.get())
        } finally {
            composeRule.runOnUiThread {
                view.get()?.apply {
                    onPause()
                    onStop()
                    onDestroy()
                }
            }
            directory.deleteRecursively()
        }
    }

    private fun showMap(
        style: String,
        view: AtomicReference<MapView>,
        redPixel: AtomicBoolean,
    ) {
        val snapshotPending = AtomicBoolean(false)
        composeRule.setContent {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { viewContext ->
                    ensureMapLibreConfigured(viewContext)
                    MapView(viewContext).apply {
                        view.set(this)
                        onCreate(null)
                        onStart()
                        onResume()
                        getMapAsync { map ->
                            addOnDidFinishRenderingMapListener { complete ->
                                if (complete && snapshotPending.compareAndSet(false, true)) {
                                    map.snapshot { bitmap ->
                                        redPixel.set(hasRedNearCenter(bitmap))
                                        snapshotPending.set(false)
                                    }
                                }
                            }
                            map.setStyle(Style.Builder().fromUri(style)) {
                                map.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(0.0, 0.0), 0.0))
                            }
                        }
                    }
                },
            )
        }
    }

    private fun hasRedNearCenter(bitmap: Bitmap): Boolean {
        val centerX = bitmap.width / 2
        val centerY = bitmap.height / 2
        for (y in (centerY - 40).coerceAtLeast(0) until (centerY + 40).coerceAtMost(bitmap.height)) {
            for (x in (centerX - 40).coerceAtLeast(0) until (centerX + 40).coerceAtMost(bitmap.width)) {
                val color = bitmap.getPixel(x, y)
                if (Color.red(color) > 200 && Color.green(color) < 60) return true
            }
        }
        return false
    }

    private fun createDatabase(
        file: File,
        format: String,
        tile: ByteArray,
    ) {
        SQLiteDatabase.openOrCreateDatabase(file, null).use { database ->
            database.execSQL("CREATE TABLE metadata (name TEXT, value TEXT)")
            database.execSQL(
                "CREATE TABLE tiles (zoom_level INTEGER, tile_column INTEGER, tile_row INTEGER, tile_data BLOB)",
            )
            database.execSQL("INSERT INTO metadata VALUES ('format', ?)", arrayOf(format))
            database.execSQL("INSERT INTO metadata VALUES ('minzoom', '0')")
            database.execSQL("INSERT INTO metadata VALUES ('maxzoom', '0')")
            database.execSQL("INSERT INTO tiles VALUES (0, 0, 0, ?)", arrayOf(tile))
        }
    }

    private fun rasterTile(): ByteArray {
        val bitmap = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.RED)
        return ByteArrayOutputStream().use { output ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
            bitmap.recycle()
            output.toByteArray()
        }
    }

    private fun vectorTile(label: String? = null): ByteArray {
        val geometry = variableInt(9) + variableInt(4096) + variableInt(4096)
        val tags = if (label == null) byteArrayOf() else lengthField(0x12, byteArrayOf(0, 0))
        val feature = tags + byteArrayOf(0x18, 1) + lengthField(0x22, geometry)
        val properties =
            if (label == null) {
                byteArrayOf()
            } else {
                lengthField(0x1a, "name".toByteArray()) + lengthField(0x22, lengthField(0x0a, label.toByteArray()))
            }
        val layer =
            lengthField(0x0a, "points".toByteArray()) + lengthField(0x12, feature) + properties +
                byteArrayOf(0x28) + variableInt(4096) + byteArrayOf(0x78, 2)
        return lengthField(0x1a, layer)
    }

    private fun glyphRange(
        range: String,
        codePoint: Int,
    ): ByteArray {
        val glyph =
            byteArrayOf(0x08) + variableInt(codePoint) + lengthField(0x12, ByteArray(100) { 0xff.toByte() }) +
                byteArrayOf(0x18, 4, 0x20, 4, 0x28, 0, 0x30, 8, 0x38, 8)
        val stack =
            lengthField(0x0a, "Test".toByteArray()) + lengthField(0x12, range.toByteArray()) + lengthField(0x1a, glyph)
        return lengthField(0x0a, stack)
    }

    private fun lengthField(
        tag: Int,
        bytes: ByteArray,
    ): ByteArray = byteArrayOf(tag.toByte()) + variableInt(bytes.size) + bytes

    private fun variableInt(value: Int): ByteArray {
        var rest = value
        val output = ByteArrayOutputStream()
        while (rest >= 128) {
            output.write((rest and 127) or 128)
            rest = rest ushr 7
        }
        output.write(rest)
        return output.toByteArray()
    }

    private companion object {
        const val VECTOR_STYLE = """
            {"version":8,"sources":{"map":{"type":"vector"}},"layers":[
              {"id":"points","type":"circle","source":"map","source-layer":"points",
               "paint":{"circle-radius":30,"circle-color":"#ff0000"}}]}
        """
        const val GLYPH_STYLE = """
            {"version":8,"glyphs":"fonts/{fontstack}/{range}.pbf","sources":{"map":{"type":"vector"}},
             "layers":[{"id":"labels","type":"symbol","source":"map","source-layer":"points",
               "layout":{"text-field":["get","name"],"text-font":["Test"],"text-size":24,
                         "text-anchor":"center","text-allow-overlap":true},
               "paint":{"text-color":"#ff0000"}}]}
        """
    }
}
