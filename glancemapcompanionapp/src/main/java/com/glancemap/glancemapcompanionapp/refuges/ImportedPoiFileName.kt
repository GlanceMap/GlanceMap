package com.glancemap.glancemapcompanionapp.refuges

import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapUserPoiStore

/**
 * The name an imported or downloaded POI file is stored under. Importing replaces a file with the same name, so the
 * name of the user's own saved places is never given out: such a file gets a name of its own.
 */
internal fun importedPoiFileName(fileName: String): String =
    if (fileName.equals(PhoneMapUserPoiStore.USER_POI_FILE_NAME, ignoreCase = true)) {
        "my-places-imported.poi"
    } else {
        fileName
    }
