package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import kotlinx.coroutines.launch

/** Taps select a day, two fingers zoom, and one finger drags a night or, zoomed in, pans the profile. */
internal fun Modifier.tripProfileGestures(
    interaction: TripProfileInteraction,
    handleReach: Dp,
): Modifier =
    pointerInput(interaction) {
        detectTapGestures { tap -> interaction.tap(tap.x / size.width) }
    }.pointerInput(interaction) {
        detectProfilePinch { centroidX, zoom -> interaction.pinch(centroidX / size.width, zoom.toDouble()) }
    }.pointerInput(interaction) {
        detectHorizontalDragGestures(
            onDragStart = { start ->
                interaction.dragStart(start.x / size.width, handleReach.toPx() / size.width)
            },
            onDragEnd = interaction::dragEnd,
            onDragCancel = interaction::dragCancel,
            onHorizontalDrag = { change, amountPx ->
                if (interaction.dragBy(amountPx / size.width)) change.consume()
                if (interaction.drag != null) interaction.edge.track(change.position.x / size.width)
            },
        )
    }

/** Two fingers spreading or pinching on the profile; one finger is left to taps, night drags and panning. */
internal suspend fun PointerInputScope.detectProfilePinch(onZoom: (centroidX: Float, zoom: Float) -> Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        do {
            val event = awaitPointerEvent()
            if (event.changes.count { it.pressed } >= 2) {
                val zoom = event.calculateZoom()
                if (zoom != 1f) onZoom(event.calculateCentroid().x, zoom)
                event.changes.forEach { it.consume() }
            }
        } while (event.changes.any { it.pressed })
    }
}

/** A pinch is hard with a screen reader, which gets zooming in and out as actions on the graph instead. */
internal fun SemanticsPropertyReceiver.profileZoomActions(
    labels: ProfileZoomLabels,
    canZoomOut: Boolean,
    onZoom: (factor: Double) -> Unit,
) {
    val zoomIn =
        CustomAccessibilityAction(labels.zoomIn) {
            onZoom(PROFILE_ZOOM_STEP)
            true
        }
    val zoomOut =
        CustomAccessibilityAction(labels.zoomOut) {
            onZoom(1.0 / PROFILE_ZOOM_STEP)
            true
        }
    customActions = if (canZoomOut) listOf(zoomIn, zoomOut) else listOf(zoomIn)
}

internal class ProfileZoomLabels(
    val zoomIn: String,
    val zoomOut: String,
)

@Composable
internal fun profileZoomLabels(): ProfileZoomLabels {
    val zoomIn = stringResource(R.string.trip_tab_zoom_in)
    val zoomOut = stringResource(R.string.trip_tab_zoom_out)
    return ProfileZoomLabels(zoomIn, zoomOut)
}

private const val PROFILE_ZOOM_STEP = 2.0

/** The trip profile's fit button, shown only while zoomed; a tap animates back to the whole trip. */
@Composable
internal fun TripProfileFitButton(
    interaction: TripProfileInteraction,
    totalMeters: Double,
    modifier: Modifier = Modifier,
) {
    if (!interaction.window.isZoomed(totalMeters)) return
    val scope = rememberCoroutineScope()
    ProfileFitButton(modifier) {
        scope.launch {
            interaction.dragCancel()
            val from = interaction.window
            animate(0f, 1f, animationSpec = tween(PROFILE_FIT_MILLIS)) { fraction, _ ->
                interaction.window =
                    from.copy(
                        startMeters = from.startMeters * (1f - fraction),
                        lengthMeters = from.lengthMeters + (totalMeters - from.lengthMeters) * fraction,
                    )
            }
            interaction.window = TripProfileWindow.whole(totalMeters)
        }
    }
}

private const val PROFILE_FIT_MILLIS = 350

/**
 * The small "show it all" pill at a zoomed profile's bottom left, above the lowest altitude's label, so it covers
 * neither the part just zoomed into nor that number.
 */
@Composable
internal fun ProfileFitButton(
    modifier: Modifier = Modifier,
    onFit: () -> Unit,
) {
    FilledTonalIconButton(
        onClick = onFit,
        shape = RoundedCornerShape(percent = 50),
        modifier = modifier.padding(4.dp).size(width = 40.dp, height = 28.dp).testTag("profile-fit"),
    ) {
        Icon(Icons.Default.ZoomOutMap, stringResource(R.string.profile_zoom_fit), Modifier.size(18.dp))
    }
}
