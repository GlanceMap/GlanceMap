package com.glancemap.glancemapcompanionapp.map.mapsforge

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.viewinterop.AndroidView
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapMarkerAnchor
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mapsforge.core.model.LatLong
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Rotation
import org.mapsforge.core.util.MercatorProjection
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import java.util.concurrent.atomic.AtomicReference

/** A browsed offline map stays in place on screen at every step of a panel drag. */
@RunWith(AndroidJUnit4::class)
class PhoneOfflineKeepInPlaceTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun placesKeepTheirScreenPointWhileThePanelMoves() {
        val showMap = mutableStateOf(true)
        val mapView = AtomicReference<PhoneOfflineMapsforgeMapView>()
        AndroidGraphicFactory.createInstance(composeRule.activity.application)
        composeRule.setContent {
            if (showMap.value) {
                AndroidView(
                    factory = { context ->
                        PhoneOfflineMapsforgeMapView(context, transparentBackground = false) {}.also(mapView::set)
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitUntil(10_000) { (mapView.get()?.height ?: 0) > PANEL_PX }
        try {
            composeRule.runOnIdle {
                val view = mapView.get()
                view.model.mapViewPosition.setZoom(14.0, false)
                view.setCenter(LatLong(46.0, 7.0))
                PhoneMapMarkerAnchor.entries.forEach { anchor ->
                    listOf(0f, 35f, 180f).forEach { degrees -> view.dragPanel(anchor, degrees) }
                }
            }
        } finally {
            composeRule.runOnIdle { showMap.value = false }
            composeRule.waitForIdle()
            composeRule.runOnUiThread { mapView.get()?.destroyAll() }
        }
    }

    private fun PhoneOfflineMapsforgeMapView.dragPanel(
        anchor: PhoneMapMarkerAnchor,
        degrees: Float,
    ) {
        applyOfflineMapMarkerAnchor(anchor)
        turn(degrees)
        val shown = mapPixelUnderAPlaceOnScreen()
        // Back and forth, as a small error at each step would add up.
        repeat(10) {
            ((0..PANEL_PX step 37) + (PANEL_PX downTo 0 step 53) + 0).forEach { covered ->
                val previous = phoneViewCentre()
                visibleBottomInsetPx = covered
                applyOfflineMapMarkerAnchor(anchor)
                turn(degrees)
                keepMapInPlace(previous)
                val now = mapPixelUnderAPlaceOnScreen()
                assertEquals("across, $anchor at $degrees, panel $covered", shown.x, now.x, 0.5)
                assertEquals("down, $anchor at $degrees, panel $covered", shown.y, now.y, 0.5)
            }
        }
    }

    /** Worked out from the camera, because Mapsforge's own projection only knows the last frame it has drawn. */
    private fun PhoneOfflineMapsforgeMapView.mapPixelUnderAPlaceOnScreen(): Point {
        val view = phoneViewCentre()
        val place = Point(width / 3.0, height / 4.0)
        val unturned = phoneMapsforgeMapPointFromScreen(place, view.pivot, mapRotation.degrees.toDouble())
        val position = model.mapViewPosition
        val centre =
            MercatorProjection.getPixelWithScaleFactor(
                position.center,
                position.scaleFactor,
                model.displayModel.tileSize,
            )
        return Point(centre.x + unturned.x - view.centre.x, centre.y + unturned.y - view.centre.y)
    }

    private fun PhoneOfflineMapsforgeMapView.turn(degrees: Float) {
        val pivot = phoneMapRotationPivot()
        rotate(if (degrees == 0f) Rotation.NULL_ROTATION else Rotation(degrees, pivot.x.toFloat(), pivot.y.toFloat()))
    }

    private companion object {
        const val PANEL_PX = 800
    }
}
