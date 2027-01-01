package com.glancemap.glancemapcompanionapp.filepicker

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.transfer.GeneratedPhoneFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The files waiting for the user to pick where they go. */
private class PendingPhoneSave {
    var single by mutableStateOf<GeneratedPhoneFile?>(null)
    var folder by mutableStateOf<List<GeneratedPhoneFile>>(emptyList())
}

/**
 * Saves files made on the phone where the user picks: one file through a "save as" dialog, several into a
 * chosen folder.
 */
@Composable
internal fun rememberGeneratedFilesSaver(): (List<GeneratedPhoneFile>) -> Unit {
    val context = LocalContext.current
    val fileSaveTextResources = LocalResources.current
    val coroutineScope = rememberCoroutineScope()
    val pending = remember { PendingPhoneSave() }
    val saveSingleFileLauncher = rememberSaveSingleFileLauncher(pending, coroutineScope)
    val saveFolderLauncher = rememberSaveFolderLauncher(pending, coroutineScope)

    return remember(
        context,
        saveSingleFileLauncher,
        saveFolderLauncher,
    ) {
        { files ->
            when {
                files.isEmpty() -> {
                    Toast
                        .makeText(
                            context,
                            fileSaveTextResources.getString(R.string.phone_files_no_file_available_to_save),
                            Toast.LENGTH_SHORT,
                        ).show()
                }

                files.size == 1 -> {
                    val file = files.first()
                    pending.folder = emptyList()
                    pending.single = file
                    saveSingleFileLauncher.launch(file.fileName)
                }

                else -> {
                    pending.single = null
                    pending.folder = files
                    saveFolderLauncher.launch(null)
                }
            }
        }
    }
}

@Composable
private fun rememberSaveSingleFileLauncher(
    pending: PendingPhoneSave,
    coroutineScope: CoroutineScope,
): ManagedActivityResultLauncher<String, Uri?> {
    val context = LocalContext.current
    return rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*"),
    ) { destinationUri ->
        val pendingFile = pending.single
        pending.single = null
        if (destinationUri == null || pendingFile == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            val message =
                withContext(Dispatchers.IO) {
                    saveGeneratedFileToUri(
                        context = context,
                        source = pendingFile,
                        destinationUri = destinationUri,
                    )
                }
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }
}

@Composable
private fun rememberSaveFolderLauncher(
    pending: PendingPhoneSave,
    coroutineScope: CoroutineScope,
): ManagedActivityResultLauncher<Uri?, Uri?> {
    val context = LocalContext.current
    return rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri ->
        val pendingFiles = pending.folder
        pending.folder = emptyList()
        if (treeUri == null || pendingFiles.isEmpty()) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            val message =
                withContext(Dispatchers.IO) {
                    saveGeneratedFilesToTree(
                        context = context,
                        files = pendingFiles,
                        treeUri = treeUri,
                    )
                }
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }
}
