package com.glancemap.glancemapcompanionapp.map.maplibre

import android.graphics.PointF
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.viewinterop.AndroidView
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapMarkerAnchor
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import java.util.concurrent.atomic.AtomicReference

/** The location stays in the middle of the visible map when a panel under it opens or closes. */
@RunWith(AndroidJUnit4::class)
class PhoneMapLibreVisibleAreaCameraTest {
    @get:Rule val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun aPanelChangeCentresTheFollowedLocationAtOnce() =
        withMap { map ->
            map.phoneMapFollowsLocation = true
            map.coverBottom(PANEL_PX)
            map.assertLocationCentred(coveredPx = PANEL_PX)

            map.coverBottom(0)
            map.assertLocationCentred(coveredPx = 0)
        }

    @Test
    fun aMoveRightAfterThePanelClosedKeepsTheNewCentre() =
        withMap { map ->
            map.coverBottom(PANEL_PX)
            map.turn(10.0)
            map.assertLocationCentred(coveredPx = PANEL_PX)

            map.coverBottom(0)
            map.turn(20.0)
            map.assertLocationCentred(coveredPx = 0)
        }

    @Test
    fun aZoomAfterAPanelOpenedWhileBrowsingKeepsWhatTheNewCentreShows() =
        withMap { map ->
            map.coverBottom(PANEL_PX)
            val centre = map.phoneMapPaddedCenterPx()
            val shown = map.projection.fromScreenLocation(centre)

            map.settleWaitingPadding()
            map.assertShownAt(shown, centre)

            val zoomed = CameraPosition.Builder(map.cameraPositionWithNewestPadding()).zoom(13.0).build()
            map.moveCamera(CameraUpdateFactory.newCameraPosition(zoomed))
            map.assertShownAt(shown, centre)
        }

    @Test
    fun aBrowsedMapStaysInPlaceAtEveryStepOfAPanelDrag() =
        withMap { map ->
            map.turn(35.0)
            val point = PointF(map.width / 3f, map.height / 4f)
            val shown = map.projection.fromScreenLocation(point)

            // Back and forth, as a small error at each step would add up.
            repeat(10) {
                ((0..PANEL_PX step 37) + (PANEL_PX downTo 0 step 53) + 0).forEach { covered ->
                    map.coverBottom(covered)
                    map.keepBrowsedMapInPlace()
                    map.assertShownAt(shown, point)
                }
            }
        }

    @Test
    fun aRunningSearchMoveIsNotCutShortByAPanel() =
        withMap { map ->
            map.animatePhoneMapCommand(7L, CameraUpdateFactory.newLatLng(LatLng(46.01, 7.01)))
            map.coverBottom(PANEL_PX)
            map.keepBrowsedMapInPlace()

            assertEquals(7L, map.phoneMapAnimatedCommandId)
        }

    private fun MapLibreMap.assertShownAt(
        place: LatLng,
        expected: PointF,
    ) {
        val point = projection.toScreenLocation(place)
        assertEquals("across", expected.x, point.x, 2f)
        assertEquals("down", expected.y, point.y, 2f)
    }

    private fun MapLibreMap.coverBottom(px: Int) {
        phoneMapVisibleBottomInsetPx = px
        applyPhoneMapMarkerAnchor(PhoneMapMarkerAnchor.CENTER)
    }

    private fun MapLibreMap.turn(bearing: Double) =
        moveCamera(
            CameraUpdateFactory.newCameraPosition(
                CameraPosition.Builder(cameraPositionWithNewestPadding()).bearing(bearing).build(),
            ),
        )

    private fun MapLibreMap.assertLocationCentred(coveredPx: Int) {
        val point = projection.toScreenLocation(LOCATION)
        assertEquals("centre across", width / 2f, point.x, 2f)
        assertEquals("centre of the visible height", (height - coveredPx) / 2f, point.y, 2f)
    }

    private fun withMap(check: (MapLibreMap) -> Unit) {
        val activity = composeRule.activity
        val visible = mutableStateOf(true)
        val readyMap = AtomicReference<MapLibreMap>()
        val viewRef = AtomicReference<MapView>()
        composeRule.runOnUiThread { MapLibre.getInstance(activity) }
        try {
            composeRule.setContent {
                if (visible.value) {
                    AndroidView(factory = { context ->
                        MapView(context).apply {
                            viewRef.set(this)
                            onCreate(Bundle())
                            onStart()
                            onResume()
                            getMapAsync { map ->
                                map.setStyle(Style.Builder().fromJson(EMPTY_STYLE)) { readyMap.set(map) }
                            }
                        }
                    })
                }
            }
            composeRule.waitUntil(10_000) { readyMap.get() != null && (viewRef.get()?.height ?: 0) > PANEL_PX }
            composeRule.runOnIdle {
                readyMap.get().moveCamera(CameraUpdateFactory.newLatLngZoom(LOCATION, 12.0))
                check(readyMap.get())
            }
        } finally {
            composeRule.runOnIdle { visible.value = false }
            composeRule.waitForIdle()
            composeRule.runOnUiThread {
                viewRef.get()?.apply {
                    onPause()
                    onStop()
                    onDestroy()
                }
            }
        }
    }

    private companion object {
        const val PANEL_PX = 400
        const val EMPTY_STYLE = "{\"version\":8,\"sources\":{},\"layers\":[]}"
        val LOCATION = LatLng(46.0, 7.0)
    }
}
