package com.glancemap.glancemapcompanionapp.transfer

import android.net.Uri
import com.google.gson.annotations.SerializedName

data class WatchNode(
    val id: String,
    val displayName: String,
)

/** Stored as JSON; the one-letter names are what minified builds wrote before the names were fixed. */
data class FileTransferHistoryItem(
    @field:SerializedName(value = "id", alternate = ["a"])
    val id: Long,
    @field:SerializedName(value = "fileName", alternate = ["b"])
    val fileName: String,
    @field:SerializedName(value = "detail", alternate = ["c"])
    val detail: String,
    @field:SerializedName(value = "success", alternate = ["d"])
    val success: Boolean,
)

data class FileTransferUiState(
    val availableWatches: List<WatchNode> = emptyList(),
    val selectedWatch: WatchNode? = null,
    // ✅ Multi-file selection
    val selectedFileUris: List<Uri> = emptyList(),
    val selectedFileDisplayNames: List<String> = emptyList(),
    val statusMessage: String = "",
    val isTransferring: Boolean = false,
    // ✅ Pause/Resume UI state
    val isPaused: Boolean = false,
    val canResume: Boolean = false,
    val pauseReason: String = "",
    val progress: Float = 0f,
    val progressText: String = "",
    val history: List<FileTransferHistoryItem> = emptyList(),
)
