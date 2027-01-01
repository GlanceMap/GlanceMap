package com.glancemap.glancemapcompanionapp.transfer

import android.content.Context
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneTransferDiagnostics
import com.glancemap.glancemapcompanionapp.transfer.datalayer.DataLayerPaths
import com.glancemap.shared.transfer.WatchActivityEntry
import com.glancemap.shared.transfer.WatchActivityListRequest
import com.glancemap.shared.transfer.WatchActivityListResult
import com.glancemap.shared.transfer.WatchActivitySyncCodec
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.Node
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** One paired watch, the recordings it listed and the checksums of its other GPX files. */
internal data class WatchActivityWatch(
    val id: String,
    val name: String,
    val activities: List<WatchActivityEntry>,
    val routeSha256s: Set<String> = emptySet(),
)

/**
 * Asks the watches which recordings they hold and which to send, outside the file transfer service.
 *
 * Imports arrive through [WatchGpxExportListenerService], which already verifies, imports and
 * deduplicates watch files, so this client only lists and requests.
 */
internal class WatchActivitySyncClient(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val messageClient by lazy { Wearable.getMessageClient(appContext) }

    sealed interface ListResult {
        /** Every watch that answered, nearby ones first. */
        data class Success(
            val watches: List<WatchActivityWatch>,
        ) : ListResult

        data object NoWatch : ListResult

        data object Failed : ListResult
    }

    /**
     * Lists every reachable watch at once, so a second paired watch is never left out. The watches
     * that do not answer in time are left out; [ListResult.Failed] only when none answered.
     */
    suspend fun list(autoImport: Boolean): ListResult {
        val nodes = reachableWatches()
        PhoneTransferDiagnostics.log(LOG, "list asked watches=${nodes.size} auto=$autoImport")
        if (nodes.isEmpty()) return ListResult.NoWatch
        val replies = nodes.associate { UUID.randomUUID().toString() to CompletableDeferred<WatchActivityListResult>() }
        // Why a watch's reply was not used, by watch, so a timeout can say what did arrive.
        val ignored = ConcurrentHashMap<String, String>()
        val listener =
            MessageClient.OnMessageReceivedListener { event ->
                if (event.path != DataLayerPaths.PATH_LIST_WATCH_ACTIVITIES_RESULT) return@OnMessageReceivedListener
                val result = WatchActivitySyncCodec.decodeListResult(event.data)
                val reply = result?.let { replies[it.requestId] }
                if (reply != null) {
                    reply.complete(result)
                } else {
                    ignored[event.sourceNodeId] = ignoredListReplyReason(result, event.data.size)
                }
            }
        val watches =
            try {
                messageClient.addListener(listener).await()
                coroutineScope {
                    nodes
                        .zip(replies.entries)
                        .map { (node, reply) ->
                            async { listOne(node, reply.key, reply.value, autoImport) { ignored[node.id] } }
                        }.awaitAll()
                        .filterNotNull()
                }
            } finally {
                runCatching { messageClient.removeListener(listener) }
            }
        return if (watches.isEmpty()) ListResult.Failed else ListResult.Success(watches)
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun listOne(
        node: Node,
        requestId: String,
        reply: CompletableDeferred<WatchActivityListResult>,
        autoImport: Boolean,
        ignoredReply: () -> String?,
    ): WatchActivityWatch? =
        try {
            messageClient
                .sendMessage(
                    node.id,
                    DataLayerPaths.PATH_LIST_WATCH_ACTIVITIES,
                    WatchActivitySyncCodec.encodeListRequest(WatchActivityListRequest(requestId, autoImport)),
                ).await()
            val result = withTimeoutOrNull(LIST_TIMEOUT_MS) { reply.await() }
            val watch = node.id.take(ID_CHARS)
            if (result != null) {
                val counts = "activities=${result.activities.size} routes=${result.routeSha256s.size}"
                PhoneTransferDiagnostics.log(LOG, "list reply watch=$watch $counts")
            } else {
                PhoneTransferDiagnostics.warn(LOG, listTimeoutMessage(watch, ignoredReply()))
            }
            result?.let { WatchActivityWatch(node.id, node.displayName, it.activities, it.routeSha256s.toSet()) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            val watch = node.id.take(ID_CHARS)
            PhoneTransferDiagnostics.warn(LOG, "list failed watch=$watch ${error.javaClass.simpleName}")
            null
        }

    /** Asks one watch to send these files; false when it could not be reached. */
    @Suppress("TooGenericExceptionCaught")
    suspend fun requestSend(
        watchId: String,
        fileNames: List<String>,
    ): Boolean =
        fileNames.isEmpty() ||
            try {
                messageClient
                    .sendMessage(
                        watchId,
                        DataLayerPaths.PATH_SEND_WATCH_ACTIVITIES,
                        WatchActivitySyncCodec.encodeSendRequest(fileNames),
                    ).await()
                PhoneTransferDiagnostics.log(LOG, "send asked watch=${watchId.take(ID_CHARS)} files=${fileNames.size}")
                true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                val watch = watchId.take(ID_CHARS)
                PhoneTransferDiagnostics.warn(LOG, "send failed watch=$watch ${error.javaClass.simpleName}")
                false
            }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun reachableWatches(): List<Node> =
        try {
            Wearable
                .getCapabilityClient(appContext)
                .getCapability(DataLayerPaths.WEAR_CAPABILITY, CapabilityClient.FILTER_REACHABLE)
                .await()
                .nodes
                .sortedWith(compareByDescending(Node::isNearby).thenBy(Node::getDisplayName))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            emptyList()
        }

    private companion object {
        const val LOG = "WatchActivitySync"
        const val ID_CHARS = 8
    }
}

/** Why a reply on the list result path was not used: an older or newer format, or a reply to another request. */
internal fun ignoredListReplyReason(
    decoded: WatchActivityListResult?,
    bytes: Int,
): String = if (decoded == null) "undecodable_reply bytes=$bytes" else "other_request"

/**
 * The timeout line. `no_reply` means nothing came back on the result path at all: the watch build does not
 * answer this request, its reply failed to send (over the Data Layer message limit before the 96 KiB cap), or
 * it took longer than the wait.
 */
internal fun listTimeoutMessage(
    watch: String,
    ignoredReply: String?,
): String = "list reply watch=$watch timeout reason=${ignoredReply ?: "no_reply"} waitedMs=$LIST_TIMEOUT_MS"

// The first list reads and checksums every recording on the watch.
private const val LIST_TIMEOUT_MS = 20_000L
