package com.glancemap.glancemapcompanionapp.library

import com.glancemap.glancemapcompanionapp.map.PhoneMapDataRequest
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineDemSource
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorageLocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mapsforge.core.model.BoundingBox
import java.io.File

class PhoneLibraryMapDataNeedsTest {
    private val bounds = BoundingBox(45.0, 6.0, 47.0, 9.0)
    private val tiles = listOf("N45E006", "N45E007", "N46E006", "N46E007", "N45E008", "N46E008")

    @Test
    fun tilesTheServerDoesNotHaveLeaveNothingToDownload() {
        val coverage =
            phoneLibraryMapCoverage(
                bounds,
                standardTiles(tiles.take(4)),
                PhoneLibraryUnavailableData(dem = mapOf(PhoneOfflineDemSource.STANDARD to setOf("N45E008", "N46E008"))),
            )
        val needs = coverage.dataNeeds(PhoneOfflineDemSource.STANDARD)
        val elevation = PhoneMapDataRequest(includeElevation = true, includeRouting = false)

        assertEquals(PhoneLibraryMapDataStatus.READY, phoneLibraryMapDataStatus(6, 4, 2))
        assertEquals(0, needs.missingElevation)
        assertEquals(2, needs.unavailableElevation)
        assertFalse(needs.elevationIncomplete)
        assertEquals(PhoneLibraryMapDataAction.ALREADY_ON_PHONE, needs.action(elevation))
        assertEquals(PhoneLibraryMapDataAction.DOWNLOAD, needs.action(elevation.copy(retryUnavailable = true)))
        assertEquals(2, needs.toDownload(elevation.copy(retryUnavailable = true)))
    }

    @Test
    fun anotherSourceStillDownloadsItsOwnTiles() {
        val coverage =
            phoneLibraryMapCoverage(
                bounds,
                standardTiles(tiles),
                PhoneLibraryUnavailableData(dem = mapOf(PhoneOfflineDemSource.STANDARD to setOf("N45E008"))),
            )
        val detailed = coverage.dataNeeds(PhoneOfflineDemSource.DETAILED)
        val request = PhoneMapDataRequest(includeElevation = true, includeRouting = false)

        // Every tile is on the phone, but none in the detailed source's folder.
        assertEquals(6, coverage.availableElevationTiles)
        assertEquals(6, detailed.missingElevation)
        assertEquals(0, detailed.unavailableElevation)
        assertEquals(6, coverage.elevationSources.getValue(PhoneOfflineDemSource.DETAILED).elsewhereOnly)
        assertEquals(PhoneLibraryMapDataAction.DOWNLOAD, detailed.action(request))
        assertEquals(
            PhoneLibraryMapDataAction.ALREADY_ON_PHONE,
            coverage.dataNeeds(PhoneOfflineDemSource.STANDARD).action(request),
        )
    }

    @Test
    fun aTileMissingAtTheServerButImportedElsewhereKeepsTheBadgeReady() {
        val coverage =
            phoneLibraryMapCoverage(
                bounds,
                standardTiles(tiles.take(5)) + importedTile("N46E008"),
                PhoneLibraryUnavailableData(dem = mapOf(PhoneOfflineDemSource.STANDARD to setOf("N46E008"))),
            )
        val standard = coverage.elevationSources.getValue(PhoneOfflineDemSource.STANDARD)

        assertEquals(6, coverage.availableElevationTiles)
        assertEquals(1, standard.unavailable)
        assertEquals(0, standard.unavailableNowhereElse)
        assertTrue(coverage.dataNeeds(PhoneOfflineDemSource.STANDARD).missingElevation == 0)
    }

    @Test
    fun routingFilesTheServerDoesNotHaveAreNotMissing() {
        val unavailable = PhoneLibraryUnavailableData(routing = setOf("E5_N45.rd5"))
        val coverage = phoneLibraryMapCoverage(bounds, emptyList(), unavailable)
        val needs = coverage.dataNeeds(PhoneOfflineDemSource.STANDARD)

        assertEquals(1, coverage.requiredRoutingFiles)
        assertEquals(1, coverage.unavailableRoutingFiles)
        assertEquals(0, needs.missingRouting)
        assertEquals(PhoneLibraryMapDataStatus.UNAVAILABLE, phoneLibraryMapDataStatus(1, 0, 1))
        assertEquals(
            PhoneLibraryMapDataAction.ALREADY_ON_PHONE,
            needs.action(PhoneMapDataRequest(includeElevation = false, includeRouting = true)),
        )
        assertEquals(
            PhoneLibraryMapDataAction.NOTHING_SELECTED,
            needs.action(PhoneMapDataRequest(includeElevation = false, includeRouting = false)),
        )
    }

    private fun standardTiles(ids: List<String>): List<PhoneLibraryItem.OfflineData> {
        val source = PhoneOfflineDemSource.STANDARD
        return ids.map { id -> elevation("${source.id}/${id.take(3)}/${source.remoteFileName(id)}") }
    }

    private fun importedTile(id: String): PhoneLibraryItem.OfflineData = elevation("imported/$id.hgt")

    private fun elevation(relativePath: String): PhoneLibraryItem.OfflineData {
        val file = File("/elevation/$relativePath")
        return PhoneLibraryItem.OfflineData(
            file = file,
            relativePath = relativePath,
            section = PhoneLibraryOfflineSection.ELEVATION,
            sizeBytes = 1L,
            modifiedMillis = 1L,
            isUsable = true,
            coverage = phoneLibraryOfflineCoverage(file.name, PhoneLibraryOfflineSection.ELEVATION),
            areaNames = emptyList(),
            storageLocation = PhoneOfflineStorageLocation.INTERNAL,
        )
    }
}
