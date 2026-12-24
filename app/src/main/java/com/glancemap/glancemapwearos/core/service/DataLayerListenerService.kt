package com.glancemap.glancemapwearos.core.service

import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.annotation.RequiresApi
import com.glancemap.glancemapwearos.GlanceMapWearApp
import com.glancemap.glancemapwearos.core.service.diagnostics.DataLayerEventContext
import com.glancemap.glancemapwearos.core.service.diagnostics.DebugTelemetry
import com.glancemap.glancemapwearos.core.service.diagnostics.EnergyDiagnostics
import com.glancemap.glancemapwearos.core.service.diagnostics.ScreenOffActivityDiagnostics
import com.glancemap.glancemapwearos.core.service.diagnostics.TransferDiagnostics
import com.glancemap.glancemapwearos.core.service.transfer.contract.TransferConstants
import com.glancemap.glancemapwearos.core.service.transfer.datalayer.ChannelTransferAdmissionGate
import com.glancemap.glancemapwearos.core.service.transfer.datalayer.ChannelTransferHandoff
import com.glancemap.glancemapwearos.core.service.transfer.datalayer.ChannelTransferHandoffRegistry
import com.glancemap.glancemapwearos.core.service.transfer.datalayer.DataLayerHandlers
import com.glancemap.glancemapwearos.core.service.transfer.datalayer.parseChannelPath
import com.glancemap.glancemapwearos.core.service.transfer.notifications.FGS_DATA_SYNC_TIMEOUT
import com.glancemap.glancemapwearos.core.service.transfer.notifications.NotificationHelper
import com.glancemap.glancemapwearos.core.service.transfer.notifications.foregroundStartFailureDetail
import com.glancemap.glancemapwearos.core.service.transfer.runtime.ForegroundTransferSessionOwner
import com.glancemap.glancemapwearos.core.service.transfer.runtime.TransferLockManager
import com.glancemap.glancemapwearos.core.service.transfer.runtime.TransferTerminalOutcome
import com.glancemap.glancemapwearos.core.service.transfer.storage.WatchFileOps
import com.glancemap.glancemapwearos.data.repository.WatchDataLayerRepository
import com.glancemap.glancemapwearos.presentation.features.navigate.activehike.WatchLiveHikeSyncPreferences
import com.glancemap.glancemapwearos.presentation.features.navigate.activehike.currentActiveHikeSnapshot
import com.glancemap.glancemapwearos.presentation.features.navigate.activehike.watchDashboardSettings
import com.glancemap.glancemapwearos.presentation.features.navigate.activehike.withRequestDashboard
import com.glancemap.shared.transfer.ActiveHikeSnapshotCodec
import com.glancemap.shared.transfer.LiveHikeSyncSettingsCodec
import com.glancemap.shared.transfer.TransferDataLayerContract
import com.google.android.gms.wearable.ChannelClient
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Node
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.InputStream
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

class DataLayerListenerService : WearableListenerService() {
    private val app by lazy { application as GlanceMapWearApp }
    private val lockManager by lazy { TransferLockManager(this) }
    private val transferSessionState by lazy { app.transferSessionState }
    private val serviceInstanceId = Integer.toHexString(System.identityHashCode(this))
    private val createdAtElapsedMs = SystemClock.elapsedRealtime()
    private val messageCallbackCount = AtomicLong()
    private val channelOpenedCallbackCount = AtomicLong()
    private val peerConnectedCallbackCount = AtomicLong()
    private val peerDisconnectedCallbackCount = AtomicLong()

    private val notificationHelper by lazy { NotificationHelper(this) }
    private val dataLayerRepository by lazy { WatchDataLayerRepository(this) }

    private val transferMutex get() = transferSessionState.transferMutex
    private val channelAdmissionGate by lazy { ChannelTransferAdmissionGate(transferMutex) }

    private val fileOps by lazy { WatchFileOps(app) }

    private val handlers by lazy {
        DataLayerHandlers(
            service = this,
            notificationHelper = notificationHelper,
            fileOps = fileOps,
            transferMutex = transferMutex,
            sessionState = transferSessionState,
            sendStatus = dataLayerRepository::sendStatus,
            sendAck = dataLayerRepository::sendAck,
            sendMessage = dataLayerRepository::sendMessage,
        )
    }

    private val foregroundSessions = ForegroundTransferSessionOwner()
    private val foregroundStartId = AtomicInteger(NO_START_ID)

    override fun onCreate() {
        super.onCreate()
        if (DebugTelemetry.isEnabled()) {
            TransferDiagnostics.log("Service", "Created instance=$serviceInstanceId")
        }
    }

    override fun onMessageReceived(messageEvent: MessageEvent) {
        super.onMessageReceived(messageEvent)
        if (DebugTelemetry.isEnabled()) {
            messageCallbackCount.incrementAndGet()
            recordFullDataLayerEvent(type = "Message", path = messageEvent.path)
        }
        ScreenOffActivityDiagnostics.dataLayer.recordMessage()
        when (messageEvent.path) {
            TransferDataLayerContract.PATH_LIVE_HIKE_SYNC_SETTINGS -> updateLiveHikeSync(messageEvent.data)
            TransferDataLayerContract.PATH_ACTIVE_HIKE_SNAPSHOT_REQUEST ->
                replyWithActiveHikeSnapshot(messageEvent.sourceNodeId)
            else -> handlers.handleMessage(messageEvent)
        }
    }

    private fun updateLiveHikeSync(payload: ByteArray) {
        val enabled = LiveHikeSyncSettingsCodec.decode(payload)
        if (enabled == null) {
            Log.w(TAG, "Ignoring malformed Live Hike sync setting")
        } else {
            WatchLiveHikeSyncPreferences.setEnabled(applicationContext, enabled)
        }
    }

    /** Single attempt: the phone asks again while it shows the state, so a lost reply needs no retry. */
    private fun replyWithActiveHikeSnapshot(nodeId: String) {
        if (!WatchLiveHikeSyncPreferences.isEnabled(applicationContext)) return
        val container = app.container
        container.lastActiveHikeRequestElapsedMillis = SystemClock.elapsedRealtime()
        val snapshot = container.currentActiveHikeSnapshot() ?: return
        val messageClient = Wearable.getMessageClient(applicationContext)
        app.applicationScope.launch(Dispatchers.Default) {
            val settings = container.settingsRepository.watchDashboardSettings()
            val payload = ActiveHikeSnapshotCodec.encode(container.withRequestDashboard(snapshot, settings))
            messageClient
                .sendMessage(nodeId, TransferDataLayerContract.PATH_ACTIVE_HIKE_SNAPSHOT, payload)
                .addOnFailureListener { error ->
                    Log.d(TAG, "Active-hike snapshot reply failed: ${error.message}")
                }
        }
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        foregroundStartId.set(startId)
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onChannelOpened(channel: ChannelClient.Channel) {
        super.onChannelOpened(channel)
        if (DebugTelemetry.isEnabled()) {
            channelOpenedCallbackCount.incrementAndGet()
            recordFullDataLayerEvent(type = "ChannelOpened", path = channel.path)
        }
        ScreenOffActivityDiagnostics.dataLayer.recordChannelOpened()
        if (channel.path.startsWith(TransferConstants.CHANNEL_PREFIX)) {
            parseChannelPath(channel.path)?.first?.let { transferId ->
                val prewarmMetadata = handlers.popChannelMetadata(transferId)
                val handoff =
                    ChannelTransferHandoff(
                        channel = channel,
                        expectedChecksum = prewarmMetadata?.expectedChecksum,
                        expectedSize = prewarmMetadata?.expectedSize,
                    )
                if (!ChannelTransferHandoffRegistry.offer(transferId, handoff)) {
                    sendChannelHandoffFailure(channel, transferId, "CHANNEL_HANDOFF_ALREADY_PENDING")
                } else {
                    startChannelTransfer(channel, transferId, channel.nodeId)
                }
            }
        }
    }

    @Suppress("TooGenericExceptionCaught") // Android start APIs use API-level-specific RuntimeException subclasses.
    private fun startChannelTransfer(
        channel: ChannelClient.Channel,
        transferId: String,
        sourceNodeId: String,
    ) {
        app.applicationScope.launch(Dispatchers.IO) {
            val admissionOwner = channelAdmissionGate.acquire()
            if (!ChannelTransferHandoffRegistry.offerAdmission(transferId, admissionOwner)) {
                channelAdmissionGate.release(admissionOwner)
                ChannelTransferHandoffRegistry.remove(transferId)
                sendChannelHandoffFailure(channel, transferId, "CHANNEL_HANDOFF_ADMISSION_FAILED")
                return@launch
            }
            try {
                ChannelTransferForegroundService.startTransfer(this@DataLayerListenerService, transferId, sourceNodeId)
                TransferDiagnostics.log("Channel", "event=handoff_started id=$transferId")
            } catch (error: RuntimeException) {
                ChannelTransferHandoffRegistry.removeAdmission(transferId)
                channelAdmissionGate.release(admissionOwner)
                ChannelTransferHandoffRegistry.remove(transferId)
                val detail = foregroundStartFailureDetail(error.javaClass.name, Build.VERSION.SDK_INT, error.message)
                TransferDiagnostics.error("Channel", "event=handoff_failed id=$transferId detail=$detail", error)
                sendChannelHandoffFailure(channel, transferId, detail)
            }
        }
    }

    private fun sendChannelHandoffFailure(
        channel: ChannelClient.Channel,
        transferId: String,
        detail: String,
    ) {
        runCatching { Wearable.getChannelClient(this).close(channel) }
        app.applicationScope.launch(Dispatchers.IO) {
            runCatching { dataLayerRepository.sendAck(channel.nodeId, transferId, "ERROR", detail) }
                .onFailure { Log.e(TAG, "Channel handoff ACK failed: ${it.message}", it) }
        }
    }

    override fun onDestroy() {
        if (DebugTelemetry.isEnabled()) {
            val activeTransferId = transferSessionState.activeTransferId().orEmpty()
            val lifetimeMs = SystemClock.elapsedRealtime() - createdAtElapsedMs
            TransferDiagnostics.warn(
                "Service",
                "Destroy instance=$serviceInstanceId lifetimeMs=$lifetimeMs " +
                    "messages=${messageCallbackCount.get()} channels=${channelOpenedCallbackCount.get()} " +
                    "peerConnect=${peerConnectedCallbackCount.get()} " +
                    "peerDisconnect=${peerDisconnectedCallbackCount.get()} " +
                    "activeTransferId=$activeTransferId",
            )
        }
        foregroundSessions.all().forEach { active ->
            active.job.cancel(CancellationException("Data layer service destroyed"))
            if (active.terminalState.tryClaim(TransferTerminalOutcome.CANCELLED)) {
                sendTerminalAfterCleanup(active, "CANCELLED", "ERROR", "Cancelled")
            }
            runCatching { notificationHelper.stopForeground(active.notificationId) }
        }
        super.onDestroy()
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    override fun onTimeout(
        startId: Int,
        fgsType: Int,
    ) {
        super.onTimeout(startId, fgsType)
        if (fgsType and ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC == 0) return

        val activeForStartId = foregroundSessions.activeForStartId(startId)
        val active = foregroundSessions.claim(startId, TransferTerminalOutcome.TIMEOUT)
        if (active == null) {
            val current = foregroundSessions.all().firstOrNull()
            val reason =
                if (activeForStartId == null && current != null && current.startId != startId) {
                    "stale_start_id"
                } else {
                    "terminal_already_claimed"
                }
            TransferDiagnostics.warn(
                "Service",
                "event=timeout_ignored reason=$reason timeoutStartId=$startId " +
                    "currentStartId=${current?.startId ?: "na"} " +
                    "transferId=${current?.transferId ?: activeForStartId?.transferId.orEmpty()} " +
                    "existing=${activeForStartId?.terminalState?.current() ?: "na"}",
            )
            return
        }
        TransferDiagnostics.warn(
            "Service",
            "event=fgs_timeout startId=$startId transferId=${active.transferId} " +
                "file=${active.fileName} fgsType=dataSync sdk=${Build.VERSION.SDK_INT}",
        )
        sendTerminalAfterCleanup(active, "ERROR", "ERROR", FGS_DATA_SYNC_TIMEOUT)
        active.job.cancel(CancellationException(FGS_DATA_SYNC_TIMEOUT))
        runCatching { notificationHelper.stopForeground(active.notificationId) }
        stopSelf(startId)
    }

    // ---------- used by handlers/strategies ----------

    fun appScope() = app.applicationScope

    internal fun onTransferStarted() {
        app.container.syncManager.onTransferStarted()
    }

    internal fun onTransferFinished() {
        app.container.syncManager.onTransferFinished()
    }

    /**
     * ✅ IMPORTANT: resumeOffset has a DEFAULT so old call sites compile.
     */
    @Suppress("LongParameterList")
    internal suspend fun saveFile(
        fileName: String,
        inputStream: InputStream,
        expectedSize: Long? = null,
        resumeOffset: Long = 0L,
        keepPartialOnFailure: Boolean = false,
        computeSha256: Boolean = true,
        diagnosticContext: String? = null,
        onProgress: (Long) -> Unit,
    ): String? =
        fileOps.saveFile(
            fileName = fileName,
            inputStream = inputStream,
            expectedSize = expectedSize,
            resumeOffset = resumeOffset,
            keepPartialOnFailure = keepPartialOnFailure,
            computeSha256 = computeSha256,
            diagnosticContext = diagnosticContext,
            onProgress = onProgress,
        )

    fun getPartialSize(fileName: String): Long = fileOps.getPartialSize(fileName)

    fun deletePartial(fileName: String): Boolean = fileOps.deletePartial(fileName)

    fun truncatePartial(
        fileName: String,
        expectedSize: Long,
    ): Boolean = fileOps.truncatePartial(fileName, expectedSize)

    fun computePartialFileSha256(fileName: String): String? = fileOps.computePartialFileSha256(fileName)

    suspend fun promotePartialToFinal(fileName: String): Boolean = fileOps.promotePartialToFinal(fileName)

    suspend fun deleteByName(fileName: String) {
        fileOps.deleteByName(fileName)
    }

    fun computeFinalFileSha256(fileName: String): String? = fileOps.computeFinalFileSha256(fileName)

    // ---------- Locks ----------

    fun acquireWakeLock(
        tag: String,
        timeoutMs: Long,
    ): PowerManager.WakeLock = lockManager.acquireWakeLock(tag, timeoutMs)

    fun releaseWakeLock(wakeLock: PowerManager.WakeLock) {
        lockManager.releaseWakeLock(wakeLock)
    }

    fun holdPrewarmWakeLock(
        reason: String,
        timeoutMs: Long,
    ) {
        app.transferPrewarmHoldManager.hold(reason, timeoutMs)
    }

    fun releasePrewarmWakeLock(reason: String) {
        app.transferPrewarmHoldManager.release(reason)
    }

    fun acquireWifiLock(tag: String): WifiManager.WifiLock = lockManager.acquireWifiLock(tag)

    fun releaseWifiLock(wifiLock: WifiManager.WifiLock) {
        lockManager.releaseWifiLock(wifiLock)
    }

    internal fun beginForegroundTransfer(
        transferId: String,
        fileName: String,
        sourceNodeId: String,
        notificationId: Int,
        job: Job,
    ) {
        val startId = foregroundStartId.get()
        if (startId == NO_START_ID) {
            TransferDiagnostics.warn(
                "Service",
                "Foreground transfer has no service startId transferId=$transferId",
            )
        }
        foregroundSessions.begin(
            startId = startId,
            transferId = transferId,
            fileName = fileName,
            sourceNodeId = sourceNodeId,
            notificationId = notificationId,
            job = job,
        )
    }

    internal fun endForegroundTransfer(transferId: String) {
        foregroundSessions.activeForTransferId(transferId)?.let {
            foregroundSessions.end(it.startId, transferId)
        }
    }

    internal fun claimForegroundTransfer(
        transferId: String,
        outcome: TransferTerminalOutcome,
    ): Boolean = foregroundSessions.claimForTransferId(transferId, outcome)

    internal fun foregroundTransferOutcome(transferId: String): TransferTerminalOutcome? =
        foregroundSessions
            .outcomeForTransferId(transferId)

    private fun sendTerminalAfterCleanup(
        active: ForegroundTransferSessionOwner.Session,
        phase: String,
        ackStatus: String,
        detail: String,
    ) {
        active.job.invokeOnCompletion {
            app.applicationScope.launch(Dispatchers.IO) {
                TransferDiagnostics.log(
                    "Service",
                    "event=cleanup_complete transferId=${active.transferId}",
                )
                runCatching {
                    dataLayerRepository.sendStatus(active.sourceNodeId, active.transferId, phase, detail)
                }
                runCatching {
                    dataLayerRepository.sendAck(active.sourceNodeId, active.transferId, ackStatus, detail)
                }
            }
        }
    }

    // ---------- Peer logs ----------

    override fun onPeerConnected(peer: Node) {
        super.onPeerConnected(peer)
        if (DebugTelemetry.isEnabled()) {
            peerConnectedCallbackCount.incrementAndGet()
            recordFullDataLayerEvent(type = "Connected")
            Log.d(TAG, "📡 Peer connected: ${peer.displayName}")
            EnergyDiagnostics.recordEvent(
                reason = "peer_connected",
                detail = "name=${peer.displayName}",
            )
        }
        ScreenOffActivityDiagnostics.dataLayer.recordPeerConnected()
    }

    override fun onPeerDisconnected(peer: Node) {
        super.onPeerDisconnected(peer)
        if (DebugTelemetry.isEnabled()) {
            peerDisconnectedCallbackCount.incrementAndGet()
            recordFullDataLayerEvent(type = "Disconnected")
            Log.d(TAG, "📡 Peer disconnected: ${peer.displayName}")
            EnergyDiagnostics.recordEvent(
                reason = "peer_disconnected",
                detail = "name=${peer.displayName}",
            )
        }
        ScreenOffActivityDiagnostics.dataLayer.recordPeerDisconnected()
    }

    private fun recordFullDataLayerEvent(
        type: String,
        path: String? = null,
    ) {
        if (!DebugTelemetry.isEnabled()) return

        val activeTransferId = transferSessionState.activeTransferId()
        val displayInteractive = getSystemService(PowerManager::class.java)?.isInteractive
        ScreenOffActivityDiagnostics.dataLayer.recordLastEvent(
            DataLayerEventContext(
                type = type,
                path = path,
                displayInteractive = displayInteractive,
                transferActive = activeTransferId != null,
                activeTransferId = activeTransferId,
            ),
        )
        TransferDiagnostics.log(
            if (type == "Connected" || type == "Disconnected") "Peer" else "Service",
            "$type${path?.let { " path=$it" }.orEmpty()} interactive=${displayInteractive ?: "na"} " +
                "transferActive=${activeTransferId != null} activeTransferId=${activeTransferId.orEmpty()}",
        )
    }

    companion object {
        private const val TAG = "DataLayerListener"
        private const val NO_START_ID = -1
    }
}
