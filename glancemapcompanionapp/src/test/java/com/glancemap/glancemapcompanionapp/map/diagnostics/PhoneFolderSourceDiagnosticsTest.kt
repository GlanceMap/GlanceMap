package com.glancemap.glancemapcompanionapp.map.diagnostics

import com.glancemap.glancemapcompanionapp.map.poi.phonePoiDiagnosticExtension
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneFolderSourceDiagnosticsTest {
    private val externalStorage = "com.android.externalstorage.documents"

    @Test
    fun storageKindNamesTheVolumeWithoutFolderNames() {
        assertEquals("internal", phoneFolderStorageKind(externalStorage, "primary:Download/My Hikes"))
        assertEquals("internal_documents", phoneFolderStorageKind(externalStorage, "home:GPX"))
        assertEquals("sd_card", phoneFolderStorageKind(externalStorage, "1A2B-3C4D:Maps"))
        assertEquals("raw_path", phoneFolderStorageKind(externalStorage, "raw:/storage/emulated/0/GPX"))
        assertEquals("downloads", phoneFolderStorageKind("com.android.providers.downloads.documents", "msf:12"))
        assertEquals(
            "provider:com.google.android.apps.docs.storage",
            phoneFolderStorageKind("com.google.android.apps.docs.storage", "acc=1;doc=x"),
        )
        assertEquals("unknown", phoneFolderStorageKind(null, null))
    }

    @Test
    fun diagnosticLinesKeepTheKeyValueFormat() {
        assertEquals(
            "source=gpx_folder event=scan_completed entries=3 gpxFiles=2",
            phoneFolderSourceDiagnosticLine("gpx_folder", "scan_completed", "entries=3 gpxFiles=2"),
        )
        assertEquals(
            "source=gpx_folder event=folder_cleared",
            phoneFolderSourceDiagnosticLine("gpx_folder", "folder_cleared", ""),
        )
    }

    @Test
    fun failureSummaryKeepsTheClassAndErrnoButNeverTheMessage() {
        assertEquals(
            "exception=IllegalStateException",
            IllegalStateException("The file \"Alps 14:30.map\" could not be read.").diagnosticSummary(),
        )
        assertEquals(
            "exception=IOException errno=ENOSPC",
            java.io
                .IOException("write failed: ENOSPC (No space left on device) /storage/1234-ABCD/GlanceMap/x")
                .diagnosticSummary(),
        )
        assertEquals("exception=SecurityException", SecurityException().diagnosticSummary())
    }

    @Test
    fun poiDiagnosticsLogTheExtensionNotTheName() {
        assertEquals("gpx", phonePoiDiagnosticExtension("Refuges Alpes.GPX"))
        assertEquals("none", phonePoiDiagnosticExtension("shared-file"))
    }
}
