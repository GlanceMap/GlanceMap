package com.glancemap.glancemapcompanionapp.map.compass

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Handler
import android.view.Surface
import android.view.WindowManager

/**
 * The display's rotation, read from Android once and again only after the display changed. Each read is a call to
 * the system server on some Android versions, which is too slow to make for every compass sample.
 */
internal class PhoneDisplayRotation(
    private val read: () -> Int,
    private val setListening: (onChanged: (() -> Unit)?) -> Unit,
) {
    private var isListening = false
    private var known: Int? = null

    /** A `Surface.ROTATION_*` value. While stopped nothing reports a change, so it is read each time. */
    val current: Int
        get() = known ?: read().also { rotation -> if (isListening) known = rotation }

    fun start() {
        if (isListening) return
        isListening = true
        setListening { known = null }
    }

    fun stop() {
        if (!isListening) return
        isListening = false
        known = null
        setListening(null)
    }
}

/** [PhoneDisplayRotation] of the default display; changes arrive on [handler]'s thread. */
internal fun phoneDisplayRotation(
    context: Context,
    handler: Handler,
): PhoneDisplayRotation {
    val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
    var listener: DisplayManager.DisplayListener? = null
    return PhoneDisplayRotation(
        read = {
            @Suppress("DEPRECATION") // The application context has no display of its own.
            windowManager.defaultDisplay?.rotation ?: Surface.ROTATION_0
        },
        setListening = { onChanged ->
            listener?.let(displayManager::unregisterDisplayListener)
            listener = onChanged?.let(::PhoneDisplayListener)
            listener?.let { displayManager.registerDisplayListener(it, handler) }
        },
    )
}

private class PhoneDisplayListener(
    private val onChanged: () -> Unit,
) : DisplayManager.DisplayListener {
    override fun onDisplayAdded(displayId: Int) = onChanged()

    override fun onDisplayRemoved(displayId: Int) = onChanged()

    override fun onDisplayChanged(displayId: Int) = onChanged()
}
