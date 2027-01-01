package com.glancemap.glancemapcompanionapp.map.controls

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.gestures.PHONE_MAP_ZOOM_HOLD_START_MS
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapZoomHold
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapZoomButtonsMode
import com.glancemap.glancemapcompanionapp.map.worldwind.PhoneWorldWindTiltButton
import com.glancemap.glancemapcompanionapp.map.worldwind.PhoneWorldWindTiltControl
import kotlinx.coroutines.withTimeoutOrNull

private const val PHONE_MAP_ZOOM_REPEAT_INTERVAL_MS = 120L

/** See-through enough to keep the map visible, opaque enough to read over forest and snow. */
private const val PHONE_MAP_GLASS_ALPHA = 0.7f

private val PHONE_MAP_GLASS_BUTTON_SIZE = 40.dp

/**
 * The + / − pair, with the 3D button below it when [tilt] is given. They never change by themselves, only
 * while pressed. Hiding the zoom pair keeps the 3D button. Holding a button zooms smoothly through
 * [zoomHold] when a map applies it, and repeats whole steps otherwise.
 */
@Composable
internal fun PhoneMapZoomButtons(
    settings: PhoneMapSettings,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    tilt: PhoneWorldWindTiltControl? = null,
    zoomHold: PhoneMapZoomHold? = null,
) {
    val zoomVisible = settings.zoomButtonsMode != PhoneMapZoomButtonsMode.HIDE_BOTH
    if (zoomVisible) PhoneMapZoomPair(settings, onZoomIn, onZoomOut, zoomHold)
    if (tilt?.visible == true) {
        if (zoomVisible) Spacer(Modifier.height(8.dp))
        PhoneWorldWindTiltButton(tilt)
    }
}

@Composable
private fun PhoneMapZoomPair(
    settings: PhoneMapSettings,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    zoomHold: PhoneMapZoomHold?,
) {
    val mode = settings.zoomButtonsMode
    if (mode != PhoneMapZoomButtonsMode.HIDE_PLUS) {
        PhoneMapZoomButton(
            onZoom = onZoomIn,
            imageVector = Icons.Filled.Add,
            contentDescription = stringResource(R.string.map_zoom_in_content_description),
            hold = zoomHold?.let { PhoneMapZoomButtonHold(it, direction = 1) },
        )
    }
    // Extra room between + and − so the pair is harder to mis-tap.
    if (mode == PhoneMapZoomButtonsMode.BOTH) Spacer(Modifier.height(8.dp))
    if (mode != PhoneMapZoomButtonsMode.HIDE_MINUS) {
        PhoneMapZoomButton(
            onZoom = onZoomOut,
            imageVector = Icons.Filled.Remove,
            contentDescription = stringResource(R.string.map_zoom_out_content_description),
            hold = zoomHold?.let { PhoneMapZoomButtonHold(it, direction = -1) },
        )
    }
}

/** The hold a zoom button drives, and which way it zooms. */
internal data class PhoneMapZoomButtonHold(
    val zoomHold: PhoneMapZoomHold,
    val direction: Int,
)

@Composable
internal fun PhoneMapZoomButton(
    onZoom: () -> Unit,
    imageVector: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    hold: PhoneMapZoomButtonHold? = null,
) {
    var pressed by remember { mutableStateOf(false) }
    val interactions = remember { MutableInteractionSource() }
    Box(
        modifier =
            modifier
                .phoneMapTouchArea(PHONE_MAP_GLASS_BUTTON_SIZE, PHONE_MAP_ZOOM_TOUCH_SIZE)
                .repeatZoomOnLongPress(onZoom, hold)
                .reportPressed { pressed = it }
                .clickable(interactions, indication = null, role = Role.Button, onClick = onZoom)
                .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier.phoneMapGlassDisc(pressed).indication(interactions, LocalIndication.current),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = imageVector,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** A steady see-through circle over the map that turns solid while it is held. */
@Composable
internal fun Modifier.phoneMapGlassButton(): Modifier {
    var pressed by remember { mutableStateOf(false) }
    return reportPressed { pressed = it }.phoneMapGlassDisc(pressed)
}

@Composable
private fun Modifier.phoneMapGlassDisc(pressed: Boolean): Modifier {
    val alpha = if (pressed) 1f else PHONE_MAP_GLASS_ALPHA
    return size(PHONE_MAP_GLASS_BUTTON_SIZE)
        .clip(CircleShape)
        .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = alpha))
}

/** Reports press and release without consuming, so taps and the long-press repeat still work. */
@Composable
private fun Modifier.reportPressed(onPressedChange: (Boolean) -> Unit): Modifier {
    val currentOnPressedChange by rememberUpdatedState(onPressedChange)
    return pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            currentOnPressedChange(true)
            try {
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                } while (event.changes.any { it.pressed })
            } finally {
                currentOnPressedChange(false)
            }
        }
    }
}

@Suppress("CyclomaticComplexMethod", "LoopWithTooManyJumpStatements") // Keeps the existing branch order unchanged.
@Composable
private fun Modifier.repeatZoomOnLongPress(
    onZoom: () -> Unit,
    hold: PhoneMapZoomButtonHold?,
): Modifier {
    val currentOnZoom by rememberUpdatedState(onZoom)
    val currentHold by rememberUpdatedState(hold)
    val longPressTimeoutMillis =
        LocalViewConfiguration.current.longPressTimeoutMillis.coerceAtMost(PHONE_MAP_ZOOM_HOLD_START_MS)
    return pointerInput(longPressTimeoutMillis) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var remainingMillis = longPressTimeoutMillis
            var lastEventUptimeMillis = down.uptimeMillis
            var repeatStarted = false
            var repeatStartUptimeMillis = 0L
            while (remainingMillis > 0 && !repeatStarted) {
                val event = withTimeoutOrNull(remainingMillis) { awaitPointerEvent(PointerEventPass.Initial) }
                if (event == null) {
                    repeatStarted = true
                    repeatStartUptimeMillis = down.uptimeMillis + longPressTimeoutMillis
                } else {
                    val change = event.changes.firstOrNull { it.id == down.id }
                    if (change == null || !change.pressed) break
                    remainingMillis -= (change.uptimeMillis - lastEventUptimeMillis).coerceAtLeast(0)
                    lastEventUptimeMillis = change.uptimeMillis
                    repeatStarted = remainingMillis <= 0
                    if (repeatStarted) {
                        repeatStartUptimeMillis = maxOf(down.uptimeMillis + longPressTimeoutMillis, change.uptimeMillis)
                    }
                }
            }
            val smoothHold = currentHold?.takeIf { it.zoomHold.hasRenderer }
            if (repeatStarted && smoothHold != null) {
                holdZoomUntilRelease(down.id, smoothHold)
            } else if (repeatStarted) {
                currentOnZoom()
                var nextRepeatUptimeMillis = repeatStartUptimeMillis + PHONE_MAP_ZOOM_REPEAT_INTERVAL_MS
                var lastObservedUptimeMillis = repeatStartUptimeMillis
                while (true) {
                    val waitMillis = (nextRepeatUptimeMillis - lastObservedUptimeMillis).coerceAtLeast(0)
                    val event = withTimeoutOrNull(waitMillis) { awaitPointerEvent(PointerEventPass.Initial) }
                    if (event == null) {
                        currentOnZoom()
                        lastObservedUptimeMillis = nextRepeatUptimeMillis
                        nextRepeatUptimeMillis += PHONE_MAP_ZOOM_REPEAT_INTERVAL_MS
                    } else {
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null) break
                        while (nextRepeatUptimeMillis <= change.uptimeMillis) {
                            currentOnZoom()
                            nextRepeatUptimeMillis += PHONE_MAP_ZOOM_REPEAT_INTERVAL_MS
                        }
                        lastObservedUptimeMillis = maxOf(lastObservedUptimeMillis, change.uptimeMillis)
                        change.consume()
                        if (!change.pressed) break
                    }
                }
            }
        }
    }
}

/** Zooms every frame through [hold] until the finger lifts or the gesture is cancelled. */
private suspend fun AwaitPointerEventScope.holdZoomUntilRelease(
    pointerId: PointerId,
    hold: PhoneMapZoomButtonHold,
) {
    hold.zoomHold.start(hold.direction)
    try {
        do {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == pointerId }
            // Consumed so the release is not also a tap.
            change?.consume()
        } while (change?.pressed == true)
    } finally {
        hold.zoomHold.stop()
    }
}
