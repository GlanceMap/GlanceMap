package com.glancemap.glancemapcompanionapp.map.worldwind

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.controls.phoneMapGlassButton
import com.glancemap.glancemapcompanionapp.map.offline.bundle.fraction
import com.glancemap.glancemapcompanionapp.map.terrain.phoneTerrain3dIcon

/** The watch's presets, in degrees from straight down. Gestures can tilt further, to the maximum. */
private val PHONE_WORLDWIND_TILT_PRESETS = listOf(0.0, 60.0, 80.0)

/** A preset this close to the current tilt would look like the tap did nothing, so it is skipped. */
private const val PHONE_WORLDWIND_TILT_PRESET_MIN_STEP = 10.0

/** The next steeper preset, as on the watch, then back to straight down. */
internal fun phoneWorldWindNextTiltPreset(tilt: Double): Double =
    PHONE_WORLDWIND_TILT_PRESETS.firstOrNull { it >= tilt + PHONE_WORLDWIND_TILT_PRESET_MIN_STEP }
        ?: PHONE_WORLDWIND_TILT_PRESETS.first()

/** Links the 3D button in the map controls to the 3D surface, which owns the camera and loading state. */
@Stable
internal class PhoneWorldWindTiltControl {
    /** False when no 3D surface is shown or it could not start. */
    var visible by mutableStateOf(false)

    /** Null until the 3D surface can tilt; the button then only shows loading. */
    var onCycle: (() -> Unit)? by mutableStateOf(null)

    /** True only until the view first has everything it asked for, not for each later batch of tiles. */
    var loading by mutableStateOf(true)
        private set

    var loadedFraction by mutableFloatStateOf(0f)
        private set

    fun startLoading() {
        loading = true
        loadedFraction = 0f
    }

    /** A new batch can lower the fraction, but the ring never moves back. */
    fun updateLoading(fraction: Float) {
        loadedFraction = maxOf(loadedFraction, fraction)
    }

    fun finishLoading() {
        loading = false
    }
}

/**
 * The 3D button below the zoom pair. It shares their look and tilts to the next preset when tapped. A ring
 * shows the first load only: following every later batch made the button flash while panning.
 */
@Composable
internal fun PhoneWorldWindTiltButton(
    control: PhoneWorldWindTiltControl,
    modifier: Modifier = Modifier,
) {
    if (!control.visible) return
    val onCycle = control.onCycle
    val label = stringResource(R.string.phone_worldwind_viewing_angle)
    val status =
        if (control.loading) {
            stringResource(R.string.phone_worldwind_loading_percent, (control.loadedFraction * 100).toInt())
        } else {
            stringResource(R.string.phone_worldwind_loaded)
        }
    Box(
        modifier =
            modifier
                .phoneMapGlassButton()
                .clickable(
                    enabled = onCycle != null,
                    onClick = { onCycle?.invoke() },
                    role = Role.Button,
                ).semantics {
                    contentDescription = label
                    stateDescription = status
                    if (control.loading) progressBarRangeInfo = ProgressBarRangeInfo(control.loadedFraction, 0f..1f)
                },
        contentAlignment = Alignment.Center,
    ) {
        if (control.loading) TiltButtonLoadingRing(control.loadedFraction)
        Icon(
            imageVector = phoneTerrain3dIcon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun TiltButtonLoadingRing(fraction: Float) {
    val shown by animateFloatAsState(fraction, label = "terrainProgress")
    val colors = MaterialTheme.colorScheme
    CircularProgressIndicator(
        progress = { shown },
        modifier = Modifier.size(36.dp).clearAndSetSemantics {},
        color = colors.primary,
        strokeWidth = 2.5.dp,
        trackColor = colors.onSecondaryContainer.copy(alpha = 0.15f),
    )
}
