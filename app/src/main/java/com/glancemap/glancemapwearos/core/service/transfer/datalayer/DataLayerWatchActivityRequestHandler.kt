package com.glancemap.glancemapwearos.core.service.transfer.datalayer

import android.util.Log
import com.glancemap.glancemapwearos.core.service.transfer.contract.TransferConstants
import com.glancemap.glancemapwearos.data.repository.WatchActivityPhoneSync
import com.glancemap.shared.transfer.WatchActivityListResult
import com.glancemap.shared.transfer.WatchActivitySyncCodec
import com.google.android.gms.wearable.MessageEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private const val TAG = "DataLayerActivityReq"

/** Answers the phone's activity list and send requests; see [WatchActivitySyncCodec] for the format. */
internal class DataLayerWatchActivityRequestHandler(
    private val scope: () -> CoroutineScope,
    private val sync: () -> WatchActivityPhoneSync,
    private val sendMessage: suspend (sourceNodeId: String, path: String, payload: ByteArray) -> Unit,
) {
    /** True when the message was an activity sync request and is handled. */
    fun handle(messageEvent: MessageEvent): Boolean =
        when (messageEvent.path) {
            TransferConstants.PATH_LIST_WATCH_ACTIVITIES -> {
                handleList(messageEvent)
                true
            }
            TransferConstants.PATH_SEND_WATCH_ACTIVITIES -> {
                val names = WatchActivitySyncCodec.decodeSendRequest(messageEvent.data)
                if (names == null) Log.w(TAG, "Invalid activity send request") else sync().send(names)
                true
            }
            else -> false
        }

    private fun handleList(messageEvent: MessageEvent) {
        val request =
            WatchActivitySyncCodec.decodeListRequest(messageEvent.data) ?: run {
                Log.w(TAG, "Invalid activity list request")
                return
            }
        val sync = sync()
        sync.autoImport = request.autoImport
        scope().launch(Dispatchers.IO) {
            val reply = WatchActivityListResult(request.requestId, sync.listActivities())
            runCatching {
                sendMessage(
                    messageEvent.sourceNodeId,
                    TransferConstants.PATH_LIST_WATCH_ACTIVITIES_RESULT,
                    WatchActivitySyncCodec.encodeListResult(reply),
                )
            }.onFailure { Log.d(TAG, "Activity list reply failed: ${it.message}") }
        }
    }
}
