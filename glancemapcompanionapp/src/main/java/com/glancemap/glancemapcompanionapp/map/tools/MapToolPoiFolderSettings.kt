package com.glancemap.glancemapcompanionapp.map.tools

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiViewModel
import com.glancemap.glancemapcompanionapp.map.poi.PhonePoiFolderSource
import com.glancemap.glancemapcompanionapp.map.poi.PhonePoiFolderSyncResult
import com.glancemap.glancemapcompanionapp.map.source.PhoneSourceFolder
import com.glancemap.glancemapcompanionapp.map.source.rememberPhoneSourceFolderFileCount
import com.glancemap.glancemapcompanionapp.map.source.rememberPhoneSourceFolderPath
import kotlinx.coroutines.launch

/**
 * POI sources › POI folder: links a storage folder like the map and GPX folders. Opening the page and Rescan add
 * the folder's new and changed POI files, then refresh the map's POI sources.
 */
@Composable
internal fun MapToolsPoiFolderSettings() {
    val context = LocalContext.current
    val source = remember(context) { PhonePoiFolderSource(context.applicationContext) }
    val poiViewModel: PhoneMapPoiViewModel =
        viewModel(
            viewModelStoreOwner = LocalActivity.current as ComponentActivity,
            factory = PhoneMapPoiViewModel.Factory,
        )
    val scope = rememberCoroutineScope()
    var hasFolder by remember { mutableStateOf(source.hasSelectedFolder()) }
    var scanning by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<PhonePoiFolderSyncResult?>(null) }
    var scans by remember { mutableIntStateOf(0) }
    val sync: () -> Unit = {
        scope.launch {
            scanning = true
            result = source.syncSelectedFolder()
            hasFolder = source.hasSelectedFolder()
            scanning = false
            scans++
            if (result?.importedCount != 0) poiViewModel.refresh()
        }
    }
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
            if (uri != null && source.selectFolder(uri)) {
                hasFolder = true
                sync()
            }
        }
    LaunchedEffect(source) { if (source.hasSelectedFolder()) sync() }
    Button(onClick = { picker.launch(null) }, enabled = !scanning, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.phone_poi_folder_select))
    }
    Text(stringResource(R.string.phone_poi_folder_summary))
    if (!hasFolder) {
        result?.takeIf { it.permissionLost }?.let { Text(stringResource(R.string.phone_poi_folder_permission_lost)) }
        return
    }
    MapToolsPoiFolderStatus(result, scans)
    OutlinedButton(onClick = sync, enabled = !scanning, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.phone_poi_folder_rescan))
    }
    OutlinedButton(
        onClick = {
            source.clearSelectedFolder()
            hasFolder = false
            result = null
        },
        enabled = !scanning,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.phone_poi_folder_clear))
    }
}

@Composable
private fun MapToolsPoiFolderStatus(
    result: PhonePoiFolderSyncResult?,
    scans: Int,
) {
    Text(
        rememberPhoneSourceFolderPath(PhoneSourceFolder.POI)
            ?.let { path -> stringResource(R.string.phone_poi_folder_selected_path, path) }
            ?: stringResource(R.string.phone_poi_folder_selected),
    )
    rememberPhoneSourceFolderFileCount(PhoneSourceFolder.POI, refreshKey = scans)?.let { count ->
        Text(pluralStringResource(R.plurals.phone_folder_poi_file_count, count, count))
    }
    result?.takeIf { it.importedCount > 0 || it.failedCount > 0 }?.let {
        Text(stringResource(R.string.phone_poi_folder_scan_result, it.importedCount, it.failedCount))
    }
}
