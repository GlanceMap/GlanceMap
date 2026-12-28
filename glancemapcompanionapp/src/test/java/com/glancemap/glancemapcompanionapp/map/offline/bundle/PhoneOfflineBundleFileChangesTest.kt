package com.glancemap.glancemapcompanionapp.map.offline.bundle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PhoneOfflineBundleFileChangesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val bundle = PhoneInstalledBundle("local-map-alps", "Alps", "alps.map", "", installedAtMillis = 0L)

    @Test
    fun aRunThatOnlyCheckedFilesReportsNoChange() {
        val roots = roots()
        roots[3].resolve("mapsforge_dem3/N45/N45E006.hgt.zip").apply { parentFile?.mkdirs() }.writeText("tile")

        PhoneOfflineBundleFileChanges.begin(roots)
        // Partial downloads and hidden files come and go without changing what is installed.
        roots[3].resolve("mapsforge_dem3/N45/.N45E007.hgt.zip.part").writeText("partial")
        val kept = roots[3].resolve("mapsforge_dem3/.bundle.tiles/10-529-364.webp")
        kept.apply { parentFile?.mkdirs() }.writeText("kept for the next area")

        assertFalse(PhoneOfflineBundleFileChanges.finish(roots))
    }

    @Test
    fun anInstalledTileCountsAsAChangeEvenAcrossAPausedRun() {
        val roots = roots()
        PhoneOfflineBundleFileChanges.begin(roots)
        roots[3].resolve("mapsforge_dem3/N45/N45E006.hgt.zip").apply { parentFile?.mkdirs() }.writeText("tile")
        // Resuming the same operation keeps the first baseline.
        PhoneOfflineBundleFileChanges.begin(roots)

        assertTrue(PhoneOfflineBundleFileChanges.finish(roots))
    }

    @Test
    fun withoutABaselineTheRunCountsAsChanged() {
        assertTrue(PhoneOfflineBundleFileChanges.finish(roots()))
    }

    @Test
    fun onlyAFinishedRunThatChangedFilesReloadsTheMap() {
        assertEquals(bundle, PhoneOfflineBundleDownloadState.Completed(bundle).bundleWithChangedFiles())
        assertNull(PhoneOfflineBundleDownloadState.Completed(bundle, filesChanged = false).bundleWithChangedFiles())
        assertNull(PhoneOfflineBundleDownloadState.Idle.bundleWithChangedFiles())
    }

    private fun roots(): List<File> {
        val names = listOf("maps", "poi", "routing", "elevation")
        return names.map { folder.root.resolve(it).apply { mkdirs() } }
    }
}
