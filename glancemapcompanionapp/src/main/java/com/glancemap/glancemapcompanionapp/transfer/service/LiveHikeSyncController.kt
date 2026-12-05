package com.glancemap.glancemapcompanionapp.transfer.service

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.glancemap.glancemapcompanionapp.activehike.CompanionLiveHikeSyncPreferences
import com.glancemap.glancemapcompanionapp.activehike.PhoneActiveHikeSnapshot
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneTransferDiagnostics
import com.glancemap.glancemapcompanionapp.transfer.WatchNode
import com.glancemap.glancemapcompanionapp.transfer.datalayer.DataLayerPaths
import com.glancemap.glancemapcompanionapp.transfer.datalayer.PhoneDataLayerRepository
import com.glancemap.shared.transfer.LiveHikeSyncSettingsCodec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Sends the companion-owned Live Hike preference to every reachable watch. */
internal class LiveHikeSyncController(
    context: Context,
    private val dataLayerRepository: PhoneDataLayerRepository,
    private val scope: CoroutineScope,
) {
    private val appContext = context.applicationContext
    private var syncJob: Job? = null
    private var requestJob: Job? = null
    private var lastRequestElapsedMillis: Long? = null

    @Volatile
    var enabled = CompanionLiveHikeSyncPreferences.isEnabled(appContext)
        private set

    fun update(enabled: Boolean) {
        this.enabled = enabled
        CompanionLiveHikeSyncPreferences.setEnabled(appContext, enabled)
        sync(dataLayerRepository.watches.value)
    }

    @Suppress("TooGenericExceptionCaught")
    fun sync(watches: List<WatchNode>) {
        if (watches.isEmpty()) return

        syncJob?.cancel()
        val setting = enabled
        syncJob =
            scope.launch(Dispatchers.IO) {
                val payload = LiveHikeSyncSettingsCodec.encode(setting)
                watches.forEach { watch ->
                    try {
                        dataLayerRepository.sendMessage(
                            nodeId = watch.id,
                            path = DataLayerPaths.PATH_LIVE_HIKE_SYNC_SETTINGS,
                            payload = payload,
                        )
                        PhoneTransferDiagnostics.log(
                            "ActiveHike",
                            "Live Hike sync sent enabled=$setting node=${watch.id}",
                        )
                    } catch (cancellation: CancellationException) {
                        throw cancellation
                    } catch (error: Exception) {
                        Log.w(TAG, "Unable to sync Live Hike setting to ${watch.displayName}", error)
                        PhoneTransferDiagnostics.warn(
                            "ActiveHike",
                            "Live Hike sync send failed enabled=$setting node=${watch.id}",
                        )
                    }
                }
            }
    }

    /** Asks reachable watches for their current state; skipped while an earlier request is still sending. */
    @Suppress("TooGenericExceptionCaught")
    fun requestSnapshot() {
        val watches = dataLayerRepository.watches.value
        if (!enabled || watches.isEmpty() || requestJob?.isActive == true) return

        lastRequestElapsedMillis = SystemClock.elapsedRealtime()
        requestJob =
            scope.launch(Dispatchers.IO) {
                watches.forEach { watch ->
                    try {
                        dataLayerRepository.sendMessage(
                            nodeId = watch.id,
                            path = DataLayerPaths.PATH_ACTIVE_HIKE_SNAPSHOT_REQUEST,
                            payload = ByteArray(0),
                        )
                    } catch (cancellation: CancellationException) {
                        throw cancellation
                    } catch (error: Exception) {
                        Log.d(TAG, "Unable to request Watch REC state: ${error.message}")
                    }
                }
            }
    }

    /**
     * Debug log for checking the connection on a device: how long after the last request an update
     * arrived, and how old its values were (on the watch's clock).
     */
    fun logReplyDelay(update: PhoneActiveHikeSnapshot) {
        val requestedAt = lastRequestElapsedMillis ?: return
        Log.d(
            TAG,
            "Watch update ${SystemClock.elapsedRealtime() - requestedAt} ms after the last request, " +
                "values ${update.receivedAtEpochMillis - update.snapshot.recordedAtEpochMillis} ms old",
        )
    }

    fun cancel() {
        requestJob?.cancel()
        syncJob?.cancel()
    }

    private companion object {
        const val TAG = "LiveHikeSync"
    }
}
