package com.glancemap.glancemapcompanionapp.map.mapsforge

import android.app.ActivityManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import com.glancemap.glancemapcompanionapp.diagnostics.phoneTrimMemoryLevelName
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Whether a trim level should drop the RAM-sized tile cache back to its two-screen floor: when the
 * system runs low while the app is in front, or once the app is in the background list. Hiding the UI
 * alone keeps the cache, so a short trip out of the app still returns to drawn tiles.
 */
@Suppress("DEPRECATION") // The RUNNING_* levels are deprecated but still delivered to foreground apps before API 34.
internal fun phoneMapsforgeTileCacheShrinksAt(level: Int): Boolean =
    level in ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW until ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
        level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND

/** Shrinks one renderer's memory tile cache on memory pressure; registered until the cache is released. */
internal class PhoneMapsforgeTileCacheMemoryPressure(
    private val context: Context,
    private val onPressure: (reason: String) -> Unit,
) : ComponentCallbacks2 {
    private val registered = AtomicBoolean(false)

    fun register() {
        if (registered.compareAndSet(false, true)) context.registerComponentCallbacks(this)
    }

    fun unregister() {
        if (registered.compareAndSet(true, false)) context.unregisterComponentCallbacks(this)
    }

    override fun onTrimMemory(level: Int) {
        if (phoneMapsforgeTileCacheShrinksAt(level)) onPressure(phoneTrimMemoryLevelName(level))
    }

    @Deprecated("Deprecated in Java")
    override fun onLowMemory() = onPressure("LOW_MEMORY")

    override fun onConfigurationChanged(newConfig: Configuration) = Unit
}

/**
 * Drops this cache to [tiles] on the first memory pressure report and calls [onShrunk] with the capacity
 * before. Nothing is registered when the cache is already no larger than [tiles].
 */
internal fun PhoneMapsforgeTileCache.shrinkOnMemoryPressure(
    context: Context,
    tiles: Int,
    onShrunk: (fromTiles: Int, toTiles: Int, reason: String) -> Unit,
): PhoneMapsforgeTileCacheMemoryPressure? {
    if (tiles >= capacityFirstLevel) return null
    return PhoneMapsforgeTileCacheMemoryPressure(context) { reason ->
        shrinkFirstLevel(tiles)?.let { before -> onShrunk(before, tiles, reason) }
    }.also { it.register() }
}

/** Memory class, maximum Java heap and total RAM; RAM is 0 when the system does not report it. */
internal fun Context.phoneMapsforgeDeviceMemory(): PhoneMapsforgeDeviceMemory {
    val manager = getSystemService(ActivityManager::class.java)
    return PhoneMapsforgeDeviceMemory(
        memoryClassMb = manager?.memoryClass ?: 0,
        maxHeapBytes = Runtime.getRuntime().maxMemory(),
        totalRamBytes = manager?.let { ActivityManager.MemoryInfo().also(it::getMemoryInfo).totalMem } ?: 0L,
    )
}
