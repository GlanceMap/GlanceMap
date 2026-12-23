package com.glancemap.glancemapcompanionapp.library

import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorageLocation
import org.junit.Assert.*
import org.junit.Test
import org.mapsforge.core.model.BoundingBox
import java.io.File
import java.nio.file.Files

class PhoneLibraryMapCoverageTest {
    @Test fun separatelyImportedTilesProvideCoverageOnlyForTheirMapArea() {
        val data =
            listOf(
                asset("N45E010.hgt", PhoneLibraryOfflineSection.ELEVATION),
                asset("E10_N45.rd5", PhoneLibraryOfflineSection.ROUTING),
            )
        val covered = phoneLibraryMapCoverage(BoundingBox(45.0, 10.0, 46.0, 11.0), data)
        assertEquals(1, covered.requiredElevationTiles)
        assertEquals(1, covered.availableElevationTiles)
        assertEquals(1, covered.requiredRoutingFiles)
        assertEquals(1, covered.availableRoutingFiles)
        val elsewhere = phoneLibraryMapCoverage(BoundingBox(55.0, 10.0, 56.0, 11.0), data)
        assertEquals(0, elsewhere.availableElevationTiles)
        assertEquals(0, elsewhere.availableRoutingFiles)
    }

    @Test fun aMapHasElevationOnlyFromUsableTilesOfItsOwnArea() {
        val root = Files.createTempDirectory("map-elevation").toFile()
        try {
            val routing = File(root, "routing")
            val elevation = File(root, "elevation")
            val folder = File(elevation, "mapsforge_dem3/N47").apply { mkdirs() }
            File(folder, "N47E011.hgt.zip").writeText("bavaria")
            val checked = mutableListOf<String>()
            var usable = true
            val hasElevation = { bounds: BoundingBox? ->
                phoneLibraryMapHasElevation(bounds, elevation, routing) { file ->
                    checked += file.name
                    usable
                }
            }
            val andorra = BoundingBox(42.33, 1.148, 42.732, 2.002)
            assertEquals(false, hasElevation(andorra))
            assertEquals(emptyList<String>(), checked)
            assertNull(hasElevation(null))

            // Andorra's file reaches just past 2°E, so one of its two tiles is enough.
            File(elevation, "N42E001.hgt").writeText("andorra")
            assertEquals(true, hasElevation(andorra))
            assertEquals(listOf("N42E001.hgt"), checked)
            usable = false
            assertEquals(false, hasElevation(andorra))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun partialCoverageDoesNotCountDuplicatesOrInvalidTilesAsReady() {
        val dem = asset("N45E010.hgt", PhoneLibraryOfflineSection.ELEVATION)
        val data =
            listOf(
                dem,
                dem.copy(relativePath = "detailed/N45E010.hgt"),
                asset("N46E010.hgt", PhoneLibraryOfflineSection.ELEVATION),
                asset("N45E011.hgt", PhoneLibraryOfflineSection.ELEVATION).copy(isUsable = false),
            )
        val coverage = phoneLibraryMapCoverage(BoundingBox(45.0, 10.0, 47.0, 12.0), data)
        assertEquals(4, coverage.requiredElevationTiles)
        assertEquals(2, coverage.availableElevationTiles)
        assertEquals(0, coverage.availableRoutingFiles)
    }

    @Test fun unknownOrUnreadableMapBoundsDoNotClaimAvailableCoverage() {
        assertNull(readLibraryMapBounds(PhoneOfflineMap(File("missing.map"))))
        val coverage =
            phoneLibraryMapCoverage(
                null,
                listOf(asset("N45E010.hgt", PhoneLibraryOfflineSection.ELEVATION)),
            )
        assertNull(coverage.requiredElevationTiles)
        assertNull(coverage.requiredRoutingFiles)
    }

    @Test fun replacingAMapDoesNotReuseTheOldCoverage() {
        val before = PhoneOfflineMap(File("local.map"), "old")
        val coverage = PhoneLibraryMapCoverage(BoundingBox(45.0, 10.0, 46.0, 11.0), 1, 1, 1, 1)
        val stored = listOf(PhoneLibraryItem.OfflineMap(before, 100L, coverage))
        assertEquals(coverage, libraryOfflineMapItems(listOf(before), stored).single().coverage)
        assertNull(libraryOfflineMapItems(listOf(before.copy(contentRevision = "new")), stored).single().coverage)
    }

    @Test fun anUnstableFileKeyStillFindsTheSameUnchangedMap() {
        val file =
            File.createTempFile("bayern", ".map").apply {
                writeText("map")
                deleteOnExit()
            }
        val scanned = PhoneOfflineMap(file, "(dev=1,ino=10):3:1")
        val coverage =
            PhoneLibraryMapCoverage(BoundingBox(45.0, 10.0, 46.0, 11.0), 1, 1, 1, 1, phoneLibraryMapFileStamp(file))
        val stored = listOf(PhoneLibraryItem.OfflineMap(scanned, 3L, coverage))
        val rescanned = scanned.copy(contentRevision = "(dev=1,ino=99):3:1")

        val item = libraryOfflineMapItems(listOf(rescanned), stored).single()
        assertEquals(coverage, item.coverage)
        assertEquals(3L, item.sizeBytes)

        file.writeText("replaced map")
        assertNull(libraryOfflineMapItems(listOf(rescanned), stored).single().coverage)
    }

    private fun asset(
        name: String,
        section: PhoneLibraryOfflineSection,
    ) = PhoneLibraryItem.OfflineData(
        File(name),
        name,
        section,
        1L,
        1L,
        true,
        phoneLibraryOfflineCoverage(name, section),
        emptyList(),
        PhoneOfflineStorageLocation.INTERNAL,
    )
}
