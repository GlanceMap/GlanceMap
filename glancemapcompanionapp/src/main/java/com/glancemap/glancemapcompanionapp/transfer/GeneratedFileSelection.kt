package com.glancemap.glancemapcompanionapp.transfer

import android.net.Uri
import com.glancemap.glancemapcompanionapp.FileTransferUiState
import com.glancemap.glancemapcompanionapp.R

/**
 * Why a job that generates files for the transfer selection (POI import, routing download) cannot start now, as a
 * string resource, or null when it can: one of the same kind is already running, or a transfer is running or paused.
 */
internal fun generatedFileJobBlockedMessageRes(
    isAlreadyRunning: Boolean,
    transferState: FileTransferUiState,
    alreadyRunningMessageRes: Int,
): Int? =
    when {
        isAlreadyRunning -> alreadyRunningMessageRes
        transferState.isTransferring || transferState.isPaused ->
            R.string.phone_files_transfer_in_progress_please_wait_or_cancel
        else -> null
    }

/** Selection after adding generated files: existing order first, duplicates dropped by URI string. */
internal fun mergedSelection(
    existing: List<Uri>,
    added: List<Uri>,
): List<Uri> = (existing + added).distinctBy { it.toString() }
