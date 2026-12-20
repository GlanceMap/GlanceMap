package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** How long a whole flyover can take, in seconds, whatever the length of the route. */
internal val ACTIVITY_PLAYBACK_LENGTHS_SECONDS = listOf(15, 30)

private const val DEFAULT_LENGTH_SECONDS = 15
private const val NANOS_PER_SECOND = 1_000_000_000.0

/** Progress from 0 to 1 at one moment. Null [sinceNanos] means it stands still. */
internal data class ActivityPlaybackClockState(
    val progress: Double = 0.0,
    val sinceNanos: Long? = null,
    val lengthSeconds: Int = DEFAULT_LENGTH_SECONDS,
)

/**
 * The flyover's time. Maps ask for [progressAt] on every frame, so their camera moves smoothly between the ticks
 * that update [shownProgress] for the panel. [isPlaying] is what the user chose; the clock runs only between
 * [start] and [hold], so the app going to the background or 3D still loading does not skip part of the route.
 */
@Stable
internal class ActivityPlaybackClock(
    private val nowNanos: () -> Long = System::nanoTime,
) {
    /** Changes only when something about the run changes, never because time passes. */
    var state by mutableStateOf(ActivityPlaybackClockState())
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var shownProgress by mutableDoubleStateOf(0.0)
        private set

    val isRunning: Boolean get() = state.sinceNanos != null

    fun now(): Long = nowNanos()

    fun progressAt(nanos: Long): Double {
        val since = state.sinceNanos ?: return state.progress
        val flown = (nanos - since).coerceAtLeast(0L) / (state.lengthSeconds * NANOS_PER_SECOND)
        return (state.progress + flown).coerceAtMost(1.0)
    }

    /** From the start again once the end was reached. */
    fun play() {
        if (progressAt(now()) >= 1.0) moveTo(0.0)
        isPlaying = true
    }

    fun pause() {
        isPlaying = false
        hold()
    }

    fun start() {
        if (isPlaying) state = state.copy(progress = progressAt(now()), sinceNanos = now())
    }

    fun hold() {
        moveTo(progressAt(now()), running = false)
    }

    fun seek(progress: Double) = moveTo(progress.coerceIn(0.0, 1.0))

    /** Keeps the place on the route; only the speed from here on changes. A length no longer offered is 15 s. */
    fun setLength(seconds: Int) {
        moveTo(progressAt(now()))
        val offered = seconds.takeIf { it in ACTIVITY_PLAYBACK_LENGTHS_SECONDS } ?: DEFAULT_LENGTH_SECONDS
        state = state.copy(lengthSeconds = offered)
    }

    /** Brings the panel up to date, and stops at the end. */
    fun tick() {
        shownProgress = progressAt(now())
        if (shownProgress >= 1.0) pause()
    }

    private fun moveTo(
        progress: Double,
        running: Boolean = isRunning,
    ) {
        state = state.copy(progress = progress, sinceNanos = if (running) now() else null)
        shownProgress = progress
    }
}
