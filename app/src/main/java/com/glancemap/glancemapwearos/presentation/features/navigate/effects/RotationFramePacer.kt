package com.glancemap.glancemapwearos.presentation.features.navigate.effects

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Lets the rotation loop skip display frames while the map and marker stand still. The loop runs on every frame
 * while something turns; after [STILL_FRAMES_BEFORE_REST] still frames it waits for the next compass state, so a
 * turn starts on the same frame as before. The rest is never longer than [MAX_REST_MS], because the rules for
 * waking and for magnetic disturbance also depend on the time.
 */
internal class RotationFramePacer {
    private val compassStates = Channel<Unit>(Channel.CONFLATED)
    private var stillFrames = 0

    fun onCompassState() {
        compassStates.trySend(Unit)
    }

    fun onFrame() {
        stillFrames += 1
    }

    /** The current frame turned the map or the marker. */
    fun onTurned() {
        stillFrames = 0
    }

    /** Returns whether it rested, so the caller does not count the pause as one long frame. */
    suspend fun restWhileStill(): Boolean {
        // A state seen by the frames before this one is no reason to go on.
        if (stillFrames < STILL_FRAMES_BEFORE_REST) {
            compassStates.tryReceive()
            return false
        }
        withTimeoutOrNull(MAX_REST_MS) { compassStates.receive() }
        return true
    }

    companion object {
        const val STILL_FRAMES_BEFORE_REST = 12
        const val MAX_REST_MS = 50L
    }
}
