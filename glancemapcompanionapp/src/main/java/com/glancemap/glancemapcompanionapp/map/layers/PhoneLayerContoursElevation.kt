package com.glancemap.glancemapcompanionapp.map.layers

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryOfflineSection
import com.glancemap.glancemapcompanionapp.library.PhoneOfflineDataCheckCache
import com.glancemap.glancemapcompanionapp.library.checkPhoneLibraryOfflineFile
import com.glancemap.glancemapcompanionapp.library.phoneLibraryMapHasElevation
import com.glancemap.glancemapcompanionapp.library.readLibraryMapBounds
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Whether the phone has elevation for any part of [map], read in the background and again for each [dataVersion].
 * Null while unread, when the file does not say which area it covers, or without a map.
 */
@Composable
internal fun rememberMapHasElevation(
    map: PhoneOfflineMap?,
    dataVersion: Long,
): Boolean? {
    val context = LocalContext.current.applicationContext
    var covered by remember(map, dataVersion) { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(map, dataVersion) {
        covered = map?.let { withContext(Dispatchers.IO) { mapHasElevation(context, it) } }
    }
    return covered
}

private fun mapHasElevation(
    context: Context,
    map: PhoneOfflineMap,
): Boolean? {
    val storage = PhoneOfflineStorage(context)
    val checks = PhoneOfflineDataCheckCache.shared(context)
    return phoneLibraryMapHasElevation(
        readLibraryMapBounds(map),
        storage.elevationDirectory(),
        storage.routingDirectory(),
    ) { file ->
        checks.isUsable(file) { checkPhoneLibraryOfflineFile(it, PhoneLibraryOfflineSection.ELEVATION) }
    }
}
