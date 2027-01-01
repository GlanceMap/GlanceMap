package com.glancemap.glancemapcompanionapp.map.worldwind

import android.content.ComponentCallbacks2
import android.opengl.GLSurfaceView
import android.view.View
import earth.worldwind.WorldWind
import earth.worldwind.render.RenderResourceCache

/**
 * Textures and terrain meshes are kept while the view is paused up to a third of WorldWind's own limit, which is
 * 3/16 of the phone's memory, and never beyond a fixed ceiling. A larger set is dropped and loaded again.
 */
private const val PHONE_WORLDWIND_KEPT_CACHE_DIVISOR = 3
private const val PHONE_WORLDWIND_KEPT_MAX_BYTES = 256L * 1024L * 1024L

/** After this long out of sight the phone gets the memory back, whether or not it asks. */
private const val PHONE_WORLDWIND_KEEP_PAUSED_MS = 10L * 60L * 1000L

/** True when the view may keep its textures, meshes and shaders while it is paused, instead of loading them again. */
internal fun phoneWorldWindKeepsTexturesPaused(
    usedBytes: Long,
    capacityBytes: Long,
): Boolean = usedBytes <= minOf(capacityBytes / PHONE_WORLDWIND_KEPT_CACHE_DIVISOR, PHONE_WORLDWIND_KEPT_MAX_BYTES)

/**
 * True when Android asks a paused view to give its memory back. Being hidden or in the background is not a reason
 * by itself: that is every time the screen turns off.
 */
@Suppress("DEPRECATION") // Android 13 and earlier still send these levels; later versions stopped.
internal fun phoneWorldWindTrimDropsPausedTextures(level: Int): Boolean =
    when (level) {
        ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW,
        ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL,
        ComponentCallbacks2.TRIM_MEMORY_MODERATE,
        ComponentCallbacks2.TRIM_MEMORY_COMPLETE,
        -> true

        else -> false
    }

/**
 * Pauses through [pause], which empties WorldWind's elevation cache, without losing the loaded terrain: the coverage
 * is set aside meanwhile. Its grids are heights already read from files or the network, a few kilobytes each.
 */
internal fun WorldWind.pauseKeepingElevation(pause: () -> Unit) {
    val model = globe.elevationModel
    val coverages = model.toList()
    model.clearCoverages()
    pause()
    coverages.forEach { model.addCoverage(it) }
}

/** Decides at each pause, since the textures loaded so far decide whether keeping them is reasonable. */
internal fun GLSurfaceView.keepTexturesWhilePaused(cache: RenderResourceCache) {
    preserveEGLContextOnPause = phoneWorldWindKeepsTexturesPaused(cache.usedCapacity, cache.capacity)
}

/**
 * Gives the memory of a paused [view] back after a long time out of sight, or when Android asks for it. [drop] runs
 * only when the view kept its textures, with the context no longer preserved, and has to pause the view again.
 */
internal class PhoneWorldWindPausedMemory(
    private val view: GLSurfaceView,
    private val drop: (reason: String) -> Unit,
) {
    private var paused = false
    private val releaseAfterLongPause = Runnable { release("hidden") }

    init {
        view.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) = Unit

                override fun onViewDetachedFromWindow(v: View) {
                    view.removeCallbacks(releaseAfterLongPause)
                }
            },
        )
    }

    fun onResumed() {
        paused = false
        view.removeCallbacks(releaseAfterLongPause)
    }

    fun onPaused() {
        paused = true
        view.removeCallbacks(releaseAfterLongPause)
        if (view.isAttachedToWindow) view.postDelayed(releaseAfterLongPause, PHONE_WORLDWIND_KEEP_PAUSED_MS)
    }

    fun release(reason: String) {
        if (!paused || !view.preserveEGLContextOnPause) return
        view.preserveEGLContextOnPause = false
        drop(reason)
    }
}
