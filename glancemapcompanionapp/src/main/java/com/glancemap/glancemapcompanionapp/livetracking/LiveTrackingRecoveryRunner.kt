package com.glancemap.glancemapcompanionapp.livetracking

import android.content.Context
import android.content.ContextWrapper
import android.os.SystemClock
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.yield

/**
 * What [LiveTrackingRecoveryRunner] reads from the service. The lambdas read the service's current state on each
 * use.
 */
internal data class LiveTrackingRecoveryRunnerHost(
    val serviceScope: CoroutineScope,
    val networkMonitor: () -> LiveTrackingNetworkMonitor,
    val uploader: LiveTrackingUploader,
    val sendMutex: Mutex,
    val diagnosticServiceId: Long,
    val settings: () -> LiveTrackingSettings?,
    val paused: () -> Boolean,
    val stopping: () -> Boolean,
    val pauseRequested: () -> Boolean,
    val sentStart: () -> Boolean,
    val pauseControlPending: () -> Boolean,
    val resumeControlPending: () -> Boolean,
    val flushPendingSessionControls: suspend () -> Unit,
    val flushPendingSessionControlsLocked: suspend () -> Int,
    val updateControlSyncStatus: () -> Unit,
)

/**
 * Watches the network for [LiveTrackingService] and owns its recovery and control-retry jobs: queued controls and
 * stored positions are sent again once the network can carry them. The service keeps the send mutex.
 */
internal class LiveTrackingRecoveryRunner(
    context: Context,
    private val host: LiveTrackingRecoveryRunnerHost,
) : ContextWrapper(context) {
    private val serviceScope get() = host.serviceScope
    private val networkMonitor get() = host.networkMonitor()
    private val uploader get() = host.uploader
    private val sendMutex get() = host.sendMutex
    private val diagnosticServiceId get() = host.diagnosticServiceId
    private val settings get() = host.settings()
    private val isPaused get() = host.paused()
    private val isStopping get() = host.stopping()
    private val pauseRequested get() = host.pauseRequested()
    private val sentStart get() = host.sentStart()
    private val pauseControlPending get() = host.pauseControlPending()
    private val resumeControlPending get() = host.resumeControlPending()
    private val flushPendingSessionControls get() = host.flushPendingSessionControls
    private val flushPendingSessionControlsLocked get() = host.flushPendingSessionControlsLocked
    private val updateControlSyncStatus get() = host.updateControlSyncStatus

    private var networkMonitoringStarted = false
    private val recoveryLock = Any()
    private var recoveryJob: Job? = null
    private var controlRetryJob: Job? = null
    private val controlRetrySignals = Channel<Unit>(Channel.CONFLATED)

    fun startNetworkMonitoring() {
        if (networkMonitoringStarted) return
        networkMonitoringStarted = true
        networkMonitor.start()
        ensureControlRetry()
        serviceScope.launch {
            networkMonitor.state.collect { state ->
                recordNetworkEvent("state_changed")
                if (state == LiveTrackingNetworkState.VALIDATED) {
                    requestUploadRecovery()
                }
            }
        }
    }

    fun requestUploadRecovery() {
        synchronized(recoveryLock) {
            if (isStopping || recoveryJob?.isActive == true) return
            recoveryJob = serviceScope.launch { recoverPendingUploads() }
        }
    }

    // Recovery retains data for every failure class, including parser and storage failures.
    @Suppress("TooGenericExceptionCaught")
    private suspend fun recoverPendingUploads() {
        try {
            while (!isStopping && settings != null) {
                val replayed =
                    sendMutex.withLock {
                        if (isStopping) return@withLock false
                        val controls = LiveTrackingControlQueue.load(this)
                        if (!sentStart && controls.none { it.start }) return@withLock false
                        recordNetworkEvent("recovery_started")
                        recoverLiveTrackingPendingUploads(
                            canAttemptUpload = { networkMonitor.state.value.canAttemptUpload() },
                            flushControls = { flushPendingSessionControlsLocked() },
                            replayPositions = {},
                        )
                        if (sentStart && canContinueLiveTrackingSend(isPaused, isStopping, false, pauseRequested)) {
                            uploader.replayStoredGpsPointsLocked() > 0
                        } else {
                            false
                        }
                    }
                if (!replayed) break
                yield()
            }
            recordNetworkEvent("recovery_finished")
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            recordLiveTrackingDelivery(
                LiveTrackingDeliveryDiagnostic("recovery_pending", failure = error.toLiveTrackingFailureCode()),
            )
        }
        if (!isStopping) updateControlSyncStatus()
    }

    suspend fun awaitNetworkForRetry() {
        if (!networkMonitor.state.value.canAttemptUpload()) recordNetworkEvent("retry_waiting_for_network")
        networkMonitor.state.first { it.canAttemptUpload() }
        val retryWait = uploader.retryNotBeforeElapsedMillis - SystemClock.elapsedRealtime()
        if (retryWait > 0L) delay(retryWait)
    }

    fun recordNetworkEvent(
        event: String,
        fixTimestamp: Long? = null,
        queueSize: Int? = uploader.diagnosticPositionQueueSize(),
    ) {
        PhoneDebugCapture.log(
            "LiveTracking",
            "network_event event=$event state=${networkMonitor.state.value} serviceId=$diagnosticServiceId " +
                "fixTsMs=${fixTimestamp ?: "na"} queue=${queueSize ?: "na"}",
        )
    }

    fun ensureControlRetry() {
        controlRetrySignals.trySend(Unit)
        synchronized(recoveryLock) {
            if (controlRetryJob?.isActive == true) return
            controlRetryJob =
                serviceScope.launch {
                    runLiveTrackingControlRetry(
                        signals = controlRetrySignals,
                        retryDelayMillis = CONTROL_RETRY_DELAY_MS,
                        hasPending = {
                            !isStopping &&
                                (
                                    pauseControlPending ||
                                        resumeControlPending ||
                                        LiveTrackingControlQueue.load(this@LiveTrackingRecoveryRunner).isNotEmpty()
                                )
                        },
                        retry = {
                            awaitNetworkForRetry()
                            if (!isStopping) {
                                flushPendingSessionControls()
                                updateControlSyncStatus()
                                requestUploadRecovery()
                            }
                        },
                        onFailure = { error ->
                            recordLiveTrackingDelivery(
                                LiveTrackingDeliveryDiagnostic(
                                    "control_retry_pending",
                                    failure = error.toLiveTrackingFailureCode(),
                                ),
                            )
                        },
                    )
                }
        }
    }

    private companion object {
        const val CONTROL_RETRY_DELAY_MS = 30_000L
    }
}
