package com.glancemap.glancemapcompanionapp.map

import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.hypot

private const val PHONE_MAP_ZOOM_REPEAT_INTERVAL_MS = 120L

/** Progressive fade: how long the buttons stay fully visible after the last map tap. */
internal const val PHONE_MAP_ZOOM_FADE_DELAY_MS = 3_000L
internal const val PHONE_MAP_ZOOM_FADE_OUT_MS = 1_000
internal const val PHONE_MAP_ZOOM_FADE_IN_MS = 150

/** A faded button never lights back up; a short white flash confirms each zoom step instead. */
private const val PHONE_MAP_ZOOM_BLINK_MS = 220
private const val PHONE_MAP_ZOOM_BLINK_ALPHA = 0.45f

internal enum class PhoneMapZoomGlyph { PLUS, MINUS }

/** Whether a zoom button shows its faded outline look, and who to tell while it is held. */
internal data class PhoneMapZoomButtonFade(
    val faded: Boolean = false,
    val onPressedChange: (Boolean) -> Unit = {},
)

/**
 * Counts taps anywhere on the map area. The scaffold observes touches without consuming them and
 * reports only taps, so faded zoom buttons come back on a tap but not when the user pans or pinches.
 */
@Stable
internal class PhoneMapTouchSignal {
    var touchCount by mutableIntStateOf(0)
        private set

    fun onTap() {
        touchCount++
    }
}

/**
 * Tells a tap from a pan or pinch: one finger, released within [maxDurationMillis] without
 * moving more than [touchSlopPx] from where it went down.
 */
internal class PhoneMapTapTracker(
    private val touchSlopPx: Float,
    private val maxDurationMillis: Long,
) {
    private var downX = 0f
    private var downY = 0f
    private var downUptimeMillis = 0L
    private var candidate = false

    fun onDown(
        x: Float,
        y: Float,
        uptimeMillis: Long,
        pointerCount: Int,
    ) {
        if (pointerCount == 1) {
            downX = x
            downY = y
            downUptimeMillis = uptimeMillis
            candidate = true
        } else {
            candidate = false
        }
    }

    fun onMove(
        x: Float,
        y: Float,
    ) {
        if (candidate && hypot(x - downX, y - downY) > touchSlopPx) candidate = false
    }

    /** True when the gesture that just ended was a tap. */
    fun onUp(uptimeMillis: Long): Boolean {
        val tap = candidate && uptimeMillis - downUptimeMillis <= maxDurationMillis
        candidate = false
        return tap
    }
}

/** Reports map taps to [signal] without consuming any touch, so the map still pans and zooms. */
internal fun Modifier.observePhoneMapTaps(signal: PhoneMapTouchSignal): Modifier =
    pointerInput(signal) {
        val tracker = PhoneMapTapTracker(viewConfiguration.touchSlop, viewConfiguration.longPressTimeoutMillis)
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull()
                val pressedCount = event.changes.count { it.pressed }
                when {
                    change == null -> Unit
                    event.type == PointerEventType.Press ->
                        tracker.onDown(change.position.x, change.position.y, change.uptimeMillis, pressedCount)
                    event.type == PointerEventType.Move -> tracker.onMove(change.position.x, change.position.y)
                    event.type == PointerEventType.Release && pressedCount == 0 ->
                        if (tracker.onUp(change.uptimeMillis)) signal.onTap()
                }
            }
        }
    }

internal val LocalPhoneMapTouchSignal = staticCompositionLocalOf { PhoneMapTouchSignal() }

/**
 * The + / − pair, with the 3D button below it when [tilt] is given. With fading on they switch together
 * to outlined symbols per [PhoneMapZoomButtonsFadeMode]. Hiding the zoom pair keeps the 3D button.
 */
@Composable
internal fun phoneMapZoomButtons(
    settings: PhoneMapSettings,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    tilt: PhoneWorldWindTiltControl? = null,
) {
    val zoomVisible = settings.zoomButtonsMode != PhoneMapZoomButtonsMode.HIDE_BOTH
    if (!zoomVisible && tilt == null) return
    var pressed by remember { mutableStateOf(false) }
    val faded = rememberPhoneMapZoomFaded(settings, pressed)
    if (zoomVisible) phoneMapZoomPair(settings, onZoomIn, onZoomOut, PhoneMapZoomButtonFade(faded) { pressed = it })
    if (tilt?.visible == true) {
        if (zoomVisible) Spacer(Modifier.height(8.dp))
        PhoneWorldWindTiltButton(tilt, fade = PhoneMapZoomButtonFade(faded) { pressed = it })
    }
}

@Composable
private fun phoneMapZoomPair(
    settings: PhoneMapSettings,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    fade: PhoneMapZoomButtonFade,
) {
    if (settings.zoomButtonsMode != PhoneMapZoomButtonsMode.HIDE_PLUS) {
        PhoneMapZoomButton(
            onZoom = onZoomIn,
            imageVector = Icons.Filled.Add,
            contentDescription = stringResource(R.string.map_zoom_in_content_description),
            fade = fade,
        )
        // Extra room between + and − so the pair is harder to mis-tap.
        Spacer(Modifier.height(8.dp))
    }
    PhoneMapZoomButton(
        onZoom = onZoomOut,
        imageVector = Icons.Filled.Remove,
        contentDescription = stringResource(R.string.map_zoom_out_content_description),
        fade = fade,
    )
}

@Composable
private fun rememberPhoneMapZoomFaded(
    settings: PhoneMapSettings,
    pressed: Boolean,
): Boolean {
    val touchCount = LocalPhoneMapTouchSignal.current.touchCount
    val context = LocalContext.current
    // Screen-reader users explore by touch, so faded targets would only get in their way.
    val touchExploration =
        remember(context) {
            context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true
        }
    val fadeMode = settings.zoomButtonsFadeMode
    val fadeEnabled = settings.zoomButtonsFadeEnabled && !touchExploration
    var faded by remember { mutableStateOf(fadeEnabled && fadeMode == PhoneMapZoomButtonsFadeMode.ALWAYS) }
    LaunchedEffect(fadeEnabled, fadeMode, pressed, touchCount) {
        faded =
            when (phoneMapZoomFadeDecision(fadeEnabled, fadeMode, pressed)) {
                PhoneMapZoomFadeDecision.VISIBLE -> false
                PhoneMapZoomFadeDecision.FADED -> true
                PhoneMapZoomFadeDecision.VISIBLE_THEN_FADE -> {
                    faded = false
                    delay(PHONE_MAP_ZOOM_FADE_DELAY_MS)
                    true
                }
            }
    }
    return faded
}

internal enum class PhoneMapZoomFadeDecision { VISIBLE, FADED, VISIBLE_THEN_FADE }

/**
 * Off: always the normal buttons. Always: always the outline, even while pressed (a blink
 * confirms each zoom). Progressive: normal while pressed, otherwise normal and then faded after
 * [PHONE_MAP_ZOOM_FADE_DELAY_MS]; a map tap restarts that delay.
 */
internal fun phoneMapZoomFadeDecision(
    fadeEnabled: Boolean,
    mode: PhoneMapZoomButtonsFadeMode,
    pressed: Boolean,
): PhoneMapZoomFadeDecision =
    when {
        !fadeEnabled -> PhoneMapZoomFadeDecision.VISIBLE
        mode == PhoneMapZoomButtonsFadeMode.ALWAYS -> PhoneMapZoomFadeDecision.FADED
        pressed -> PhoneMapZoomFadeDecision.VISIBLE
        else -> PhoneMapZoomFadeDecision.VISIBLE_THEN_FADE
    }

@Composable
@Suppress("FunctionNaming") // Compose UI functions use uppercase names.
internal fun PhoneMapZoomButton(
    onZoom: () -> Unit,
    imageVector: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    fade: PhoneMapZoomButtonFade = PhoneMapZoomButtonFade(),
) {
    val faded = fade.faded
    val onPressedChange = fade.onPressedChange
    val glyph = if (imageVector == Icons.Filled.Remove) PhoneMapZoomGlyph.MINUS else PhoneMapZoomGlyph.PLUS
    val fade by animateFloatAsState(
        targetValue = if (faded) 1f else 0f,
        animationSpec = tween(if (faded) PHONE_MAP_ZOOM_FADE_OUT_MS else PHONE_MAP_ZOOM_FADE_IN_MS),
        label = "zoomButtonFade",
    )
    val colors = MaterialTheme.colorScheme
    val blink = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val currentFaded by rememberUpdatedState(faded)
    val zoomWithBlink: () -> Unit = {
        onZoom()
        if (currentFaded) {
            scope.launch {
                blink.snapTo(1f)
                blink.animateTo(0f, tween(PHONE_MAP_ZOOM_BLINK_MS))
            }
        }
    }
    Box(
        modifier =
            modifier
                .size(40.dp)
                .reportPressed(onPressedChange)
                .repeatZoomOnLongPress(zoomWithBlink)
                .clip(CircleShape)
                .background(colors.secondaryContainer.copy(alpha = 1f - fade))
                .background(Color.White.copy(alpha = PHONE_MAP_ZOOM_BLINK_ALPHA * blink.value))
                .clickable(
                    onClick = zoomWithBlink,
                    role = Role.Button,
                    interactionSource = null,
                    indication = if (faded) null else ripple(),
                ).semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        if (fade < 1f) {
            Icon(
                imageVector = imageVector,
                contentDescription = null,
                tint = colors.onSecondaryContainer.copy(alpha = 1f - fade),
                modifier = Modifier.size(20.dp),
            )
        }
        if (fade > 0f) {
            Canvas(Modifier.size(28.dp).graphicsLayer { alpha = fade }) { drawOutlinedZoomGlyph(glyph) }
        }
    }
}

/** White outlined symbol with a soft dark edge so it stays readable on light and dark maps. */
private fun DrawScope.drawOutlinedZoomGlyph(glyph: PhoneMapZoomGlyph) {
    val arm = size.minDimension * 0.42f
    val half = 2.6.dp.toPx()
    val path =
        Path().apply {
            when (glyph) {
                PhoneMapZoomGlyph.MINUS -> addRoundRect(RoundRect(-arm, -half, arm, half, CornerRadius(1.dp.toPx())))
                PhoneMapZoomGlyph.PLUS -> {
                    moveTo(-half, -arm)
                    lineTo(half, -arm)
                    lineTo(half, -half)
                    lineTo(arm, -half)
                    lineTo(arm, half)
                    lineTo(half, half)
                    lineTo(half, arm)
                    lineTo(-half, arm)
                    lineTo(-half, half)
                    lineTo(-arm, half)
                    lineTo(-arm, -half)
                    lineTo(-half, -half)
                    close()
                }
            }
            translate(center)
        }
    drawPath(path, Color.Black.copy(alpha = 0.35f), style = Stroke(width = 3.dp.toPx(), join = StrokeJoin.Round))
    drawPath(path, Color.White, style = Stroke(width = 1.5.dp.toPx(), join = StrokeJoin.Round))
}

/** Reports press and release without consuming, so taps and the long-press repeat still work. */
@Composable
internal fun Modifier.reportPressed(onPressedChange: (Boolean) -> Unit): Modifier {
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

@Composable
private fun Modifier.repeatZoomOnLongPress(onZoom: () -> Unit): Modifier {
    val currentOnZoom by rememberUpdatedState(onZoom)
    val longPressTimeoutMillis = LocalViewConfiguration.current.longPressTimeoutMillis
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
            if (repeatStarted) {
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
