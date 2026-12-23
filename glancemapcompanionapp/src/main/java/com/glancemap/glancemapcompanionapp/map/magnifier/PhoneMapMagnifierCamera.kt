package com.glancemap.glancemapcompanionapp.map.magnifier

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.view.Window
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import androidx.core.view.children
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.math.roundToInt

/** Null outside an activity, where there is no window to copy. */
internal fun phoneMapMagnifierCamera(
    view: View,
    sizePx: Int,
): PhoneMapMagnifierCamera? = view.context.activityWindow()?.let { PhoneMapMagnifierCamera(it, sizePx) }

/**
 * Copies a small square of what is on screen. Online, MBTiles and 3D maps draw on a surface behind the window, which
 * is see-through there, so those surfaces are copied first and the window over them. Android's own magnifier is not
 * used: it is round only from Android 10, and it copies either the surface or the window, never both.
 */
internal class PhoneMapMagnifierCamera(
    private val window: Window,
    private val sizePx: Int,
) {
    private val handler = Handler(Looper.getMainLooper())

    // Two pictures in turn, so the one on screen is never drawn into.
    private val pictures = List(2) { createBitmap(sizePx, sizePx) }
    private val layer = createBitmap(sizePx, sizePx)
    private var next = 0

    /** The square around [center], a point in the window, or null when nothing could be copied. */
    suspend fun copyAround(center: Offset): ImageBitmap? {
        val left = (center.x - sizePx / 2f).roundToInt()
        val top = (center.y - sizePx / 2f).roundToInt()
        val square = Rect(left, top, left + sizePx, top + sizePx)
        val root = window.decorView
        val surfaces = root.shownSurfaces().map { it to it.boundsInWindow() }
        val windowBounds = Rect(0, 0, root.width, root.height)
        val picture = pictures[next]
        val copied =
            withContext(Dispatchers.Default) {
                picture.eraseColor(android.graphics.Color.TRANSPARENT)
                val canvas = Canvas(picture)
                var any = false
                surfaces.forEach { (surface, bounds) ->
                    any = canvas.drawCopy(square, bounds) { source, target, done ->
                        PixelCopy.request(surface, source, target, done, handler)
                    } ||
                        any
                }
                canvas.drawCopy(square, windowBounds) { source, target, done ->
                    PixelCopy.request(window, source, target, done, handler)
                } ||
                    any
            }
        if (!copied) return null
        next = 1 - next
        return picture.asImageBitmap()
    }

    /** Draws the part of [square] inside [bounds]; both are in the window, the copy's source is within [bounds]. */
    private suspend fun Canvas.drawCopy(
        square: Rect,
        bounds: Rect,
        request: (Rect, Bitmap, PixelCopy.OnPixelCopyFinishedListener) -> Unit,
    ): Boolean {
        val part = Rect(square)
        if (!part.intersect(bounds)) return false
        val whole = part.width() == sizePx && part.height() == sizePx
        val target = if (whole) layer else createBitmap(part.width(), part.height())
        val source = Rect(part).apply { offset(-bounds.left, -bounds.top) }
        val copied =
            suspendCancellableCoroutine { continuation ->
                // Refused when the map's surface is just being made or removed.
                runCatching { request(source, target) { continuation.resume(it == PixelCopy.SUCCESS) } }
                    .onFailure { continuation.resume(false) }
            }
        if (copied) drawBitmap(target, (part.left - square.left).toFloat(), (part.top - square.top).toFloat(), null)
        return copied
    }
}

/** In drawing order: a comparison map's surface comes after the base map's. */
private fun View.shownSurfaces(): List<SurfaceView> =
    when {
        this is SurfaceView -> listOf(this).filter { it.isShown && it.width > 0 && it.height > 0 }
        this is ViewGroup -> children.flatMap { it.shownSurfaces() }.toList()
        else -> emptyList()
    }

private fun View.boundsInWindow(): Rect {
    val position = IntArray(2).also(::getLocationInWindow)
    return Rect(position[0], position[1], position[0] + width, position[1] + height)
}

private fun Context.activityWindow(): Window? {
    val contexts = generateSequence(this) { (it as? ContextWrapper)?.baseContext }
    return contexts.filterIsInstance<Activity>().firstOrNull()?.window
}
