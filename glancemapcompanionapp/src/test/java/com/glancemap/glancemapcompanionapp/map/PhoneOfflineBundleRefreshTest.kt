package com.glancemap.glancemapcompanionapp.map

import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneInstalledBundle
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundleUpdateCheck
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundleUpdateStatus
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineRemoteFileMetadata
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineRemoteMetadataComparison
import com.glancemap.glancemapcompanionapp.map.offline.bundle.buildPhoneOfflineRemoteFileRequestsForBundle
import com.glancemap.glancemapcompanionapp.map.offline.bundle.compareWith
import com.glancemap.glancemapcompanionapp.map.offline.bundle.isComparable
import com.glancemap.glancemapcompanionapp.map.offline.bundle.refreshForces
import com.glancemap.trailcore.oam.OamDownloadArea
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneOfflineBundleRefreshTest {
    @Test
    fun changedEntityTagOverridesEqualContentLength() {
        val previous = metadata(entityTag = "old", modified = 1L, size = 100L)
        val current = metadata(entityTag = "new", modified = 1L, size = 100L)

        assertEquals(PhoneOfflineRemoteMetadataComparison.CHANGED, previous.compareWith(current))
    }

    @Test
    fun changedLastModifiedOverridesEqualContentLength() {
        val previous = metadata(entityTag = "same", modified = 1L, size = 100L)
        val current = metadata(entityTag = "same", modified = 2L, size = 100L)

        assertEquals(PhoneOfflineRemoteMetadataComparison.CHANGED, previous.compareWith(current))
    }

    @Test
    fun unchangedValidatorsReportSame() {
        val previous = metadata(entityTag = "same", modified = 1L, size = 100L)
        val current = metadata(entityTag = "same", modified = 1L, size = 100L)

        assertEquals(PhoneOfflineRemoteMetadataComparison.SAME, previous.compareWith(current))
    }

    @Test
    fun changedContentLengthReportsChanged() {
        val previous = metadata(entityTag = "same", modified = 1L, size = 100L)
        val current = metadata(entityTag = "same", modified = 1L, size = 101L)

        assertEquals(PhoneOfflineRemoteMetadataComparison.CHANGED, previous.compareWith(current))
    }

    @Test
    fun successfulStatusAloneDoesNotProveUnchangedContent() {
        val successful = metadata(entityTag = null, modified = null, size = null).copy(httpStatusCode = 200)

        assertTrue(successful.isComparable())
        assertEquals(PhoneOfflineRemoteMetadataComparison.UNKNOWN, successful.compareWith(successful))
        assertEquals(
            PhoneOfflineRemoteMetadataComparison.UNKNOWN,
            metadata(entityTag = null, modified = null, size = null)
                .compareWith(metadata(entityTag = null, modified = null, size = null)),
        )
    }

    @Test
    fun remote404MetadataRemainsComparableUntilCoverageReturns() {
        val unavailable = metadata(entityTag = null, modified = null, size = null).copy(httpStatusCode = 404)
        val stillUnavailable = unavailable.copy(entityTag = "different")
        val available = metadata(entityTag = "new", modified = 2L, size = 100L)

        assertTrue(unavailable.isComparable())
        assertEquals(PhoneOfflineRemoteMetadataComparison.SAME, unavailable.compareWith(stillUnavailable))
        assertEquals(PhoneOfflineRemoteMetadataComparison.CHANGED, unavailable.compareWith(available))
    }

    @Test
    fun changedBundleFilesMapToRefreshForces() {
        val bundle =
            PhoneInstalledBundle(
                areaId = "area",
                areaLabel = "Area",
                mapFileName = "Area.map",
                poiFileName = "Area.poi",
                routingFileNames = listOf("E5_N45.rd5"),
                demTileIds = listOf("N45E006", "N45E007"),
                installedAtMillis = 1L,
            )
        val check =
            PhoneOfflineBundleUpdateCheck(
                bundle = bundle,
                status = PhoneOfflineBundleUpdateStatus.UPDATE_AVAILABLE,
                checkedFileCount = 4,
                changedFileNames = listOf("Area.Poi.zip", "E5_N45.rd5", "N45E007.hgt.zip"),
            )

        val forces = check.refreshForces(area())

        assertEquals(false, forces.forceMap)
        assertEquals(true, forces.forcePoi)
        assertEquals(true, forces.forceRouting)
        assertEquals(setOf("N45E007"), forces.forceDemTileIds)
    }

    @Test
    fun unknownMetadataRefreshesAllInstalledFamilies() {
        val bundle =
            PhoneInstalledBundle(
                areaId = "area",
                areaLabel = "Area",
                mapFileName = "Area.map",
                poiFileName = "Area.poi",
                routingFileNames = listOf("E5_N45.rd5"),
                demTileIds = listOf("N45E006"),
                installedAtMillis = 1L,
            )
        val forces =
            PhoneOfflineBundleUpdateCheck(
                bundle = bundle,
                status = PhoneOfflineBundleUpdateStatus.UNKNOWN,
                checkedFileCount = 0,
            ).refreshForces(area())

        assertTrue(forces.forceMap)
        assertTrue(forces.forcePoi)
        assertTrue(forces.forceRouting)
        assertEquals(setOf("N45E006"), forces.forceDemTileIds)
    }

    @Test
    fun updateRequestsCoverEveryRemoteFileFamilyButElevationWhichIsBuiltLocally() {
        val bundle =
            PhoneInstalledBundle(
                areaId = "area",
                areaLabel = "Area",
                mapFileName = "Area.map",
                poiFileName = "Area.poi",
                routingFileNames = listOf("E5_N45.rd5"),
                demTileIds = listOf("N45E006"),
                installedAtMillis = 1L,
            )

        val requests = buildPhoneOfflineRemoteFileRequestsForBundle(area(), bundle)

        assertEquals(
            setOf("Area.zip", "Area.Poi.zip", "E5_N45.rd5"),
            requests.map { it.fileName }.toSet(),
        )
    }

    @Test
    fun unavailableDemRemainsExpectedAndBecomesARefreshCandidateWhenAvailable() {
        val bundle =
            PhoneInstalledBundle(
                areaId = "area",
                areaLabel = "Area",
                mapFileName = "Area.map",
                poiFileName = "Area.poi",
                demTileIds = listOf("N45E006", "N45E007"),
                downloadedDemTileIds = listOf("N45E006"),
                unavailableDemTileIds = listOf("N45E007"),
                installedAtMillis = 1L,
            )
        val changed =
            PhoneOfflineBundleUpdateCheck(
                bundle = bundle,
                status = PhoneOfflineBundleUpdateStatus.UPDATE_AVAILABLE,
                checkedFileCount = 1,
                changedFileNames = listOf("N45E007.hgt.zip"),
            )

        assertEquals(
            setOf("N45E007"),
            changed.refreshForces(area()).forceDemTileIds,
        )
        assertEquals(
            setOf("N45E006", "N45E007"),
            PhoneOfflineBundleUpdateCheck(
                bundle = bundle,
                status = PhoneOfflineBundleUpdateStatus.UNKNOWN,
                checkedFileCount = 0,
            ).refreshForces(area()).forceDemTileIds,
        )
    }

    private fun metadata(
        entityTag: String?,
        modified: Long?,
        size: Long?,
    ): PhoneOfflineRemoteFileMetadata =
        PhoneOfflineRemoteFileMetadata(
            url = "https://example.test/file",
            fileName = "file",
            entityTag = entityTag,
            lastModifiedMillis = modified,
            contentLengthBytes = size,
        )

    private fun area(): OamDownloadArea =
        OamDownloadArea(
            id = "area",
            continent = "Europe",
            region = "Area",
            mapSizeLabel = "1 MB",
            mapSizeBytes = 1L,
            poiSizeLabel = "1 MB",
            poiSizeBytes = 1L,
            notes = "",
            contourLabel = "",
            mapZipUrl = "https://example.test/Area.zip",
            poiZipUrl = "https://example.test/Area.Poi.zip",
        )
}
