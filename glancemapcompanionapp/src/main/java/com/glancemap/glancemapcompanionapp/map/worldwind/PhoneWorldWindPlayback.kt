package com.glancemap.glancemapcompanionapp.map.worldwind

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import com.glancemap.glancemapcompanionapp.hike.ActivityPlaybackController
import com.glancemap.glancemapcompanionapp.hike.ActivityPlaybackFrame
import com.glancemap.glancemapcompanionapp.hike.ActivityPlaybackRig
import com.glancemap.glancemapcompanionapp.hike.activityPlaybackEase
import com.glancemap.glancemapcompanionapp.hike.activityPlaybackHeading
import com.glancemap.glancemapcompanionapp.hike.drive
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarkerKind
import com.glancemap.glancemapcompanionapp.map.poi.createPhoneMapPointSelectionMarkerBitmap
import com.glancemap.trailcore.geo.GeoPoint
import earth.worldwind.WorldWind
import earth.worldwind.geom.AltitudeMode
import earth.worldwind.geom.Angle.Companion.degrees
import earth.worldwind.geom.LookAt
import earth.worldwind.geom.Position
import earth.worldwind.layer.RenderableLayer
import earth.worldwind.render.image.ImageSource
import earth.worldwind.shape.Placemark
import earth.worldwind.shape.PlacemarkAttributes
import kotlinx.coroutines.delay

/** A flyover looks along the route, so a 3D view turned flatter than this is tilted when it begins. */
private const val MINIMUM_FLYOVER_TILT_DEGREES = 30.0

/** After the first picture, sharper tiles may come during the flight; waiting for all of them could take minutes. */
private const val FIRST_TILES_LIMIT_MILLIS = 5_000L
private const val LOADED_SETTLE_MILLIS = 1_000L

/** The camera's height follows the relief this slowly, so it does not shake over every bump passed at speed. */
private const val GROUND_SMOOTHING_SECONDS = 1.0

/** Whether the 3D view can fly: its surface, how far loading is, and whether it failed. */
internal data class PhoneWorldWindPlaybackReadiness(
    val viewportReady: Boolean,
    val firstFrame: Boolean,
    val loaded: Boolean,
    val failed: Boolean,
)

/** Activity playback in 3D: the marker, the camera behind it, and the view to go back to afterwards. */
@Composable
internal fun PhoneWorldWindPlaybackEffect(
    window: PhoneWorldWindWindow?,
    playback: ActivityPlaybackController?,
    readiness: PhoneWorldWindPlaybackReadiness,
) {
    if (playback == null) return
    LaunchedEffect(playback, readiness.failed) { if (readiness.failed) playback.on3dReady(failed = true) }
    if (readiness.firstFrame) {
        LaunchedEffect(playback, readiness.loaded) {
            if (readiness.loaded) {
                // Loading has pauses between its first batches.
                delay(LOADED_SETTLE_MILLIS)
                playback.on3dReady()
            }
        }
        LaunchedEffect(playback) {
            delay(FIRST_TILES_LIMIT_MILLIS)
            playback.on3dReady()
        }
    }
    if (window == null || !readiness.viewportReady) return
    DisposableEffect(window, playback) {
        val flyover = PhoneWorldWindFlyover(window, playback)
        window.flyover = flyover
        window.engine.layers.addLayer(flyover.layer)
        onDispose {
            window.flyover = null
            window.engine.layers.removeLayer(flyover.layer)
        }
    }
    LaunchedEffect(window, playback) { window.flyover?.let { flyover -> playback.drive(flyover::onFrame) } }
    LaunchedEffect(window, playback) {
        snapshotFlow { playback.run != null }.collect { isOpen ->
            if (isOpen && window.preferredTilt < MINIMUM_FLYOVER_TILT_DEGREES) {
                window.preferredTilt = PHONE_WORLDWIND_DEFAULT_TILT_DEGREES
            }
        }
    }
    LaunchedEffect(window, playback) {
        snapshotFlow { playback.restoring3d }.collect { earlier ->
            if (earlier != null) {
                phoneWorldWindSetCamera(window, earlier.camera, earlier.tiltDegrees)
                window.publishCamera()
                playback.restoring3d = null
            }
        }
    }
}

/**
 * Flies the 3D camera. It places the camera without reporting it, as each report recomposes the map screen, and
 * reports once when the flight pauses.
 */
internal class PhoneWorldWindFlyover(
    private val window: PhoneWorldWindWindow,
    private val playback: ActivityPlaybackController,
) {
    val layer = RenderableLayer("Activity playback")
    private val marker =
        phoneWorldWindPlaybackMarker(
            ImageSource.fromBitmap(
                createPhoneMapPointSelectionMarkerBitmap(PhoneMapPointSelectionMarkerKind.HIKE_INSPECTION),
            ),
        )
    private val lookAt = LookAt()
    private var rig: ActivityPlaybackRig? = null
    private var ground = 0.0

    /** The camera as this flyover last left it, to notice a pinch, a zoom button or another change. */
    private val flown = LookAt()

    /** True while the camera is this flyover's, so the view reports neither its place nor the ground below it. */
    var isMoving = false
        private set

    /** Returns true while the camera still has to settle after playback itself stopped. */
    fun onFrame(frame: ActivityPlaybackFrame?): Boolean {
        val location = frame?.position?.location
        showMarker(location)
        val follows = frame != null && frame.isFollowing
        if (!follows) rig = null
        val wantsMore = follows && location != null && fly(frame, location)
        val isFlying = follows && (wantsMore || playback.isFlying)
        if (isMoving && !isFlying && frame != null) {
            isMoving = false
            window.publishCamera()
        }
        isMoving = isFlying
        WorldWind.requestRedraw()
        return wantsMore
    }

    private fun showMarker(location: GeoPoint?) {
        if (location == null) {
            layer.clearRenderables()
            return
        }
        marker.position = Position.fromDegrees(location.latitude, location.longitude, 0.0)
        if (layer.count == 0) layer.addRenderable(marker)
    }

    /** A touched map belongs to the fingers; the zoom and tilt they leave are kept for the rest of the flyover. */
    private fun fly(
        frame: ActivityPlaybackFrame,
        location: GeoPoint,
    ): Boolean {
        if (window.isTouched) return true
        val current = window.currentLookAt
        val wasChanged = rig != null && !current.isSameView(flown)
        val flying = rig?.takeUnless { wasChanged } ?: startRig(current)
        if (wasChanged) flying.chooseRange(current.range, frame.flight)
        val heading =
            activityPlaybackHeading(frame.timeline, frame.position?.distanceMeters ?: 0.0, frame.flight.lookAheadMeters)
        val pose = flying.update(location, heading, frame.flight, frame.seconds)
        lookAt.copy(current)
        lookAt.altitudeMode = AltitudeMode.CLAMP_TO_GROUND
        lookAt.position.latitude = pose.center.latitude.degrees
        lookAt.position.longitude = pose.center.longitude.degrees
        lookAt.heading = pose.headingDegrees.degrees
        lookAt.range = pose.rangeMeters
        ground = activityPlaybackEase(ground, window.groundElevation(lookAt), frame.seconds, GROUND_SMOOTHING_SECONDS)
        window.flyCamera(lookAt, ground)
        flown.copy(window.currentLookAt)
        return !pose.isSettled
    }

    /** Starts from the camera as it is, so taking over from a drag or an opened view glides. */
    private fun startRig(current: LookAt): ActivityPlaybackRig {
        ground = window.groundElevation(current)
        val center = GeoPoint(current.position.latitude.inDegrees, current.position.longitude.inDegrees)
        return ActivityPlaybackRig(center, current.heading.inDegrees, current.range).also { rig = it }
    }
}

/**
 * The flyover marker on the ground. WorldWind draws shapes from the farthest to the nearest, and measures a GPX
 * track by its nearest point; the camera flies behind the marker over the played track, so that track was drawn after
 * the marker and covered it. Always on top, the marker is drawn after every track.
 */
internal fun phoneWorldWindPlaybackMarker(image: ImageSource): Placemark =
    Placemark(
        Position(),
        PlacemarkAttributes.createWithImage(image).apply { isDepthTest = false },
    ).apply {
        altitudeMode = AltitudeMode.CLAMP_TO_GROUND
        isAlwaysOnTop = true
    }

private fun LookAt.isSameView(other: LookAt): Boolean {
    val isSamePlace =
        position.latitude == other.position.latitude && position.longitude == other.position.longitude
    return isSamePlace && range == other.range && heading == other.heading
}

/** The terrain height under a camera target. */
internal fun PhoneWorldWindWindow.groundElevation(at: LookAt): Double {
    val target = at.position
    return engine.globe.getElevation(target.latitude, target.longitude)
}
