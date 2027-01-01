package com.glancemap.glancemapcompanionapp.map.mapsforge

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.viewinterop.AndroidView
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.defaultPhoneMapCamera
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxOverlay
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteSegment
import com.glancemap.glancemapcompanionapp.map.layers.PhoneMapLayerMutationCoordinator
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapDistanceMeasurement
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeCatalog
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoi
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiIconSize
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarker
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarkerKind
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.poi.PoiType
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.android.view.MapView
import org.mapsforge.map.layer.overlay.Marker
import org.mapsforge.map.layer.overlay.Polyline
import java.io.File
import java.util.Collections
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

@RunWith(AndroidJUnit4::class)
class PhoneOfflineOverlayUpdateTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var mapView: MapView
    private lateinit var overlays: PhoneOfflineMapsforgeOverlayLayers
    private val showMap = mutableStateOf(true)
    private val track =
        PhoneMapGpxOverlay(
            "fixture",
            "fixture.gpx",
            listOf(PhoneMapRouteSegment(listOf(GeoPoint(51.0, 0.0), GeoPoint(51.1, 0.1)))),
        )
    private val state =
        PhoneOfflineMapSurfaceState(
            map = PhoneOfflineMap(File("fixture.map"), contentRevision = "fixture"),
            themeConfig = PhoneOfflineThemeCatalog.defaultConfig,
            initialCamera = defaultPhoneMapCamera,
            gpxOverlays = listOf(track),
            pois = listOf(PhoneMapPoi("poi", "fixture", GeoPoint(51.0, 0.0), PoiType.WATER, null, null)),
            mapMode = PhoneMapMode(),
            cameraCommand = null,
        )

    @After
    fun releaseMap() {
        if (::mapView.isInitialized) {
            composeRule.runOnIdle { showMap.value = false }
            composeRule.waitForIdle()
        }
    }

    @Test
    fun locationAndMeasurementUpdatesReuseGpxPaintAndPoiMarkers() {
        setContent()
        composeRule.runOnIdle {
            overlays.update(state)
            val line =
                mapView.layerManager.layers
                    .filterIsInstance<PhoneOfflineTrackLine>()
                    .single()
            val paint = line.paintStroke
            val marker =
                mapView.layerManager.layers
                    .filterIsInstance<Marker>()
                    .single()
            (1..30).forEach { index ->
                overlays.update(state.copy(location = PhoneMapLocation(51.0, 0.0, 10f, index.toLong())))
            }
            overlays.update(
                state.copy(
                    distanceMeasurement =
                        PhoneMapDistanceMeasurement(PhoneMapCoordinate(51.0, 0.0), PhoneMapCoordinate(51.2, 0.2)),
                ),
            )
            assertSame(paint, line.paintStroke)
            assertSame(
                marker,
                mapView.layerManager.layers
                    .filterIsInstance<Marker>()
                    .single(),
            )
            val measurementLines =
                mapView.layerManager.layers
                    .filterIsInstance<Polyline>()
            val density = mapView.resources.displayMetrics.density
            assertEquals(listOf(4f * density, 2f * density), measurementLines.map { it.paintStroke.strokeWidth })
            assertEquals(measurementLines.first().latLongs, measurementLines.last().latLongs)

            val updatedWidth = state.gpxSettings.trackWidth + 2f
            overlays.update(state.copy(gpxSettings = state.gpxSettings.copy(trackWidth = updatedWidth)))
            assertNotSame(paint, line.paintStroke)
            assertEquals(updatedWidth, line.paintStroke.strokeWidth, 0f)
            assertEquals(
                1,
                mapView.layerManager.layers
                    .filterIsInstance<PhoneOfflineTrackLine>()
                    .size,
            )
        }
    }

    @Test
    fun queuedGpxChangesSurviveLaterLocationUpdatesDuringAGesture() {
        setContent()
        val changed = state.copy(gpxOverlays = listOf(track.copy(segments = track.segments + track.segments)))
        composeRule.runOnIdle {
            overlays.update(state)
            PhoneMapLayerMutationCoordinator.setGestureActive(mapView, true)
            overlays.update(changed)
            overlays.update(changed.copy(location = PhoneMapLocation(51.0, 0.0, 10f, 1L)))
            assertEquals(
                1,
                mapView.layerManager.layers
                    .filterIsInstance<PhoneOfflineTrackLine>()
                    .size,
            )
            PhoneMapLayerMutationCoordinator.setGestureActive(mapView, false)
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            mapView.layerManager.layers
                .filterIsInstance<PhoneOfflineTrackLine>()
                .size == 2
        }
    }

    @Test
    fun revertingToAppliedStateReplacesAQueuedChangeAndOwnershipClearRemovesOverlays() {
        setContent()
        val flushed = AtomicBoolean()
        composeRule.runOnIdle {
            overlays.update(state)
            PhoneMapLayerMutationCoordinator.setGestureActive(mapView, true)
            overlays.update(state.copy(gpxOverlays = emptyList(), pois = emptyList()))
            overlays.update(state)
            PhoneMapLayerMutationCoordinator.mutateLayers(mapView) { flushed.set(true) }
            PhoneMapLayerMutationCoordinator.setGestureActive(mapView, false)
        }
        composeRule.waitUntil(timeoutMillis = 5_000) { flushed.get() }
        composeRule.runOnIdle {
            assertEquals(
                1,
                mapView.layerManager.layers
                    .filterIsInstance<PhoneOfflineTrackLine>()
                    .size,
            )
            assertEquals(
                1,
                mapView.layerManager.layers
                    .filterIsInstance<Marker>()
                    .size,
            )
            overlays.update(state.copy(gpxOverlays = emptyList(), pois = emptyList()))
            assertEquals(
                0,
                mapView.layerManager.layers
                    .filterIsInstance<PhoneOfflineTrackLine>()
                    .size,
            )
            assertEquals(
                0,
                mapView.layerManager.layers
                    .filterIsInstance<Marker>()
                    .size,
            )
        }
    }

    @Test
    fun removingAndReaddingPoisKeepsSharedCachedBitmapUsable() {
        setContent()
        composeRule.runOnIdle {
            val first = state.pois.single()
            val second = first.copy(id = "second")
            overlays.update(state.copy(pois = listOf(first, second)))
            val bitmap =
                mapView.layerManager.layers
                    .filterIsInstance<Marker>()
                    .first()
                    .bitmap

            overlays.update(state.copy(pois = listOf(second)))
            assertFalse(bitmap.isDestroyed)
            assertTrue(bitmap.width > 0)

            overlays.update(state.copy(pois = emptyList()))
            assertFalse(bitmap.isDestroyed)
            overlays.update(state.copy(pois = listOf(first)))
            assertSame(
                bitmap,
                mapView.layerManager.layers
                    .filterIsInstance<Marker>()
                    .single()
                    .bitmap,
            )
            assertTrue(bitmap.width > 0)
            overlays.dispose()
            assertTrue(bitmap.isDestroyed)
        }
    }

    @Test
    fun theMapNeverDrawsHalfOfAPlaceUpdate() {
        setContent()
        val places =
            (1..60).map { index ->
                state.pois.single().copy(id = "place-$index", location = GeoPoint(51.0 + index * 0.001, 0.0))
            }
        composeRule.runOnIdle {
            overlays.update(state)
            val layers = mapView.layerManager.layers
            val drawnMarkers = Collections.synchronizedSet(mutableSetOf<Int>())
            val drawing = AtomicBoolean(true)
            // Mapsforge holds the lock like this for every frame; an update takes it once, not once per marker.
            val frames =
                thread {
                    while (drawing.get()) {
                        synchronized(layers) {
                            drawnMarkers += layers.layers.count { it is Marker }
                            Thread.sleep(5)
                        }
                    }
                }
            try {
                overlays.update(state.copy(pois = places))
                overlays.update(state)
            } finally {
                drawing.set(false)
                frames.join()
            }
            assertTrue("drawn with $drawnMarkers markers", setOf(1, places.size).containsAll(drawnMarkers))
        }
    }

    @Test
    fun poiAppearanceChangeReleasesStaleBitmapsAndKeepsCurrentOnes() {
        setContent()
        composeRule.runOnIdle {
            overlays.update(state)
            val original = poiMarkerBitmap()
            val small = state.copy(poiSettings = state.poiSettings.copy(iconSize = PhoneMapPoiIconSize.SMALL))
            overlays.update(small)
            val current = poiMarkerBitmap()
            assertNotSame(original, current)
            assertTrue(original.isDestroyed)
            assertFalse(current.isDestroyed)
            assertTrue(current.width > 0)
        }
    }

    @Test
    fun disposeReleasesSelectionBitmapsAndIgnoresLaterUpdates() {
        setContent()
        composeRule.runOnIdle {
            val selection =
                PhoneMapPointSelectionMarker(PhoneMapPointSelectionMarkerKind.POINT_A, PhoneMapCoordinate(51.0, 0.0))
            overlays.update(state.copy(pois = emptyList(), pointSelectionMarkers = listOf(selection)))
            val bitmap =
                mapView.layerManager.layers
                    .filterIsInstance<PhoneOfflineScreenMarker>()
                    .single()
                    .bitmap
            overlays.dispose()
            assertTrue(bitmap.isDestroyed)

            overlays.update(state)
            assertTrue(mapView.layerManager.layers.none { it is PhoneOfflineScreenMarker || it is Marker || it is Polyline })
        }
    }

    private fun poiMarkerBitmap() =
        mapView.layerManager.layers
            .filterIsInstance<Marker>()
            .single()
            .bitmap

    private fun setContent() {
        composeRule.runOnUiThread { AndroidGraphicFactory.createInstance(composeRule.activity.application) }
        composeRule.setContent {
            if (showMap.value) {
                AndroidView(
                    factory = { context ->
                        MapView(context).also { view ->
                            mapView = view
                            overlays = PhoneOfflineMapsforgeOverlayLayers(view, baseLayer = { null }, onPoiSelected = {})
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    onRelease = { view ->
                        overlays.dispose()
                        view.destroyAll()
                    },
                )
            }
        }
        composeRule.waitForIdle()
    }
}
