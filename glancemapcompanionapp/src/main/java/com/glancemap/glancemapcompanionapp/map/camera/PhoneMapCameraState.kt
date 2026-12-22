package com.glancemap.glancemapcompanionapp.map.camera

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot

/** Offline browsing and the north lock keep the mode's bearing, including delayed comparison camera updates. */
internal fun PhoneMapCameraSnapshot.forMapMode(mode: PhoneMapMode): PhoneMapCameraSnapshot =
    if (mode.holdsBearing) {
        copy(bearingDegrees = mode.manualBearingDegrees ?: 0f)
    } else {
        this
    }

internal enum class PhoneMapCameraRenderer {
    BASE,
    COMPARISON,
}

/** Only direct camera inputs can take authority; copying a camera never takes it. */
internal data class PhoneMapCameraState(
    val camera: PhoneMapCameraSnapshot,
    val publisher: PhoneMapCameraRenderer = PhoneMapCameraRenderer.BASE,
) {
    fun beginInput(renderer: PhoneMapCameraRenderer): PhoneMapCameraState = copy(publisher = renderer)

    fun update(
        renderer: PhoneMapCameraRenderer,
        camera: PhoneMapCameraSnapshot,
        comparisonActive: Boolean,
    ): PhoneMapCameraState {
        val canPublish = if (comparisonActive) renderer == publisher else renderer == PhoneMapCameraRenderer.BASE
        return if (canPublish) copy(camera = camera, publisher = renderer) else this
    }

    fun cameraForSynchronization(
        renderer: PhoneMapCameraRenderer,
    ): PhoneMapCameraSnapshot? = camera.takeIf { renderer != publisher }
}

internal val PhoneMapCameraSnapshot.center: PhoneMapCoordinate get() = PhoneMapCoordinate(latitude, longitude)

/**
 * The camera, for taps and other events and for the small parts that draw it. The map moves it on every frame of a
 * pan, zoom or turn, so a screen that composes with the camera itself is built again for each of them.
 */
@Composable
internal fun rememberPhoneMapCameraReader(state: State<PhoneMapCameraState>): () -> PhoneMapCameraSnapshot {
    val camera = remember(state) { { state.value.camera } }
    return camera
}

/** Which map leads the camera; composes only when that changes. */
@Composable
internal fun rememberPhoneMapCameraPublisher(state: State<PhoneMapCameraState>): PhoneMapCameraRenderer {
    val publisher by remember(state) { derivedStateOf { state.value.publisher } }
    return publisher
}
