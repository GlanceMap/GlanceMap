package com.glancemap.glancemapcompanionapp.refuges

import androidx.annotation.StringRes
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.filepicker.PoiAreaMethod

/** The Library's download is for the phone, so it starts with the map and not with the maps on a watch. */
internal fun initialPoiAreaMethod(forLibrary: Boolean): PoiAreaMethod =
    when {
        forLibrary -> PoiAreaMethod.MAP_PICKER
        else -> PoiAreaMethod.WATCH_MAP
    }

@StringRes
internal fun poiImportTitle(forLibrary: Boolean): Int =
    when {
        forLibrary -> R.string.library_download_pois
        else -> R.string.refuges_import_title
    }

/** The file is already in the Library, so there is nothing left to save or send. */
@Composable
internal fun PoiLibraryDownloadDoneButton(onDone: () -> Unit) {
    TextButton(onClick = onDone, modifier = Modifier.testTag("poi-download-done")) {
        Text(stringResource(R.string.common_action_done))
    }
}
