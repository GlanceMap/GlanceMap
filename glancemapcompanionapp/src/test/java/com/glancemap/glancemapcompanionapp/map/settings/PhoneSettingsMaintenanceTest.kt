package com.glancemap.glancemapcompanionapp.map.settings

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PhoneSettingsMaintenanceTest {
    @Test
    fun elevationTilesOfUnfinishedDownloadsArePartialFiles() {
        val source = File("elevation/mapsforge_dem3")
        assertTrue(isPhonePartialFile(source.resolve("N45/.N45E003.hgt.zip.tiles/10-529-364.webp")))
        assertTrue(isPhonePartialFile(source.resolve(".bundle.tiles/10-529-365.webp")))
        assertFalse(isPhonePartialFile(source.resolve("N45/N45E002.hgt.zip")))
    }

    @Test
    fun partialFilesMatchEveryPhoneTemporaryDownloadAndImportSuffix() {
        listOf(
            ".europe-alps.map.part",
            ".alps.zip.bundle.part",
            ".E005N45.rd5.import.part",
            ".refuges.json.refuges.part",
            ".transfer-42.part",
        ).forEach { name -> assertTrue(name, isPhonePartialFile(File(name))) }
    }

    @Test
    fun completedFilesAreNeverPartialFiles() {
        listOf("alps.map", "route.gpx", "E005N45.rd5", "part.gpx", "parts.json").forEach { name ->
            assertFalse(name, isPhonePartialFile(File(name)))
        }
    }
}
