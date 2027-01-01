package com.glancemap.glancemapcompanionapp.map.compass

import org.maplibre.android.location.CompassListener
import java.util.concurrent.CopyOnWriteArraySet

/** MapLibre's compass listeners. Each heading they get makes MapLibre turn its marker and redraw the whole map. */
internal class PhoneMapCompassListeners {
    private val listeners = CopyOnWriteArraySet<CompassListener>()
    private val headingTurns = PhoneMapHeadingTurns()

    /** While paused the listeners get nothing. */
    var paused = false
        private set

    /** Pauses or resumes; on resuming the listeners get [state] at once. */
    fun pause(
        paused: Boolean,
        state: PhoneCompassState,
    ) {
        if (this.paused == paused) return
        this.paused = paused
        headingTurns.reset()
        notify(state)
    }

    fun add(listener: CompassListener) {
        listeners += listener
        // A new listener has drawn nothing yet.
        headingTurns.reset()
    }

    fun remove(listener: CompassListener) {
        listeners -= listener
    }

    fun notify(state: PhoneCompassState) {
        if (paused) return
        val turnedHeading = headingTurns.next(state.headingDegrees?.takeIf { state.isRenderable })
        listeners.forEach { listener ->
            listener.onCompassAccuracyChange(state.accuracy)
            turnedHeading?.let(listener::onCompassChanged)
        }
    }
}
