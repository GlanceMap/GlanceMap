package com.glancemap.glancemapcompanionapp.transfer.service.internal

import android.content.Context
import android.net.Uri
import com.glancemap.glancemapcompanionapp.transfer.FileExistenceChecker
import com.glancemap.glancemapcompanionapp.transfer.WatchFileDeleteRequester
import com.glancemap.glancemapcompanionapp.transfer.files.TransferFiles

/** Files of a batch split by whether they are sent or skipped because the watch already has them. */
internal data class PreflightResult(
    val conflicts: List<FileItem>,
    val toTransfer: List<FileItem>,
)

/**
 * Reads the batch's files and asks the watch which already exist, before `BatchTransferRunner` sends anything. A file
 * the watch has is still sent when it may be replaced, or when it is a POI file this app generated and the watch
 * deleted it first.
 */
internal class BatchTransferPreflight(
    private val context: Context,
    private val existenceChecker: FileExistenceChecker,
    private val deleteRequester: WatchFileDeleteRequester,
) {
    suspend fun buildFileItems(fileUris: List<Uri>): List<FileItem> {
        val items = mutableListOf<FileItem>()
        for (uri in fileUris) {
            val details =
                checkNotNull(TransferFiles.getTransferFileDetails(context, uri)) { "Could not read file details" }

            val (rawName, size) = details
            val name = rawName.ifBlank { "file.bin" }

            val okType = isSupportedTransferFileName(name)
            check(okType) { "Unsupported file type: $name" }

            items.add(FileItem(uri = uri, displayName = name, size = size))
        }
        return items
    }

    suspend fun filterExistingFiles(
        nodeId: String,
        items: List<FileItem>,
    ): PreflightResult {
        val existsResults =
            checkNotNull(
                existenceChecker
                    .checkBatch(
                        nodeId = nodeId,
                        fileNames = items.map { it.displayName },
                    )?.takeIf { it.size == items.size },
            ) { "Could not verify existing files. The watch did not answer in time." }

        val conflicts = mutableListOf<FileItem>()
        val toTransfer = mutableListOf<FileItem>()

        for ((index, item) in items.withIndex()) {
            val transfer =
                existsResults[index] == false ||
                    isReplaceableTransferFileName(item.displayName) ||
                    (shouldDeleteBeforeTransfer(item) && deleteRequester.delete(nodeId, item.displayName) == true)
            if (transfer) toTransfer += item else conflicts += item
        }
        return PreflightResult(conflicts = conflicts, toTransfer = toTransfer)
    }

    private fun shouldDeleteBeforeTransfer(item: FileItem): Boolean {
        if (!item.displayName.endsWith(".poi", ignoreCase = true)) return false
        val authority = item.uri.authority.orEmpty()
        return authority == "${context.packageName}.fileprovider"
    }
}
