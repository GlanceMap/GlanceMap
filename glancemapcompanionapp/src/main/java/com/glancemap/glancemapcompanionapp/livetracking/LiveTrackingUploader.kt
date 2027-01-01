package com.glancemap.glancemapcompanionapp.livetracking

import android.content.Context
import android.content.ContextWrapper
import android.os.SystemClock
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture

/** What [LiveTrackingUploader] reads from the service. The lambdas read the service's current state on each use. */
internal data class LiveTrackingUploaderHost(
    val networkMonitor: () -> LiveTrackingNetworkMonitor,
    val arkluzClient: () -> ArkluzLiveTrackingClient,
    val retainedCycles: LiveTrackingRetainedCycles,
    val settings: () -> LiveTrackingSettings?,
    val stopping: () -> Boolean,
)

/**
 * Delivers live tracking updates for [LiveTrackingService] and replays stored positions. The service keeps the send
 * mutex: callers of the `*Locked` functions must hold it. The server's retry-after deadline is owned here.
 */
internal class LiveTrackingUploader(
    context: Context,
    private val host: LiveTrackingUploaderHost,
) : ContextWrapper(context) {
    private val networkMonitor get() = host.networkMonitor()
    private val arkluzClient get() = host.arkluzClient()
    private val retainedCycles get() = host.retainedCycles
    private val settings get() = host.settings()
    private val isStopping get() = host.stopping()

    @Volatile
    var retryNotBeforeElapsedMillis = 0L
        private set

    suspend fun sendTrackingUpdate(
        update: ArkluzLocationUpdate,
        context: LiveTrackingDiagnosticContext? = null,
        fixAgeMillis: Long? = diagnosticFixAgeMillis(update.epochMilliseconds),
        canSend: () -> Boolean = { true },
        batch: List<ArkluzLocationUpdate> = listOf(update),
    ): ArkluzServerResult {
        val queueSize = diagnosticPositionQueueSize()
        if (!networkMonitor.state.value.canAttemptUpload()) {
            LiveTrackingDiagnostics.recordLiveTrackingTransmission(
                isCatchUp = update.isCatchUp,
                fixTimestampEpochMillis = update.epochMilliseconds,
                fixAgeMillis = fixAgeMillis,
                gsmSignalPercent = update.gsmSignalPercent,
                queueSizeBefore = queueSize,
                queueSizeAfter = queueSize,
                outcome = "offline_skipped",
                context = context,
            )
            throw LiveTrackingOfflineException()
        }
        checkUploadRetryDelay()
        recordLiveTrackingDelivery(
            LiveTrackingDeliveryDiagnostic(
                "http_attempt",
                update.pointId,
                update.epochMilliseconds,
                context = context,
            ),
        )
        if (context != null) {
            LiveTrackingDiagnostics.recordLiveTrackingTransmission(
                isCatchUp = update.isCatchUp,
                fixTimestampEpochMillis = update.epochMilliseconds,
                fixAgeMillis = fixAgeMillis,
                gsmSignalPercent = update.gsmSignalPercent,
                queueSizeBefore = queueSize,
                queueSizeAfter = queueSize,
                outcome = "attempt",
                context = context,
            )
        }
        return try {
            arkluzClient.sendLocationBatch(batch, canSend)
        } catch (error: ArkluzHttpException) {
            error.retryAfterMillis?.let { delayMillis ->
                val now = SystemClock.elapsedRealtime()
                retryNotBeforeElapsedMillis = now + delayMillis.coerceAtMost(Long.MAX_VALUE - now)
            }
            throw error
        }
    }

    fun markFailedGpsTransmission(
        update: ArkluzLocationUpdate,
        error: Exception,
    ) {
        if (error.isArkluzTransportFailure() ||
            (error is LiveTrackingOfflineException && networkMonitor.isDisconnected())
        ) {
            LiveTrackingPositionQueue.markTransmissionFailed(this, update)
        }
    }

    private fun checkUploadRetryDelay() {
        val retryWait = retryNotBeforeElapsedMillis - SystemClock.elapsedRealtime()
        if (retryWait > 0L) throw ArkluzRetryDeferredException(retryWait)
    }

    // One JSON call per batch; points are acknowledged only after the whole batch succeeded.
    @Suppress("TooGenericExceptionCaught")
    private suspend fun replayStoredGpsBatchLocked(
        started: Long,
        queueSize: Int,
    ): Int {
        val stored = selectArkluzReplayBatch(LiveTrackingPositionQueue.load(this), retainedCycles::canReplay)
        if (stored.isEmpty()) return 0
        val batch = stored.map { it.asCatchUpPoint().withCurrentAlertSettings() }
        try {
            sendTrackingUpdate(batch.last(), canSend = { !isStopping }, batch = batch)
        } catch (error: Exception) {
            recordLiveTrackingDelivery(
                LiveTrackingDeliveryDiagnostic(
                    "replay_batch_failed_retained",
                    stored.first().pointId,
                    stored.first().epochMilliseconds,
                    count = stored.size,
                    failure = error.toLiveTrackingFailureCode(),
                ),
            )
            throw error
        }
        stored.forEach { LiveTrackingPositionQueue.acknowledge(this, it) }
        LiveTrackingDiagnostics.recordLiveTrackingTransmission(
            true,
            batch.last().epochMilliseconds,
            diagnosticFixAgeMillis(batch.last().epochMilliseconds),
            batch.last().gsmSignalPercent,
            queueSize,
            queueSize - stored.size,
            "success",
        )
        recordLiveTrackingDelivery(
            LiveTrackingDeliveryDiagnostic(
                "replay_pass",
                count = stored.size,
                durationMillis = SystemClock.elapsedRealtime() - started,
            ),
        )
        LiveTrackingDiagnostics.recordLiveTrackingCatchUpReplay(diagnosticPositionQueueSize() ?: 0)
        return stored.size
    }

    // A failed acknowledgement or request always leaves the historical point recoverable.
    @Suppress("TooGenericExceptionCaught")
    suspend fun replayStoredGpsPointsLocked(): Int {
        val started = SystemClock.elapsedRealtime()
        val queueSize = LiveTrackingPositionQueue.count(this)
        val next = LiveTrackingPositionQueue.firstMatching(this, retainedCycles::canReplay)
        if (next != null && usesArkluzJsonBatch(next.trackingUrl)) return replayStoredGpsBatchLocked(started, queueSize)
        val replayed =
            replayOneLiveTrackingPosition(
                listOfNotNull(next),
                canReplay = retainedCycles::canReplay,
                send = { stored ->
                    val update = stored.asCatchUpPoint().withCurrentAlertSettings()
                    try {
                        sendTrackingUpdate(update, canSend = { !isStopping })
                        LiveTrackingDiagnostics.recordLiveTrackingTransmission(
                            true,
                            update.epochMilliseconds,
                            diagnosticFixAgeMillis(update.epochMilliseconds),
                            update.gsmSignalPercent,
                            queueSize,
                            queueSize - 1,
                            "success",
                        )
                    } catch (error: Exception) {
                        recordLiveTrackingDelivery(
                            LiveTrackingDeliveryDiagnostic(
                                "replay_failed_retained",
                                stored.pointId,
                                stored.epochMilliseconds,
                                failure = error.toLiveTrackingFailureCode(),
                            ),
                        )
                        throw error
                    }
                },
                acknowledge = { LiveTrackingPositionQueue.acknowledge(this, it) },
            )
        recordLiveTrackingDelivery(
            LiveTrackingDeliveryDiagnostic(
                "replay_pass",
                count = if (replayed) 1 else 0,
                durationMillis = SystemClock.elapsedRealtime() - started,
            ),
        )
        if (replayed) LiveTrackingDiagnostics.recordLiveTrackingCatchUpReplay(diagnosticPositionQueueSize() ?: 0)
        return if (replayed) 1 else 0
    }

    fun ArkluzLocationUpdate.withCurrentAlertSettings(): ArkluzLocationUpdate {
        val activeSettings = settings ?: return this
        return copy(
            notificationEmails = activeSettings.notificationEmails,
            alertEmails = activeSettings.alertEmails,
            stuckAlarmMinutes = activeSettings.stuckAlarmMinutes,
        )
    }

    fun diagnosticPositionQueueSize(): Int? =
        if (PhoneDebugCapture.isActive()) {
            LiveTrackingPositionQueue.count(this)
        } else {
            null
        }

    fun diagnosticFixAgeMillis(epochMilliseconds: Long): Long? {
        if (!PhoneDebugCapture.isActive() || epochMilliseconds <= 0L) return null
        return (System.currentTimeMillis() - epochMilliseconds).takeIf { it >= 0L }
    }
}
