package com.glancemap.glancemapwearos.presentation.features.navigate.effects

import android.os.SystemClock
import com.glancemap.glancemapwearos.domain.sensors.CompassHeadingSample
import com.glancemap.glancemapwearos.presentation.features.navigate.NavigationRotationTarget

/** Replaces the live heading by the played back turn, and only then: every other target stays as resolved. */
internal class NavigateTurnFollower(
    private val clockOffsetNanos: () -> Long = { SystemClock.elapsedRealtimeNanos() - System.nanoTime() },
) {
    private val playback = TurnPlayback()
    private var turnClockOffsetNanos: Long? = null

    /** [turnSamples] is null while nothing turns. */
    fun follow(
        target: NavigationRotationTarget,
        liveHeadingDeg: Float,
        turnSamples: List<CompassHeadingSample>?,
        frameTimeNanos: Long,
    ): NavigationRotationTarget {
        // A wake release, a magnetic hold or a step cap makes the target differ from the plain live heading.
        if (turnSamples == null || target != NavigationRotationTarget(liveHeadingDeg)) {
            playback.reset()
            turnClockOffsetNanos = null
            return target
        }
        // Frame times leave out the time the watch slept, sensor times include it.
        val offsetNanos = turnClockOffsetNanos ?: clockOffsetNanos().also { turnClockOffsetNanos = it }
        val headingDeg = playback.headingAt(turnSamples, (frameTimeNanos + offsetNanos) / NANOS_PER_MS)
        return headingDeg?.let { NavigationRotationTarget(it, playsBackTurn = true) } ?: target
    }
}

private const val NANOS_PER_MS = 1_000_000.0
