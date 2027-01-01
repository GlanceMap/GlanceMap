package com.glancemap.glancemapcompanionapp.map.compass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SnapshotMutationPolicy
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import kotlinx.coroutines.flow.StateFlow

/**
 * The compass as the map screen uses it. A sample arrives about 15 times a second and nearly always turns the
 * heading a little, so composing with the raw state rebuilt the whole map screen for each one. Each value here
 * changes only when what is drawn from it does; [arrowHeadingDegrees] is for the draw phase, which composes
 * nothing.
 */
@Stable
internal class PhoneMapCompassReadings(
    private val compass: State<PhoneCompassState>,
    private val mapMode: State<PhoneMapMode>,
    private val turnsMarker: State<Boolean>,
) {
    val renderable: Boolean by derivedStateOf { compass.value.isRenderable }

    /**
     * For the renderers, in the map's own composition. MapLibre turns its own marker from the sensor source, so an
     * online map only needs to know whether there is a heading: without [turnsMarker] the rotation is 0 or null.
     */
    val presentation: PhoneMapCompassPresentation by derivedStateOf(PresentationPolicy) {
        val turned = phoneMapCompassPresentation(mapMode.value, renderableHeading())
        if (turnsMarker.value) {
            turned
        } else {
            turned.copy(markerScreenRotationDegrees = turned.markerScreenRotationDegrees?.let { 0f })
        }
    }

    /** The heading for a map that only copies the other one's camera; null while no map needs it. */
    val markerHeadingDegrees: Float? by derivedStateOf(MarkerPolicy) {
        if (turnsMarker.value) renderableHeading() else null
    }

    /** Read this while drawing only: it changes with every sample. */
    fun arrowHeadingDegrees(): Float? = renderableHeading().takeUnless { mapMode.value.isOffline }

    private fun renderableHeading(): Float? = compass.value.run { headingDegrees.takeIf { isRenderable } }

    /**
     * The offline map already ignores a marker turn under [PHONE_MAP_BEARING_TOLERANCE_DEGREES]. The comparison is
     * with the value last kept, so a slow drift still shows. The map's bearing always counts.
     */
    private object PresentationPolicy : SnapshotMutationPolicy<PhoneMapCompassPresentation> {
        override fun equivalent(
            a: PhoneMapCompassPresentation,
            b: PhoneMapCompassPresentation,
        ): Boolean =
            a.mapBearingDegrees == b.mapBearingDegrees &&
                MarkerPolicy.equivalent(a.markerScreenRotationDegrees, b.markerScreenRotationDegrees)
    }

    private object MarkerPolicy : SnapshotMutationPolicy<Float?> {
        override fun equivalent(
            a: Float?,
            b: Float?,
        ): Boolean = if (a == null || b == null) a == b else !phoneMapBearingNeedsSync(a, b)
    }
}

/**
 * [PhoneMapCompassReadings] of [source]. While [mapCovered] they keep the last sample from before, so a map nobody
 * sees neither turns nor redraws; they catch up when it shows again. [turnsMarker] is for maps that turn the marker
 * themselves, which every map but the online ones does.
 */
@Composable
internal fun rememberPhoneMapCompassReadings(
    source: StateFlow<PhoneCompassState>,
    mapMode: PhoneMapMode,
    mapCovered: Boolean,
    turnsMarker: Boolean,
): PhoneMapCompassReadings {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val compass = remember(source) { mutableStateOf(source.value) }
    LaunchedEffect(source, lifecycle, mapCovered) {
        if (mapCovered) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { source.collect { compass.value = it } }
    }
    val currentMode = rememberUpdatedState(mapMode)
    val currentTurnsMarker = rememberUpdatedState(turnsMarker)
    return remember(compass) { PhoneMapCompassReadings(compass, currentMode, currentTurnsMarker) }
}

/** The compass state without its heading and sample time, for panels that show accuracy, source and calibration. */
@Composable
internal fun rememberPhoneCompassStatus(compass: State<PhoneCompassState>): PhoneCompassState {
    val status by remember(compass) { derivedStateOf { compass.value.withoutSample() } }
    return status
}

internal fun PhoneCompassState.withoutSample() = copy(headingDegrees = null, sampleElapsedRealtimeMillis = null)
