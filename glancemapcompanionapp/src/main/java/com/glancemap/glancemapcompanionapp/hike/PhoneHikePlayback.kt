package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.runtime.Composable

/** The profile graph's side of an open playback: its cursor is the marker, and moving the cursor seeks. */
internal interface PhoneHikeGraphPlayback {
    /** The marker's planned time on the graph; read while the graph draws, as playback moves. */
    val cursorSeconds: Double

    fun seek(plannedSeconds: Double)
}

/** What playback puts on the Activity panel, from the one that owns it. */
internal class PhoneHikePlayback(
    /** At the left of the start strip, opposite Find best start; alone on that row while no departure is set. */
    val play: @Composable () -> Unit = {},
    /** Under the profile, while playback is open: where and when the marker is. */
    val panel: @Composable () -> Unit = {},
    /** Under the start strip, while playback is open: length, 3D and Close, with any note that needs the user. */
    val controls: @Composable () -> Unit = {},
    /** Null while playback is closed: the graph then inspects planned times as before. */
    val graph: PhoneHikeGraphPlayback? = null,
)

/**
 * The graph follows the playback clock, and the graph moves the clock. Both are the same clock, so a frame never
 * overwrites a cursor being dragged: dragging seeks, and the cursor is drawn where the seek put playback.
 */
internal fun ActivityPlaybackController.graphPlayback(run: ActivityPlaybackRun): PhoneHikeGraphPlayback =
    object : PhoneHikeGraphPlayback {
        override val cursorSeconds: Double
            get() = run.timeline.plannedSecondsAt((clock.shownProgress * run.timeline.durationMillis).toLong())

        override fun seek(plannedSeconds: Double) {
            val duration = run.timeline.durationMillis
            val elapsed = run.timeline.elapsedAtPlannedSeconds(plannedSeconds)
            if (duration > 0) clock.seek(elapsed.toDouble() / duration)
            // Seeking shows the marker where it went, also after the map was dragged away from it.
            if (!isFollowing) follow()
        }
    }

/** The graph as it is drawn: at the playback marker while playback is open, else unchanged. */
internal fun PhoneHikeGraphInputs.withPlaybackCursor(): PhoneHikeGraphInputs {
    val cursor = playback?.cursorSeconds ?: return this
    return copy(selectedSeconds = cursor)
}
