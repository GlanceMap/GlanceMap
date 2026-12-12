package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.flow.collectLatest

/**
 * Keeps a drag going past the edge of a profile, as lists and timelines do: while the finger rests in the outer
 * [PROFILE_EDGE_ZONE] of the width, [onScroll] runs every frame with how far to go, in widths of the visible
 * window (negative goes back), faster the closer the finger is to the edge. Anywhere else it stops, so the
 * middle of the profile keeps its exact drag.
 */
@Stable
internal class ProfileEdgeAutoScroll {
    /** -1 to 1: the direction and strength of the push; 0 when the finger is away from both edges. */
    var speed by mutableFloatStateOf(0f)
        private set

    var onScroll: (windows: Double) -> Unit = {}

    /** The finger is at [fingerFraction] of the profile's width. */
    fun track(fingerFraction: Float) {
        speed = profileEdgeScrollSpeed(fingerFraction)
    }

    fun stop() {
        speed = 0f
    }

    /** Advances by [seconds] of time at the current speed. */
    fun step(seconds: Double) {
        if (speed != 0f) onScroll(speed * PROFILE_EDGE_WINDOWS_PER_SECOND * seconds)
    }
}

/** How hard a finger at [fraction] of the width pushes: 0 in the middle, up to ±1 at the very edges. */
internal fun profileEdgeScrollSpeed(
    fraction: Float,
    zone: Float = PROFILE_EDGE_ZONE,
): Float =
    when {
        fraction < zone -> -((zone - fraction) / zone).coerceAtMost(1f)
        fraction > 1f - zone -> ((fraction - (1f - zone)) / zone).coerceAtMost(1f)
        else -> 0f
    }

/** Runs [scroll] once per frame while it is pushing, and not at all otherwise. */
@Composable
internal fun ProfileEdgeAutoScrollEffect(scroll: ProfileEdgeAutoScroll) {
    LaunchedEffect(scroll) {
        snapshotFlow { scroll.speed != 0f }.collectLatest { pushing ->
            if (!pushing) return@collectLatest
            var last = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                scroll.step((now - last) / NANOS_PER_SECOND)
                last = now
            }
        }
    }
}

private const val PROFILE_EDGE_ZONE = 0.12f
private const val PROFILE_EDGE_WINDOWS_PER_SECOND = 0.8
private const val NANOS_PER_SECOND = 1_000_000_000.0
