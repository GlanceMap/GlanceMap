package com.glancemap.glancemapcompanionapp.map.offline

import androidx.compose.runtime.mutableStateOf
import com.glancemap.glancemapcompanionapp.hike.ActivityPlaybackController
import com.glancemap.glancemapcompanionapp.hike.ActivityPlaybackPosition
import com.glancemap.glancemapcompanionapp.hike.ActivityPlaybackTimeline
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapFollowMode
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.defaultPhoneMapCamera
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneOnlineGestureState
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneOnlineGestureType
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapSurfaceState
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapsforgeCallbacks
import com.glancemap.glancemapcompanionapp.map.playback.PhoneMapPlaybackInput
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant

class MbtilesGestureActionsTest {
    private object StillTimeline : ActivityPlaybackTimeline {
        override val durationMillis = 1_000L
        override val start: Instant? = null
        override val isEstimated = true
        override val totalDistanceMeters = 1_000.0

        override fun positionAt(elapsedMillis: Long): ActivityPlaybackPosition? = null

        override fun locationAt(distanceMeters: Double) = null
    }

    private val controller = ActivityPlaybackController()
    private val state =
        PhoneOfflineMapSurfaceState(
            map = PhoneOfflineMap(File("a.mbtiles")),
            themeConfig = PhoneOfflineThemeCatalog.defaultConfig,
            initialCamera = defaultPhoneMapCamera,
            gpxOverlays = emptyList(),
            pois = emptyList(),
            mapMode = PhoneMapMode(follow = PhoneMapFollowMode.FREE),
            cameraCommand = null,
            playback =
                PhoneMapPlaybackInput(controller, showsMarker = true, movesCamera = true, reportsEveryFrame = false),
        )
    private val actions =
        mbtilesGestureActions(state, mutableStateOf(PhoneOnlineGestureState()), callbacks = callbacks())

    @Test
    fun `a pinch zooms around a followed flyover and one finger still drags away`() {
        controller.play("a", StillTimeline)
        assertFalse(actions.shouldSuppressPan())

        actions.onGestureActiveChanged(PhoneOnlineGestureType.SCALE, true)
        assertTrue(actions.shouldSuppressPan())
        actions.onGestureActiveChanged(PhoneOnlineGestureType.SCALE, false)
        assertFalse(actions.shouldSuppressPan())

        controller.stopFollowing()
        actions.onGestureActiveChanged(PhoneOnlineGestureType.SCALE, true)
        assertFalse(actions.shouldSuppressPan())
    }

    @Test
    fun `without a flyover a pinch on a free map is reported as before`() {
        actions.onGestureActiveChanged(PhoneOnlineGestureType.SCALE, true)
        assertFalse(actions.shouldSuppressPan())
    }

    private fun callbacks() =
        PhoneOfflineMapsforgeCallbacks(
            onCameraChanged = {},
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
        )
}
