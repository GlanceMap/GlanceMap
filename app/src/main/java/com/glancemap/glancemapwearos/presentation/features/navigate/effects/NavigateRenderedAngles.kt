package com.glancemap.glancemapwearos.presentation.features.navigate.effects

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import com.glancemap.glancemapwearos.presentation.features.navigate.NavMode
import com.glancemap.glancemapwearos.presentation.features.navigate.shouldPublishRenderedCompassUiState

/**
 * The heading and the map rotation as drawn. [headingDeg] and [mapRotationDeg] change at most every 40 ms and may be
 * read while composing. [northRotationDeg] follows every frame of a turn: read it in a draw or layer block only.
 */
internal class NavigateRenderedAngles(
    initialHeadingDeg: Float,
) {
    var headingDeg by mutableFloatStateOf(initialHeadingDeg)
        private set
    var mapRotationDeg by mutableFloatStateOf(0f)
        private set
    private var frameHeadingDeg by mutableFloatStateOf(initialHeadingDeg)
    private var frameMapRotationDeg by mutableFloatStateOf(0f)
    private var lastPublishedAtElapsedMs = Long.MIN_VALUE

    fun onFrame(
        headingDeg: Float,
        mapRotationDeg: Float,
        nowElapsedMs: Long,
        force: Boolean,
    ) {
        frameHeadingDeg = headingDeg
        frameMapRotationDeg = mapRotationDeg
        if (!shouldPublishRenderedCompassUiState(nowElapsedMs, lastPublishedAtElapsedMs, force)) return
        lastPublishedAtElapsedMs = nowElapsedMs
        this.headingDeg = headingDeg
        this.mapRotationDeg = mapRotationDeg
    }

    /** Clockwise degrees from the top of the screen to north. With the map north-up it shows where north lies. */
    fun northRotationDeg(navMode: NavMode): Float =
        if (navMode == NavMode.NORTH_UP_FOLLOW) {
            -frameHeadingDeg
        } else {
            frameMapRotationDeg
        }
}
