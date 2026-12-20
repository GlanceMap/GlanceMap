package com.glancemap.glancemapcompanionapp.map.offline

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
import org.maplibre.android.camera.CameraUpdate
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

@RunWith(AndroidJUnit4::class)
class MbtilesMapLibreRenderingTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun rendersLocalRasterTile() {
        renderTile(mapOf("format" to "png", "minzoom" to "0", "maxzoom" to "0"), LatLng(0.0, 0.0), zoom = 0.0)
    }

    /** The file gives neither bounds nor zooms, and the camera is past its highest level. */
    @Test
    fun enlargesTheHighestLevelWithoutBoundsOrZooms() {
        renderTile(mapOf("format" to "png"), LatLng(10.0, 10.0), zoom = 6.0)
    }

    /** The bundled OpenMapTiles style, read from the app's assets, draws water in light blue. */
    @Test
    fun rendersVectorTileWithTheBundledOpenMapTilesStyle() {
        val layers = testVectorLayersJson("water", "landcover", "landuse", "transportation", "place")
        renderTile(
            metadata = mapOf("format" to "pbf", "json" to layers, "minzoom" to "0", "maxzoom" to "0"),
            target = LatLng(0.0, 0.0),
            zoom = 0.5,
            tile = testVectorTile("water"),
            style = { file ->
                val template =
                    composeRule.activity.assets
                        .open("mbtiles-vector/style.json")
                        .bufferedReader()
                        .use { it.readText() }
                mbtilesOpenMapTilesStyle(file, template)
            },
            expected = { color ->
                Color.blue(color) > 230 && Color.red(color) in 170..215 && Color.green(color) in 195..235
            },
        )
    }

    /** Layers of another scheme are drawn as neutral areas over the plain background. */
    @Test
    fun rendersVectorTileOfAnotherSchemeWithThePlainStyle() {
        renderTile(
            metadata = mapOf("format" to "pbf", "json" to testVectorLayersJson("areas"), "maxzoom" to "0"),
            target = LatLng(0.0, 0.0),
            zoom = 0.5,
            tile = testVectorTile("areas"),
            style = { file -> mbtilesPlainVectorStyle(file, listOf("areas")) },
            expected = { color -> Color.red(color) in 215..236 && Color.blue(color) in 200..224 },
        )
    }

    private fun renderTile(
        metadata: Map<String, String>,
        target: LatLng,
        zoom: Double,
        tile: ByteArray = testTileImage(),
        style: (File) -> String = { mbtilesRasterStyle(it) },
        expected: (Int) -> Boolean = { color -> Color.red(color) > 200 && Color.green(color) < 60 },
    ) {
        val context = composeRule.activity
        val directory =
            java.nio.file.Files
                .createTempDirectory(context.cacheDir.toPath(), "mbtiles-render")
                .toFile()
        val file = File(directory, "test.mbtiles")
        writeTestMbtiles(file, metadata, listOf(MbtilesTestTile(0, 0, 0, tile)))
        val view = AtomicReference<MapView>()
        val expectedPixel = AtomicBoolean(false)
        val styleFile = File(directory, "style.json").apply { writeText(style(file)) }
        val styleUri = "file://" + styleFile.toURI().toASCIIString().removePrefix("file:")
        showMap(styleUri, CameraUpdateFactory.newLatLngZoom(target, zoom), view, expectedPixel, expected)
        try {
            composeRule.waitUntil(30_000) { expectedPixel.get() }
            assertTrue("The local tile should be visible", expectedPixel.get())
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
        camera: CameraUpdate,
        view: AtomicReference<MapView>,
        expectedPixel: AtomicBoolean,
        expected: (Int) -> Boolean,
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
                                        expectedPixel.set(hasColorNearCenter(bitmap, expected))
                                        snapshotPending.set(false)
                                    }
                                }
                            }
                            map.setStyle(Style.Builder().fromUri(style)) {
                                map.moveCamera(camera)
                            }
                        }
                    }
                },
            )
        }
    }

    private fun hasColorNearCenter(
        bitmap: Bitmap,
        expected: (Int) -> Boolean,
    ): Boolean {
        val centerX = bitmap.width / 2
        val centerY = bitmap.height / 2
        for (y in (centerY - 40).coerceAtLeast(0) until (centerY + 40).coerceAtMost(bitmap.height)) {
            for (x in (centerX - 40).coerceAtLeast(0) until (centerX + 40).coerceAtMost(bitmap.width)) {
                if (expected(bitmap.getPixel(x, y))) return true
            }
        }
        return false
    }
}
