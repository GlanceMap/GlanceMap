package com.glancemap.glancemapcompanionapp.power

import android.annotation.SuppressLint
import android.net.wifi.WifiManager
import android.os.PowerManager

/** Keeps the processor and, when asked, the Wi-Fi connection awake for one piece of work with the screen off. */
internal interface PhoneWorkLocks {
    fun acquire()

    fun release()
}

internal class AndroidPhoneWorkLocks(
    powerManager: PowerManager,
    wifiManager: WifiManager,
    tag: String,
    private val keepWifi: Boolean,
) : PhoneWorkLocks {
    private val wakeLock =
        powerManager
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "GlanceMap:$tag")
            .apply { setReferenceCounted(false) }

    // Low latency, its replacement, only works with the screen on and the app in front. From Android 14 the
    // platform treats both the same.
    @Suppress("DEPRECATION")
    private val wifiLock =
        wifiManager
            .createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "GlanceMap:$tag")
            .apply { setReferenceCounted(false) }

    @SuppressLint("WakelockTimeout") // The timeout is a constant; lint only sees the wrapper.
    @Synchronized
    override fun acquire() {
        wakeLock.acquire(WAKE_LOCK_TIMEOUT_MILLIS)
        if (keepWifi) wifiLock.acquire()
    }

    @Synchronized
    override fun release() {
        if (wakeLock.isHeld) wakeLock.release()
        if (wifiLock.isHeld) wifiLock.release()
    }

    private companion object {
        /** Lets go even if the work never ends. */
        const val WAKE_LOCK_TIMEOUT_MILLIS = 2 * 60 * 60 * 1_000L
    }
}
