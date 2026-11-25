package com.glancemap.glancemapcompanionapp.map

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/** Straight down, a gentle slope and the steepest allowed tilt, in degrees from straight down. */
private val PHONE_WORLDWIND_TILT_PRESETS = listOf(0.0, 35.0, PHONE_WORLDWIND_MAX_TILT_DEGREES)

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

    /** 1 once nothing is left to load. */
    var loadedFraction by mutableFloatStateOf(0f)
}

/**
 * The 3D button below the zoom pair. It shares their size, colours and fade, tilts to the next preset when
 * tapped, and shows a ring while terrain loads. It does not fade while loading, so the ring stays readable.
 */
@Composable
@Suppress("FunctionNaming") // Compose UI functions use uppercase names.
internal fun PhoneWorldWindTiltButton(
    control: PhoneWorldWindTiltControl,
    modifier: Modifier = Modifier,
    fade: PhoneMapZoomButtonFade = PhoneMapZoomButtonFade(),
) {
    if (!control.visible) return
    val onCycle = control.onCycle
    val loaded = control.loadedFraction >= 1f
    val faded = fade.faded && loaded
    val fadeAmount by animateFloatAsState(
        targetValue = if (faded) 1f else 0f,
        animationSpec = tween(if (faded) PHONE_MAP_ZOOM_FADE_OUT_MS else PHONE_MAP_ZOOM_FADE_IN_MS),
        label = "tiltButtonFade",
    )
    val label = stringResource(R.string.phone_worldwind_viewing_angle)
    val status =
        if (loaded) {
            stringResource(R.string.phone_worldwind_loaded)
        } else {
            stringResource(R.string.phone_worldwind_loading_percent, (control.loadedFraction * 100).toInt())
        }
    Box(
        modifier =
            modifier
                .size(40.dp)
                .reportPressed(fade.onPressedChange)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 1f - fadeAmount))
                .clickable(
                    enabled = onCycle != null,
                    onClick = { onCycle?.invoke() },
                    role = Role.Button,
                    interactionSource = null,
                    indication = if (faded) null else ripple(),
                ).semantics {
                    contentDescription = label
                    stateDescription = status
                    if (!loaded) progressBarRangeInfo = ProgressBarRangeInfo(control.loadedFraction, 0f..1f)
                },
        contentAlignment = Alignment.Center,
    ) {
        if (!loaded) tiltButtonLoadingRing(control.loadedFraction)
        tiltButtonLabel(fadeAmount)
    }
}

@Composable
private fun tiltButtonLoadingRing(fraction: Float) {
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

/** Solid in the button, white with a soft dark edge once faded, like the zoom symbols. */
@Composable
private fun tiltButtonLabel(fadeAmount: Float) {
    if (fadeAmount < 1f) {
        tiltButtonText(MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 1f - fadeAmount))
    }
    if (fadeAmount > 0f) {
        val edge = with(LocalDensity.current) { 3.dp.toPx() }
        Box(Modifier.graphicsLayer { alpha = fadeAmount }, contentAlignment = Alignment.Center) {
            tiltButtonText(Color.Black.copy(alpha = 0.35f), Stroke(width = edge, join = StrokeJoin.Round))
            tiltButtonText(Color.White)
        }
    }
}

@Composable
private fun tiltButtonText(
    color: Color,
    outline: Stroke? = null,
) {
    Text(
        text = "3D",
        modifier = Modifier.clearAndSetSemantics {},
        color = color,
        fontWeight = FontWeight.Bold,
        style = MaterialTheme.typography.labelLarge.copy(drawStyle = outline),
    )
}
