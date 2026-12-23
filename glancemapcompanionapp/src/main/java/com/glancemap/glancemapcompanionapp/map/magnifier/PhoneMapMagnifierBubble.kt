package com.glancemap.glancemapcompanionapp.map.magnifier

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private const val MAGNIFICATION = 2.5f
private const val PICTURE_REFRESH_MS = 100L
private val bubbleRadius = 66.dp
private val fingerDistance = 98.dp
private val edgeMargin = 4.dp

/**
 * Draws the open magnifier over everything in this box, which must have the origin of the one with
 * [phoneMapMagnifierGesture]. The picture is a copy of the screen, so it needs no second map and works on all of them.
 */
@Composable
internal fun Modifier.phoneMapMagnifierBubble(state: PhoneMapMagnifierState): Modifier {
    val view = LocalView.current
    val sourcePx = with(LocalDensity.current) { (bubbleRadius.toPx() * 2 / MAGNIFICATION).roundToInt() }
    val origin = remember { arrayOf(Offset.Zero) }
    var picture by remember { mutableStateOf<ImageBitmap?>(null) }
    val open = state.finger != null
    LaunchedEffect(open, view, sourcePx) {
        picture = null
        val camera = phoneMapMagnifierCamera(view, sourcePx).takeIf { open } ?: return@LaunchedEffect
        var copied: Offset? = null
        var copiedAt = 0L
        while (true) {
            val now = withFrameMillis { it }
            val finger = state.finger ?: break
            // A still finger needs new pictures too: tiles load and the hiker's marker moves.
            if (finger != copied || now - copiedAt >= PICTURE_REFRESH_MS) {
                camera.copyAround(origin[0] + finger)?.let { picture = it }
                copied = finger
                copiedAt = now
            }
        }
    }
    val accent = MaterialTheme.colorScheme.primary
    return onGloballyPositioned { origin[0] = it.positionInWindow() }
        .drawWithContent {
            drawContent()
            val finger = state.finger
            val shown = picture
            if (finger != null && shown != null) drawMagnifier(finger, shown, accent)
        }
}

private fun DrawScope.drawMagnifier(
    finger: Offset,
    picture: ImageBitmap,
    accent: Color,
) {
    val radius = bubbleRadius.toPx()
    val center = phoneMapMagnifierCenter(finger, size, radius + edgeMargin.toPx(), fingerDistance.toPx())
    val bubble = Path().apply { addOval(Rect(center, radius)) }
    clipPath(bubble) {
        drawImage(
            image = picture,
            dstOffset = IntOffset((center.x - radius).roundToInt(), (center.y - radius).roundToInt()),
            dstSize = IntSize((radius * 2).roundToInt(), (radius * 2).roundToInt()),
            filterQuality = FilterQuality.Medium,
        )
    }
    drawCircle(Color.White, radius, center, style = Stroke(4.dp.toPx()))
    drawCircle(Color.DarkGray, radius + 2.5f.dp.toPx(), center, style = Stroke(1.dp.toPx()))
    val arm = 5.dp.toPx()
    drawLine(accent, center - Offset(arm, 0f), center + Offset(arm, 0f), 1.5f.dp.toPx())
    drawLine(accent, center - Offset(0f, arm), center + Offset(0f, arm), 1.5f.dp.toPx())
}

/**
 * Above the finger, below it near the top edge, and beside it on a map too low for either. It always stays
 * [distance] away in one direction, so the bubble never covers the part of the map it is copied from.
 */
internal fun phoneMapMagnifierCenter(
    finger: Offset,
    map: Size,
    room: Float,
    distance: Float,
): Offset {
    val above = finger.y - distance
    val below = finger.y + distance
    val x = finger.x.within(room, map.width - room)
    return when {
        above >= room -> Offset(x, above)
        below <= map.height - room -> Offset(x, below)
        else -> {
            val side = if (finger.x > map.width / 2) finger.x - distance else finger.x + distance
            Offset(side, finger.y.within(room, map.height - room))
        }
    }
}

/** The middle when there is not enough room for both limits. */
private fun Float.within(
    min: Float,
    max: Float,
): Float = if (min <= max) coerceIn(min, max) else (min + max) / 2
