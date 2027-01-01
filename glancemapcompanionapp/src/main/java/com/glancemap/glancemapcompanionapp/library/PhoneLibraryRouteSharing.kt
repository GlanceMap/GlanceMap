package com.glancemap.glancemapcompanionapp.library

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.core.content.FileProvider
import com.glancemap.glancemapcompanionapp.MainActivityMobile
import com.glancemap.glancemapcompanionapp.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

internal const val GPX_MIME_TYPE = "application/gpx+xml"
private const val OPEN_DIRECTORY = "library-route-open"
private const val MAX_OPEN_NAME_LENGTH = 80
private val unsafeFileNameCharacters = Regex("""[\\/:*?"<>|\p{Cntrl}]""")

internal data class PhoneLibraryRouteSharing(
    val onShare: () -> Unit,
    val onOpenInOtherApp: () -> Unit,
    val onExport: () -> Unit,
)

internal fun phoneLibraryRouteExportName(title: String): String {
    val trimmed = title.trim().ifBlank { "route" }
    return if (trimmed.endsWith(".gpx", ignoreCase = true)) trimmed else "$trimmed.gpx"
}

/** The route's own name as a file name, because receiving apps often show it as the route name. */
internal fun phoneLibraryRouteOpenName(title: String): String {
    val exportName = phoneLibraryRouteExportName(title.replace(unsafeFileNameCharacters, "_"))
    val base = exportName.dropLast(".gpx".length).take(MAX_OPEN_NAME_LENGTH).trim()
    return "${base.ifBlank { "route" }}.gpx"
}

/** Registered outside the overflow menu, because the menu leaves composition before the save picker returns. */
@Composable
internal fun rememberLibraryRouteSharing(row: PhoneLibraryRowState): PhoneLibraryRouteSharing {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val exportLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(GPX_MIME_TYPE)) { destination ->
            if (destination == null) return@rememberLauncherForActivityResult
            scope.launch {
                val exported = exportLibraryRoute(context, row.resolveRouteUri(), destination)
                val message = if (exported) R.string.library_route_exported else R.string.library_route_export_failed
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        }
    return PhoneLibraryRouteSharing(
        onShare = {
            scope.launch {
                val uri = row.resolveRouteUri()
                if (uri == null) {
                    Toast.makeText(context, R.string.library_gpx_unavailable, Toast.LENGTH_SHORT).show()
                } else {
                    context.startActivity(libraryRouteShareIntent(context, uri))
                }
            }
        },
        onOpenInOtherApp = {
            scope.launch {
                val uri = row.resolveRouteUri()?.let { stageLibraryRouteForOpening(context, it, row.item.title) }
                if (uri == null) {
                    Toast.makeText(context, R.string.library_gpx_unavailable, Toast.LENGTH_SHORT).show()
                } else {
                    context.startActivity(libraryRouteOpenIntent(context, uri))
                }
            }
        },
        onExport = { exportLauncher.launch(phoneLibraryRouteExportName(row.item.title)) },
    )
}

@Composable
internal fun LibraryRouteShareItems(
    sharing: PhoneLibraryRouteSharing,
    onClose: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(stringResource(R.string.library_share_route)) },
        leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
        onClick = {
            onClose()
            sharing.onShare()
        },
        modifier = Modifier.testTag("library-gpx-share"),
    )
    DropdownMenuItem(
        text = { Text(stringResource(R.string.library_open_in_other_app)) },
        leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null) },
        onClick = {
            onClose()
            sharing.onOpenInOtherApp()
        },
        modifier = Modifier.testTag("library-gpx-open-other-app"),
    )
    DropdownMenuItem(
        text = { Text(stringResource(R.string.library_export_route)) },
        leadingIcon = { Icon(Icons.Default.FileDownload, contentDescription = null) },
        onClick = {
            onClose()
            sharing.onExport()
        },
        modifier = Modifier.testTag("library-gpx-export"),
    )
}

private suspend fun PhoneLibraryRowState.resolveRouteUri(): Uri? = item.resolveRouteUri(routeUri)

/** The file another app or a folder can be given; null when it is gone, or for a received GPX not in Routes yet. */
internal suspend fun PhoneLibraryItem.resolveRouteUri(routeUri: suspend (String) -> Uri?): Uri? =
    when (this) {
        is PhoneLibraryItem.Gpx -> routeUri(route.id)
        is PhoneLibraryItem.FolderGpx ->
            item.id
                .takeIf { it.startsWith("folder:") }
                ?.removePrefix("folder:")
                ?.let(Uri::parse)
        else -> null
    }

private fun libraryRouteShareIntent(
    context: Context,
    uri: Uri,
): Intent {
    val send =
        Intent(Intent.ACTION_SEND).apply {
            type = GPX_MIME_TYPE
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    return Intent.createChooser(send, context.getString(R.string.gpx_notification_share_gpx))
}

/**
 * Asks for an app that reads GPX, such as the one of another watch brand: those can import through "Open with"
 * without accepting a shared file. GlanceMap opens GPX files too, so it is left out of the list.
 */
internal fun libraryRouteOpenIntent(
    context: Context,
    uri: Uri,
): Intent {
    val view =
        Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, GPX_MIME_TYPE)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return Intent
        .createChooser(view, context.getString(R.string.library_open_in_other_app))
        .putExtra(
            Intent.EXTRA_EXCLUDE_COMPONENTS,
            arrayOf(ComponentName(context, MainActivityMobile::class.java)),
        )
}

/** Copies the route under its own name: Library files are stored by ID, and some apps only accept a `.gpx` path. */
internal suspend fun stageLibraryRouteForOpening(
    context: Context,
    source: Uri,
    title: String,
): Uri? {
    val target =
        withContext(Dispatchers.IO) {
            val directory = File(context.cacheDir, OPEN_DIRECTORY).apply { deleteRecursively() }
            directory.mkdirs()
            File(directory, phoneLibraryRouteOpenName(title))
        }
    if (!exportLibraryRoute(context, source, Uri.fromFile(target))) return null
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", target)
}

private suspend fun exportLibraryRoute(
    context: Context,
    source: Uri?,
    destination: Uri,
): Boolean =
    source != null &&
        withContext(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                resolver.openInputStream(source)?.use { input ->
                    resolver.openOutputStream(destination)?.use { output -> input.copyTo(output) }
                } != null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: IOException) {
                false
            } catch (_: SecurityException) {
                false
            }
        }
