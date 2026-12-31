package com.glancemap.glancemapcompanionapp.library

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.documentfile.provider.DocumentFile
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.filepicker.saveGeneratedFilesToTree
import com.glancemap.glancemapcompanionapp.transfer.GeneratedPhoneFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Share and Export for several routes. */
internal class PhoneLibrarySelectionSharing(
    val onShare: () -> Unit,
    val onExport: () -> Unit,
)

/** Registered outside the menu, because the menu leaves composition before the folder picker returns. */
@Composable
internal fun rememberLibrarySelectionSharing(
    items: List<PhoneLibraryItem>,
    actions: PhoneLibraryActions,
): PhoneLibrarySelectionSharing {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val unavailable = stringResource(R.string.library_gpx_unavailable)
    val toast = { message: String -> Toast.makeText(context, message, Toast.LENGTH_LONG).show() }
    // A route without a file is left out and said so; the others still go.
    val withFiles: suspend () -> List<GeneratedPhoneFile> = {
        val found = items.mapNotNull { item -> item.resolveRouteUri(actions.routeUri)?.let { item.title to it } }
        if (found.size < items.size) toast(unavailable)
        found.map { (title, uri) -> GeneratedPhoneFile(uri, title) }
    }
    val folderPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
            if (tree == null) return@rememberLauncherForActivityResult
            scope.launch {
                val files = withFiles()
                if (files.isEmpty()) return@launch
                val message =
                    withContext(Dispatchers.IO) {
                        val present = DocumentFile.fromTreeUri(context, tree)?.listFiles().orEmpty()
                        val taken = present.mapNotNullTo(HashSet()) { it.name }
                        val names = phoneLibraryRouteFreeNames(files.map(GeneratedPhoneFile::fileName), taken)
                        val renamed = files.zip(names) { file, name -> file.copy(fileName = name) }
                        saveGeneratedFilesToTree(context, renamed, tree)
                    }
                toast(message)
            }
        }
    return PhoneLibrarySelectionSharing(
        onShare = {
            scope.launch {
                val uris = withFiles().map(GeneratedPhoneFile::uri)
                if (uris.isNotEmpty()) context.startActivity(libraryRoutesShareIntent(context, uris))
            }
        },
        onExport = { folderPicker.launch(null) },
    )
}

/** Several routes for one app, which gets to read every file. */
internal fun libraryRoutesShareIntent(
    context: Context,
    uris: List<Uri>,
): Intent {
    val send =
        Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = GPX_MIME_TYPE
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
            clipData =
                ClipData.newRawUri(null, uris.first()).apply {
                    uris.drop(1).forEach { addItem(ClipData.Item(it)) }
                }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    return Intent.createChooser(send, context.getString(R.string.gpx_notification_share_gpx))
}

/** A file name for each title that is not in [taken] and not used twice, so an export never replaces a file. */
internal fun phoneLibraryRouteFreeNames(
    titles: List<String>,
    taken: Set<String>,
): List<String> {
    val used = taken.mapTo(HashSet(), String::lowercase)
    return titles.map { title ->
        val name = phoneLibraryRouteOpenName(title)
        val base = name.removeSuffix(".gpx")
        generateSequence(1) { it + 1 }
            .map { number -> if (number == 1) name else "$base ($number).gpx" }
            .first { used.add(it.lowercase()) }
    }
}
