package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.trailcore.geo.GeoPoint
import kotlinx.coroutines.flow.collectLatest

/** The map as it was before playback, to go back to. */
internal data class ActivityPlaybackSavedView(
    val is3d: Boolean,
    val camera: PhoneMapCameraSnapshot,
    val tiltDegrees: Double,
    val mapMode: PhoneMapMode,
)

/** What playback needs from the map screen, which sets it while it is shown. */
internal interface ActivityPlaybackView {
    val is3d: Boolean

    /** False when the base map cannot be drawn in 3D. */
    val supports3d: Boolean

    /** False when the offline map shown has nothing along [timeline]'s track, so 3D there would stay empty. */
    fun covers(timeline: ActivityPlaybackTimeline): Boolean = true

    /** Shows the online map instead of an offline map that does not cover the track. */
    fun useOnlineMap() = Unit

    fun save(): ActivityPlaybackSavedView

    fun show(
        in3d: Boolean,
        center: GeoPoint?,
        rangeMeters: Double,
    )

    fun restore(saved: ActivityPlaybackSavedView)

    /** Live location stops moving the map, as after a drag. */
    fun detachFromLocation()
}

internal data class ActivityPlaybackRun(
    val routeId: String,
    val timeline: ActivityPlaybackTimeline,
)

/** One moment of playback for a map to draw. */
internal data class ActivityPlaybackFrame(
    val timeline: ActivityPlaybackTimeline,
    /** Null across a recording gap: no marker, and the camera waits. */
    val position: ActivityPlaybackPosition?,
    val flight: ActivityPlaybackFlight,
    val isFollowing: Boolean,
    val seconds: Double,
)

/**
 * One activity's playback on the map. The panel starts and stops it; the map that is shown [drive]s its own marker
 * and camera every frame. Nothing the map screen reads changes while playback moves, so it is not recomposed.
 */
@Stable
internal class ActivityPlaybackController(
    val clock: ActivityPlaybackClock = ActivityPlaybackClock(),
) {
    var run by mutableStateOf<ActivityPlaybackRun?>(null)
        private set
    var isFollowing by mutableStateOf(true)
        private set
    var view by mutableStateOf<ActivityPlaybackView?>(null)

    /** False while the route is hidden on the map; playback then goes on without a marker. */
    var isRouteOnMap by mutableStateOf(true)

    /** The flyover waits for 3D to draw its first view. */
    var isLoading3d by mutableStateOf(false)
        private set

    /** The offline map shown does not cover the track, so 3D waits for the user to pick another map. */
    var isOutsideMap by mutableStateOf(false)
        private set

    /** 3D was tried and could not start on this phone or map. */
    var has3dFailed by mutableStateOf(false)
        private set

    /** The 3D camera to go back to; the 3D view clears it. */
    var restoring3d by mutableStateOf<ActivityPlaybackSavedView?>(null)
    private var saved: ActivityPlaybackSavedView? = null

    /** True while playback moves the camera, whose place is then not worth reporting every frame. */
    val isFlying: Boolean get() = run != null && isRouteOnMap && isFollowing && clock.isPlaying

    /**
     * The first play of a route opens 3D where the map has it; later plays keep the view the user chose and bring the
     * camera back to the marker.
     */
    fun play(
        routeId: String,
        timeline: ActivityPlaybackTimeline,
    ) {
        run?.takeIf { it.routeId != routeId }?.let { close(it.routeId) }
        val isOpening = run == null
        if (isOpening) clock.seek(0.0)
        run = ActivityPlaybackRun(routeId, timeline)
        if (isOpening) {
            restoring3d = null
            saved = view?.save()
        }
        if (isOpening || !isFollowing) follow()
        if (isOpening && view?.supports3d == true) show(in3d = true)
        clock.play()
    }

    /** A new pace, stop or departure changes the timeline of the open route but not the place in it. */
    fun update(
        routeId: String,
        timeline: ActivityPlaybackTimeline,
    ) {
        if (run?.routeId == routeId) run = ActivityPlaybackRun(routeId, timeline)
    }

    fun show(in3d: Boolean) {
        val shown = view ?: return
        val timeline = run?.timeline
        isOutsideMap = in3d && timeline != null && !shown.covers(timeline)
        if (isOutsideMap) return
        isLoading3d = in3d && !shown.is3d
        if (in3d != shown.is3d) {
            val frame = frameAt(clock.now(), 0.0)
            shown.show(in3d, frame?.position?.location, frame?.flight?.rangeMeters ?: 0.0)
        }
    }

    /** Opens the online map; 3D follows once it is shown, through [onMapChanged]. */
    fun useOnlineMap() {
        view?.useOnlineMap()
    }

    /** A map that covers the track replaces one that did not: 3D opens there. */
    fun onMapChanged() {
        val shown = view ?: return
        if (isOutsideMap && run?.timeline?.let(shown::covers) == true) {
            isOutsideMap = false
            if (shown.supports3d) show(in3d = true)
        }
    }

    fun on3dReady(failed: Boolean = false) {
        isLoading3d = false
        if (!failed || run == null) return
        has3dFailed = true
        show(in3d = false)
    }

    fun follow() {
        isFollowing = true
        view?.detachFromLocation()
    }

    /** Dragging the map, the location button or a search result: the user looks elsewhere, so the flyover waits. */
    fun stopFollowing() {
        isFollowing = false
        clock.pause()
    }

    /** Closing one route's playback leaves another route's, opened in the same frame, alone. */
    fun close(routeId: String) {
        if (run?.routeId != routeId) return
        clock.pause()
        run = null
        isFollowing = true
        isLoading3d = false
        has3dFailed = false
        isOutsideMap = false
        saved?.let { previous ->
            if (previous.is3d && view?.is3d == true) restoring3d = previous
            view?.restore(previous)
        }
        saved = null
    }

    fun frameAt(
        nanos: Long,
        seconds: Double,
    ): ActivityPlaybackFrame? {
        val timeline = run?.timeline?.takeIf { isRouteOnMap } ?: return null
        return ActivityPlaybackFrame(
            timeline = timeline,
            position = timeline.positionAt((clock.progressAt(nanos) * timeline.durationMillis).toLong()),
            flight = activityPlaybackFlight(timeline.totalDistanceMeters, clock.state.lengthSeconds),
            isFollowing = isFollowing,
            seconds = seconds,
        )
    }
}

private data class PlaybackChange(
    val run: ActivityPlaybackRun?,
    val clock: ActivityPlaybackClockState,
    val isFollowing: Boolean,
    val isRouteOnMap: Boolean,
)

/**
 * Calls [onFrame] on every frame while playback moves, or while [onFrame] asks for another one, and once for any
 * other change, such as a seek. It gets null when there is nothing to show. Standing still costs no frames.
 */
internal suspend fun ActivityPlaybackController.drive(onFrame: (ActivityPlaybackFrame?) -> Boolean) {
    var last = clock.now()
    snapshotFlow { PlaybackChange(run, clock.state, isFollowing, isRouteOnMap) }.collectLatest {
        // Drawn at once: a slider drag could otherwise replace each change before its frame came.
        var wantsMore = true
        while (wantsMore) {
            val now = clock.now()
            wantsMore = onFrame(frameAt(now, (now - last) / 1e9)) || clock.isRunning
            last = now
            if (wantsMore) withFrameNanos { }
        }
    }
}
