package com.glancemap.glancemapcompanionapp.map.offline

import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.runtime.remember
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.hike.ActivityPlaybackController
import com.glancemap.glancemapcompanionapp.hike.ActivityPlaybackPosition
import com.glancemap.glancemapcompanionapp.hike.ActivityPlaybackTimeline
import com.glancemap.glancemapcompanionapp.map.compass.PhoneCompassSensorSource
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapFollowMode
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapSurfaceState
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapsforgeCallbacks
import com.glancemap.glancemapcompanionapp.map.playback.PhoneMapPlaybackInput
import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import java.io.File
import java.nio.file.Files
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.abs

/** The flyover on a real MBTiles map: its marker, the camera that follows it, and where the camera is reported. */
@RunWith(AndroidJUnit4::class)
class MbtilesPlaybackTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    /** Runs east along one parallel, from [WEST] to [EAST]. */
    private object EastTimeline : ActivityPlaybackTimeline {
        override val durationMillis = 1_000L
        override val start: Instant? = null
        override val isEstimated = true
        override val totalDistanceMeters = 100_000.0

        override fun positionAt(elapsedMillis: Long): ActivityPlaybackPosition {
            val part = elapsedMillis / durationMillis.toDouble()
            return ActivityPlaybackPosition(GeoPoint(LATITUDE, WEST + (EAST - WEST) * part), totalDistanceMeters * part)
        }

        override fun locationAt(distanceMeters: Double) = GeoPoint(LATITUDE, WEST)
    }

    private val controller = ActivityPlaybackController()
    private val reported = CopyOnWriteArrayList<PhoneMapCameraSnapshot>()

    @Test
    fun markerShowsTheCameraFollowsAndAPauseReportsIt() {
        val directory = Files.createTempDirectory(composeRule.activity.cacheDir.toPath(), "mbtiles-playback").toFile()
        val file = File(directory, "test.mbtiles")
        writeTestMbtiles(file, mapOf("format" to "png"), listOf(MbtilesTestTile(0, 0, 0, testTileImage())))
        try {
            composeRule.setContent {
                val compass = remember { PhoneCompassSensorSource(composeRule.activity) }
                PhoneMapOfflineRenderer(presentation(PhoneOfflineMap(file)), compass)
            }
            val map = awaitMap()

            onUi { controller.play("a", EastTimeline) }
            composeRule.waitUntil(TIMEOUT_MILLIS) { map.isCenteredOn(WEST) && map.showsMarkerAt(WEST) }

            onUi { controller.clock.seek(0.5) }
            composeRule.waitUntil(TIMEOUT_MILLIS) { map.isCenteredOn(MIDDLE) && map.showsMarkerAt(MIDDLE) }
            assertTrue("A flying camera is not reported", reported.none { abs(it.longitude - MIDDLE) < TOLERANCE })

            onUi { controller.clock.pause() }
            composeRule.waitUntil(TIMEOUT_MILLIS) { reported.any { abs(it.longitude - MIDDLE) < TOLERANCE } }

            onUi {
                controller.stopFollowing()
                controller.clock.seek(0.6)
            }
            composeRule.waitUntil(TIMEOUT_MILLIS) { map.showsMarkerAt(WEST + (EAST - WEST) * 0.6) }
            onUi { assertEquals(MIDDLE, map.cameraPosition.target?.longitude ?: 0.0, TOLERANCE) }

            onUi { controller.close("a") }
            composeRule.waitUntil(TIMEOUT_MILLIS) { !map.showsMarkerAt(WEST + (EAST - WEST) * 0.6) }
        } finally {
            directory.deleteRecursively()
        }
    }

    private fun presentation(map: PhoneOfflineMap) =
        PhoneMapOfflineRendererPresentation(
            state =
                PhoneOfflineMapSurfaceState(
                    map = map,
                    themeConfig = PhoneOfflineThemeCatalog.defaultConfig,
                    initialCamera = PhoneMapCameraSnapshot(0.0, 0.0, 8.0),
                    gpxOverlays = emptyList(),
                    pois = emptyList(),
                    mapMode = PhoneMapMode(follow = PhoneMapFollowMode.FREE),
                    cameraCommand = null,
                    playback = PhoneMapPlaybackInput(controller, true, movesCamera = true, reportsEveryFrame = false),
                ),
            callbacks =
                PhoneOfflineMapsforgeCallbacks(
                    onCameraChanged = reported::add,
                    onLiveMapPositionChanged = {},
                    onViewportChanged = {},
                    onPoiSelected = {},
                    onMapTap = {},
                    onMapLongPress = {},
                    onTwoFingerTap = { _, _ -> },
                    onUserPan = {},
                    onUserRotation = {},
                    onCameraCommandHandled = {},
                    onMapError = {},
                    onLocationFollowUnavailable = {},
                ),
            zoomHold = null,
            visible = true,
            role = PhoneOfflineMapRendererRole.BASE,
        )

    private fun awaitMap(): MapLibreMap {
        var map: MapLibreMap? = null
        composeRule.waitUntil(TIMEOUT_MILLIS) {
            onUi {
                composeRule.activity.window.decorView
                    .findMapView()
                    ?.getMapAsync { map = it }
            }
            map != null
        }
        return requireNotNull(map)
    }

    private fun View.findMapView(): MapView? =
        when (this) {
            is MapView -> this
            is ViewGroup -> (0 until childCount).firstNotNullOfOrNull { getChildAt(it).findMapView() }
            else -> null
        }

    private fun MapLibreMap.isCenteredOn(longitude: Double): Boolean {
        var centered = false
        onUi { centered = abs((cameraPosition.target?.longitude ?: 0.0) - longitude) < TOLERANCE }
        return centered
    }

    private fun MapLibreMap.showsMarkerAt(longitude: Double): Boolean {
        var shown = false
        onUi {
            val point = projection.toScreenLocation(LatLng(LATITUDE, longitude))
            shown = queryRenderedFeatures(point, "companion-activity-playback").isNotEmpty()
        }
        return shown
    }

    private fun onUi(action: () -> Unit) = composeRule.runOnUiThread(action)

    private companion object {
        const val LATITUDE = 20.0
        const val WEST = 10.0
        const val EAST = 11.0
        const val MIDDLE = 10.5
        const val TOLERANCE = 0.01
        const val TIMEOUT_MILLIS = 30_000L
    }
}
