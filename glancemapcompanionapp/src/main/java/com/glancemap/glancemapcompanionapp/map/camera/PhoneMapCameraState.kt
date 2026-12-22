package com.glancemap.glancemapcompanionapp.map.camera

import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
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
