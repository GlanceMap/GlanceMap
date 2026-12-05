package com.glancemap.glancemapcompanionapp.livetracking

import android.content.Context
import android.content.ContextWrapper
import android.location.Location
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.reflect.KMutableProperty0

/**
 * What [LiveTrackingControlSender] reads and writes on the service. The lambdas read the service's current state on
 * each use; the property references write the service's own session fields.
 */
internal data class LiveTrackingControlSenderHost(
    val arkluzClient: () -> ArkluzLiveTrackingClient,
    val uploader: LiveTrackingUploader,
    val sendMutex: Mutex,
    val paused: () -> Boolean,
    val stopping: () -> Boolean,
    val sentStart: KMutableProperty0<Boolean>,
    val dateId: KMutableProperty0<String?>,
    val pauseControlPending: KMutableProperty0<Boolean>,
    val resumeControlPending: KMutableProperty0<Boolean>,
    val lastStoredPosition: () -> ArkluzLocationUpdate?,
    val persistActiveSession: () -> Unit,
    val updateNotification: (String) -> Unit,
    val ensureControlRetry: () -> Unit,
    val recordNetworkEvent: (event: String, fixTimestamp: Long?, queueSize: Int?) -> Unit,
)

/**
 * Queues and sends the pause, resume and pending start controls of [LiveTrackingService], and shows their sync status.
 * The service keeps the send mutex: callers of the `*Locked` functions must hold it.
 */
internal class LiveTrackingControlSender(
    context: Context,
    private val host: LiveTrackingControlSenderHost,
) : ContextWrapper(context) {
    private val arkluzClient get() = host.arkluzClient()
    private val uploader get() = host.uploader
    private val sendMutex get() = host.sendMutex
    private val isPaused get() = host.paused()
    private val isStopping get() = host.stopping()
    private var sentStart by host.sentStart
    private var dateId by host.dateId
    private var pauseControlPending by host.pauseControlPending
    private var resumeControlPending by host.resumeControlPending
    private val lastStoredPosition get() = host.lastStoredPosition()
    private val persistActiveSession get() = host.persistActiveSession
    private val updateNotification get() = host.updateNotification
    private val ensureControlRetry get() = host.ensureControlRetry
    private val recordNetworkEvent get() = host.recordNetworkEvent

    fun ensurePendingPause(position: ArkluzLocationUpdate) {
        if (!pauseControlPending || (!isPaused && !isStopping)) return
        val controls = LiveTrackingControlQueue.load(this)
        if (controls.lastOrNull()?.pause != true) {
            LiveTrackingControlQueue.enqueue(
                this,
                position.asStoredGpsPoint().copy(pause = true, dateId = dateId, pointId = null),
            )
            ensureControlRetry()
        }
        pauseControlPending = false
        persistActiveSession()
    }

    fun ensurePendingResume(position: ArkluzLocationUpdate) {
        val controls = LiveTrackingControlQueue.load(this)
        if (resumeControlPending) {
            if (controls.lastOrNull()?.resume != true) {
                LiveTrackingControlQueue.enqueue(
                    this,
                    position.asStoredGpsPoint().copy(resume = true, dateId = dateId, pointId = null),
                )
                ensureControlRetry()
            }
            resumeControlPending = false
            persistActiveSession()
        }
    }

    fun buildSessionControl(
        settings: LiveTrackingSettings,
        location: Location,
        pause: Boolean = false,
        resume: Boolean = false,
    ): ArkluzLocationUpdate =
        arkluzClient.buildLocationUpdate(
            settings = settings,
            location = location,
            start = false,
            stop = false,
            pause = pause,
            resume = resume,
            dateId = dateId,
        )

    suspend fun flushPendingSessionControls() {
        sendMutex.withLock {
            flushPendingSessionControlsLocked()
        }
    }

    suspend fun flushPendingSessionControlsLocked(): Int {
        lastStoredPosition?.let { position ->
            if (isPaused) {
                ensurePendingResume(position)
                ensurePendingPause(position)
            } else {
                ensurePendingPause(position)
                ensurePendingResume(position)
            }
        }
        var sentCount = 0
        while (!isStopping) {
            val update = LiveTrackingControlQueue.load(this).firstOrNull() ?: break
            if (update.start && sentStart) {
                LiveTrackingPositionQueue.acknowledge(this, update)
                LiveTrackingControlQueue.removeFirst(this)
            } else {
                sendPendingSessionControlLocked(update)
                sentCount += 1
            }
        }
        return sentCount
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun sendPendingSessionControlLocked(update: ArkluzLocationUpdate) {
        val updateToSend = with(uploader) { update.withRetainedSignal().withCurrentAlertSettings() }
        val queueSizeBefore = uploader.diagnosticPositionQueueSize()
        val result =
            try {
                uploader.sendTrackingUpdate(updateToSend, canSend = { !isStopping })
            } catch (error: Throwable) {
                LiveTrackingDiagnostics.recordLiveTrackingTransmission(
                    isCatchUp = false,
                    fixTimestampEpochMillis = updateToSend.epochMilliseconds,
                    fixAgeMillis = null,
                    gsmSignalPercent = updateToSend.gsmSignalPercent,
                    queueSizeBefore = queueSizeBefore,
                    queueSizeAfter = uploader.diagnosticPositionQueueSize(),
                    outcome = if (error.isRetryableArkluzFailure()) "network_retry" else "failed",
                )
                throw error
            }
        LiveTrackingDiagnostics.recordLiveTrackingTransmission(
            isCatchUp = false,
            fixTimestampEpochMillis = updateToSend.epochMilliseconds,
            fixAgeMillis = null,
            gsmSignalPercent = updateToSend.gsmSignalPercent,
            queueSizeBefore = queueSizeBefore,
            queueSizeAfter = uploader.diagnosticPositionQueueSize(),
            outcome = "success",
        )
        if (update.start) {
            sentStart = true
            result.dateId?.let { dateId = it }
            persistActiveSession()
            val remaining = LiveTrackingPositionQueue.acknowledge(this, update)
            recordNetworkEvent("startup_position_acknowledged", update.epochMilliseconds, remaining)
        }
        persistActiveSession()
        LiveTrackingControlQueue.removeFirst(this)
    }

    fun ArkluzLocationUpdate.withRetainedSignal(): ArkluzLocationUpdate {
        val retained =
            LiveTrackingPositionQueue.findSameFix(this@LiveTrackingControlSender, this)
                ?: return this
        return copy(gsmSignalPercent = retained.gsmSignalPercent)
    }

    fun updateControlSyncStatus() {
        if (isStopping) return
        val pendingControls = LiveTrackingControlQueue.load(this)
        val serverSyncPending = pendingControls.isNotEmpty()
        val queuedPositions = LiveTrackingPositionQueue.count(this)
        if (isPaused) {
            LiveTrackingSessionStore.setPaused(serverSyncPending)
            updateNotification(
                if (serverSyncPending) {
                    "Pause pending; a no-movement alert may still be sent"
                } else {
                    "Live tracking paused"
                },
            )
        } else if (pendingControls.any { it.start }) {
            LiveTrackingSessionStore.setStartPending()
            updateNotification("Waiting for network to start tracking")
        } else {
            LiveTrackingSessionStore.setActive(
                status =
                    if (queuedPositions > 0) {
                        "GPS stored for retry ($queuedPositions waiting)"
                    } else {
                        "Tracking active"
                    },
                serverSyncPending = serverSyncPending || queuedPositions > 0,
            )
            updateNotification(
                if (serverSyncPending) {
                    "Tracking active; Arkluz notification pending"
                } else if (queuedPositions > 0) {
                    "GPS stored for retry ($queuedPositions waiting)"
                } else {
                    "Live tracking active"
                },
            )
        }
    }
}
