package com.glancemap.glancemapcompanionapp.map.source

import android.net.Uri
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable

internal data class PhoneMapFilePickerHandlers(
    val map: (Uri) -> Unit,
    val elevationFiles: (List<Uri>) -> Unit,
    val elevationFolder: (Uri) -> Unit,
    val routingFolder: (Uri) -> Unit,
    val mapFolder: (Uri) -> Unit,
    val gpxFolder: (Uri) -> Unit,
)

internal data class PhoneMapFilePickers(
    val map: ManagedActivityResultLauncher<Array<String>, Uri?>,
    val elevationFiles: ManagedActivityResultLauncher<Array<String>, List<Uri>>,
    val elevationFolder: ManagedActivityResultLauncher<Uri?, Uri?>,
    val routingFolder: ManagedActivityResultLauncher<Uri?, Uri?>,
    val mapFolder: ManagedActivityResultLauncher<Uri?, Uri?>,
    val gpxFolder: ManagedActivityResultLauncher<Uri?, Uri?>,
)

@Composable
internal fun rememberPhoneMapFilePickers(handlers: PhoneMapFilePickerHandlers): PhoneMapFilePickers {
    val map =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) handlers.map(uri)
        }
    val elevationFiles =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            if (uris.isNotEmpty()) handlers.elevationFiles(uris)
        }
    val elevationFolder =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) handlers.elevationFolder(uri)
        }
    val routingFolder =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) handlers.routingFolder(uri)
        }
    val mapFolder =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) handlers.mapFolder(uri)
        }
    val gpxFolder =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) handlers.gpxFolder(uri)
        }
    return PhoneMapFilePickers(map, elevationFiles, elevationFolder, routingFolder, mapFolder, gpxFolder)
}
