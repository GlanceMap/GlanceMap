package com.glancemap.glancemapcompanionapp.refuges

import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.filepicker.PoiAreaMethod
import org.junit.Assert.assertEquals
import org.junit.Test

class PoiLibraryDownloadTest {
    @Test
    fun theLibraryDownloadNeedsNoWatch() {
        assertEquals(PoiAreaMethod.MAP_PICKER, initialPoiAreaMethod(forLibrary = true))
        assertEquals(PoiAreaMethod.WATCH_MAP, initialPoiAreaMethod(forLibrary = false))
        assertEquals(R.string.library_download_pois, poiImportTitle(forLibrary = true))
        assertEquals(R.string.refuges_import_title, poiImportTitle(forLibrary = false))
    }
}
