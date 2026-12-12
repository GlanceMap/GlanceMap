package com.glancemap.glancemapcompanionapp.transfer.service

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneTransferDiagnostics
import com.glancemap.glancemapcompanionapp.livehike.CompanionLiveHikeSyncPreferences
import com.glancemap.glancemapcompanionapp.livehike.PhoneActiveHikeSnapshot
import com.glancemap.glancemapcompanionapp.transfer.WatchNode
import com.glancemap.glancemapcompanionapp.transfer.datalayer.DataLayerPaths
import com.glancemap.glancemapcompanionapp.transfer.datalayer.PhoneDataLayerRepository
import com.glancemap.shared.transfer.LiveHikeSyncSettingsCodec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The setting each watch was last sent and when, so a watch list that settles in quick bursts (as when the app
 * returns to the foreground) sends it once. Repeats after [repeatAfterMillis], or with another value, still go.
 */
internal class LiveHikeSyncSentLog(
    private val repeatAfterMillis: Long = LIVE_HIKE_SYNC_REPEAT_AFTER_MILLIS,
) {
    private val sent = mutableMapOf<String, Pair<Boolean, Long>>()

    fun isRecent(
        nodeId: String,
        setting: Boolean,
        nowElapsedMillis: Long,
    ): Boolean =
        sent[nodeId]?.let { (sentSetting, sentAt) ->
            sentSetting == setting && nowElapsedMillis - sentAt in 0 until repeatAfterMillis
        } ?: false

    fun record(
        nodeId: String,
        setting: Boolean,
        nowElapsedMillis: Long,
    ) {
        sent[nodeId] = setting to nowElapsedMillis
    }
}

private const val LIVE_HIKE_SYNC_REPEAT_AFTER_MILLIS = 5_000L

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

    /** Sends run one at a time so a burst of syncs sees the previous send before deciding to repeat it. */
    private val sendLock = Mutex()
    private val sentLog = LiveHikeSyncSentLog()

    @Volatile
    var enabled = CompanionLiveHikeSyncPreferences.isEnabled(appContext)
        private set

    fun update(enabled: Boolean) {
        this.enabled = enabled
        CompanionLiveHikeSyncPreferences.setEnabled(appContext, enabled)
        sync(dataLayerRepository.watches.value)
    }

    fun sync(watches: List<WatchNode>) {
        if (watches.isEmpty()) return

        syncJob?.cancel()
        val setting = enabled
        syncJob =
            scope.launch(Dispatchers.IO) {
                val payload = LiveHikeSyncSettingsCodec.encode(setting)
                sendLock.withLock {
                    watches.forEach { watch ->
                        sendSetting(watch, setting, payload)
                    }
                }
            }
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun sendSetting(
        watch: WatchNode,
        setting: Boolean,
        payload: ByteArray,
    ) {
        if (sentLog.isRecent(watch.id, setting, SystemClock.elapsedRealtime())) return
        try {
            dataLayerRepository.sendMessage(
                nodeId = watch.id,
                path = DataLayerPaths.PATH_LIVE_HIKE_SYNC_SETTINGS,
                payload = payload,
            )
            sentLog.record(watch.id, setting, SystemClock.elapsedRealtime())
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
