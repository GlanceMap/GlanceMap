package com.glancemap.glancemapwearos.presentation.features.navigate.activehike

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.glancemap.glancemapwearos.GlanceMapWearApp
import com.glancemap.glancemapwearos.presentation.features.recording.TraceRecordingUiState
import com.glancemap.glancemapwearos.presentation.features.recording.dashboard.RecordingDashboardStatisticsCache
import com.glancemap.shared.transfer.ActiveHikePhase
import com.glancemap.shared.transfer.ActiveHikeSnapshot
import com.glancemap.shared.transfer.ActiveHikeSnapshotCodec
import com.glancemap.shared.transfer.TransferDataLayerContract
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/** Sends the companion a throttled latest snapshot; snapshots are safe to lose or replace. */
internal class WatchActiveHikePublisher(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val app = appContext as GlanceMapWearApp
    private val messageClient by lazy { Wearable.getMessageClient(appContext) }
    private val nodeClient by lazy { Wearable.getNodeClient(appContext) }
    private var lastSentElapsedMillis = Long.MIN_VALUE
    private var lastSentStateKey: String? = null

    // Locked while used: a state change can start a send before the previous one has finished.
    private val statisticsCache = RecordingDashboardStatisticsCache()

    /**
     * [recording] fills the phone's copy of the recording dashboard, also during navigation. It must be the
     * view model's full `uiState`, as a phone request's reply uses: `recordingPresentationState` drops heart
     * rate, pressure and the other sensor readings, so pushes and replies would alternate on the phone.
     */
    fun publish(
        snapshot: ActiveHikeSnapshot,
        recording: TraceRecordingUiState?,
    ) {
        rememberGuidance(snapshot)
        if (!WatchLiveHikeSyncPreferences.isEnabled(appContext)) return

        val stateKey = snapshot.stateKey()
        val stateChanged = stateKey != lastSentStateKey
        val elapsedMillis = SystemClock.elapsedRealtime()
        val dueForRefresh = elapsedMillis - lastSentElapsedMillis >= REFRESH_INTERVAL_MILLIS
        if (!stateChanged && (!dueForRefresh || snapshot.phase == ActiveHikePhase.IDLE)) return

        lastSentElapsedMillis = elapsedMillis
        lastSentStateKey = stateKey
        app.applicationScope.launch {
            val payload =
                withContext(Dispatchers.Default) {
                    val settings = app.container.settingsRepository.watchDashboardSettings()
                    val withDashboard =
                        synchronized(statisticsCache) {
                            snapshot.withWatchDashboard(settings, recording, statisticsCache)
                        }
                    ActiveHikeSnapshotCodec.encode(withDashboard)
                }
            val nodes =
                runCatching { nodeClient.connectedNodes.await() }.getOrElse { error ->
                    Log.d(TAG, "Unable to find phone for active-hike snapshot: ${error.message}")
                    return@launch
                }
            nodes.forEach { node ->
                runCatching {
                    messageClient
                        .sendMessage(
                            node.id,
                            TransferDataLayerContract.PATH_ACTIVE_HIKE_SNAPSHOT,
                            payload,
                        ).await()
                }.onFailure { error ->
                    Log.d(TAG, "Active-hike snapshot send failed: ${error.message}")
                }
            }
        }
    }

    /** Kept so a later phone request can be answered while the map is not shown. */
    private fun rememberGuidance(snapshot: ActiveHikeSnapshot) {
        when (snapshot.phase) {
            ActiveHikePhase.RECORDING, ActiveHikePhase.RECORDING_PAUSED -> Unit
            ActiveHikePhase.IDLE -> app.container.latestGuidanceSnapshot = null
            else -> app.container.latestGuidanceSnapshot = snapshot
        }
    }

    private fun ActiveHikeSnapshot.stateKey(): String =
        listOf(
            phase.name,
            routeId.orEmpty(),
            routeTitle.orEmpty(),
            offRoute.toString(),
        ).joinToString(separator = ":")

    private companion object {
        const val TAG = "WatchActiveHike"
        const val REFRESH_INTERVAL_MILLIS = 5_000L
    }
}
