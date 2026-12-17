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

    private fun renderTile(
        metadata: Map<String, String>,
        target: LatLng,
        zoom: Double,
    ) {
        val context = composeRule.activity
        val directory =
            java.nio.file.Files
                .createTempDirectory(context.cacheDir.toPath(), "mbtiles-render")
                .toFile()
        val file = File(directory, "test.mbtiles")
        writeTestMbtiles(file, metadata, listOf(MbtilesTestTile(0, 0, 0, testTileImage())))
        val style = mbtilesRasterStyle(file)
        val view = AtomicReference<MapView>()
        val redPixel = AtomicBoolean(false)
        val styleFile = File(directory, "style.json").apply { writeText(style) }
        val styleUri = "file://" + styleFile.toURI().toASCIIString().removePrefix("file:")
        showMap(styleUri, CameraUpdateFactory.newLatLngZoom(target, zoom), view, redPixel)
        try {
            composeRule.waitUntil(30_000) { redPixel.get() }
            assertTrue("The local tile should be visible", redPixel.get())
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
                                map.moveCamera(camera)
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
}
