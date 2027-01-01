package com.glancemap.glancemapcompanionapp.diagnostics

import android.app.ActivityManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.os.Debug

/**
 * Logs the memory warnings Android sends the app into an active debug capture. Android 9 and older keep no record
 * of why a process ended, so a backgrounded app that disappears without an `UncaughtException` line can only be
 * told apart from a native crash by the trim levels it received first (`TRIM_MEMORY_COMPLETE` is the last one
 * before a low-memory kill, though the kill may also come without it). Nothing is logged without a capture.
 */
internal object PhoneMemoryPressureDiagnostics : ComponentCallbacks2 {
    private const val TAG = "PhoneMemory"

    private var applicationContext: Context? = null

    /** Registers once for the whole process; later calls do nothing. */
    fun install(context: Context) {
        synchronized(this) {
            if (applicationContext != null) return
            applicationContext = context.applicationContext.also { it.registerComponentCallbacks(this) }
        }
    }

    override fun onTrimMemory(level: Int) {
        if (!PhoneDebugCapture.isActive()) return
        PhoneDebugCapture.log(TAG, "event=trim_memory level=${phoneTrimMemoryLevelName(level)} ${memoryFields()}")
    }

    @Suppress("OVERRIDE_DEPRECATION") // Still delivered on the Android versions the app supports.
    override fun onLowMemory() {
        if (!PhoneDebugCapture.isActive()) return
        PhoneDebugCapture.log(TAG, "event=low_memory ${memoryFields()}")
    }

    override fun onConfigurationChanged(newConfig: Configuration) = Unit

    private fun memoryFields(): String {
        val runtime = Runtime.getRuntime()
        val memory = ActivityManager.MemoryInfo()
        applicationContext?.getSystemService(ActivityManager::class.java)?.getMemoryInfo(memory)
        return phoneMemoryFields(
            javaHeapUsedBytes = runtime.totalMemory() - runtime.freeMemory(),
            nativeHeapAllocatedBytes = Debug.getNativeHeapAllocatedSize(),
            availableMemoryBytes = memory.availMem,
            lowMemory = memory.lowMemory,
        )
    }
}

internal fun phoneMemoryFields(
    javaHeapUsedBytes: Long,
    nativeHeapAllocatedBytes: Long,
    availableMemoryBytes: Long,
    lowMemory: Boolean,
): String =
    "javaHeapUsedBytes=$javaHeapUsedBytes nativeHeapAllocatedBytes=$nativeHeapAllocatedBytes " +
        "availableMemoryBytes=$availableMemoryBytes lowMemory=$lowMemory"

/** Names a [ComponentCallbacks2] trim level, keeping its number so an unknown level is still readable. */
@Suppress("DEPRECATION") // The RUNNING_* levels are deprecated but still delivered to foreground apps before API 34.
internal fun phoneTrimMemoryLevelName(level: Int): String {
    val name =
        when (level) {
            ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE -> "RUNNING_MODERATE"
            ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> "RUNNING_LOW"
            ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> "RUNNING_CRITICAL"
            ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> "UI_HIDDEN"
            ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> "BACKGROUND"
            ComponentCallbacks2.TRIM_MEMORY_MODERATE -> "MODERATE"
            ComponentCallbacks2.TRIM_MEMORY_COMPLETE -> "COMPLETE"
            else -> "UNKNOWN"
        }
    return "$name($level)"
}
