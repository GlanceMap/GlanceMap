package com.glancemap.glancemapwearos.core.service.transfer.runtime
import android.content.Context
import android.net.wifi.WifiManager
import android.os.PowerManager
import com.glancemap.glancemapwearos.core.service.diagnostics.EnergyDiagnostics
import java.util.IdentityHashMap

internal class TransferLockManager(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val powerManager by lazy { appContext.getSystemService(Context.POWER_SERVICE) as PowerManager }
    private val wifiManager by lazy { appContext.getSystemService(Context.WIFI_SERVICE) as WifiManager }
    private val wakeLockIds = IdentityHashMap<PowerManager.WakeLock, Int>()

    fun acquireWakeLock(
        tag: String,
        timeoutMs: Long,
    ): PowerManager.WakeLock {
        val wakeLock =
            powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, tag).apply {
                setReferenceCounted(false)
                acquire(timeoutMs)
            }
        val lockId = System.identityHashCode(wakeLock)
        if (EnergyDiagnostics.isEnabled()) {
            synchronized(wakeLockIds) {
                wakeLockIds[wakeLock] = lockId
            }
            EnergyDiagnostics.recordPartialWakeLockAcquired(
                lockId = lockId,
                tag = tag,
                timeoutMs = timeoutMs,
            )
        }
        return wakeLock
    }

    fun releaseWakeLock(wakeLock: PowerManager.WakeLock) {
        if (wakeLock.isHeld) wakeLock.release()
        val lockId =
            synchronized(wakeLockIds) {
                wakeLockIds.remove(wakeLock)
            }
        lockId?.let(EnergyDiagnostics::recordPartialWakeLockReleased)
    }

    fun acquireWifiLock(tag: String): WifiManager.WifiLock =
        wifiManager.createWifiLock(BACKGROUND_WIFI_LOCK_MODE, tag).apply {
            setReferenceCounted(false)
            acquire()
        }

    fun releaseWifiLock(wifiLock: WifiManager.WifiLock) {
        if (wifiLock.isHeld) wifiLock.release()
    }
}

/**
 * Works with the screen off. Low latency, its replacement, only works with the screen on and the app in front;
 * from Android 14 the platform treats both the same.
 */
@Suppress("DEPRECATION")
internal const val BACKGROUND_WIFI_LOCK_MODE = WifiManager.WIFI_MODE_FULL_HIGH_PERF
