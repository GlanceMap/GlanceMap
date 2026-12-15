package com.glancemap.glancemapcompanionapp.map.settings

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneSettingsMaintenanceTest {
    @Test
    fun partialFilesMatchEveryPhoneTemporaryDownloadAndImportSuffix() {
        listOf(
            ".europe-alps.map.part",
            ".alps.zip.bundle.part",
            ".E005N45.rd5.import.part",
            ".refuges.json.refuges.part",
            ".transfer-42.part",
        ).forEach { name -> assertTrue(name, isPhonePartialFileName(name)) }
    }

    @Test
    fun completedFilesAreNeverPartialFiles() {
        listOf("alps.map", "route.gpx", "E005N45.rd5", "part.gpx", "parts.json").forEach { name ->
            assertFalse(name, isPhonePartialFileName(name))
        }
    }
}
