package com.glancemap.glancemapcompanionapp.map.offline.bundle

import com.glancemap.trailcore.oam.OamDownloadArea
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.mapsforge.core.model.BoundingBox

class PhoneOfflineBundleRemoteFilesTest {
    @Test
    fun repairNamesMapLocalHealthFindingsToTheirRemoteFiles() {
        val bundle = bundle(refugesInfoFileName = "pois/area.refuges-info.poi")

        val names =
            phoneOfflineBundleRepairRemoteFileNames(
                area = area(),
                bundle = bundle,
                localFileNames =
                    listOf(
                        "map",
                        "map/Area.map",
                        "poi/Area.poi",
                        "refuges.info",
                        "n45e006",
                        "routing/E5_N45.rd5",
                    ),
            )

        assertEquals(
            listOf("Area.zip", "Area.Poi.zip", "area.refuges-info.poi", "N45E006.hgt.zip", "E5_N45.rd5"),
            names,
        )
    }

    @Test
    fun repairNameForMissingRefugesFileFallsBackToTheHealthName() {
        val names =
            phoneOfflineBundleRepairRemoteFileNames(
                area = area(),
                bundle = bundle(refugesInfoFileName = null),
                localFileNames = listOf("refuges.info"),
            )

        assertEquals(listOf("refuges.info"), names)
    }

    @Test
    fun updateStatusPrefersRepairThenChangesThenEmptyRequests() {
        assertEquals(
            PhoneOfflineBundleUpdateStatus.REPAIR_NEEDED,
            status(repair = listOf("Area.zip"), changed = listOf("Area.zip"), unknown = listOf("x")),
        )
        assertEquals(
            PhoneOfflineBundleUpdateStatus.UPDATE_AVAILABLE,
            status(changed = listOf("Area.zip"), unknown = listOf("x")),
        )
        assertEquals(
            PhoneOfflineBundleUpdateStatus.UP_TO_DATE,
            status(requestCount = 0, checked = 0),
        )
    }

    @Test
    fun updateStatusIsUnknownWhenAnyFileIsUncheckedOrNothingWasChecked() {
        assertEquals(PhoneOfflineBundleUpdateStatus.UNKNOWN, status(unknown = listOf("E5_N45.rd5"), checked = 3))
        assertEquals(PhoneOfflineBundleUpdateStatus.UNKNOWN, status(checked = 0))
        assertEquals(PhoneOfflineBundleUpdateStatus.UP_TO_DATE, status(checked = 4))
    }

    @Test
    fun unavailableMetadataKeepsOnlyTheStatusCode() {
        val metadata = phoneOfflineUnavailableRemoteFileMetadata("https://example.test/E5_N45.rd5", "E5_N45.rd5", 404)

        assertEquals("https://example.test/E5_N45.rd5", metadata.url)
        assertEquals("E5_N45.rd5", metadata.fileName)
        assertNull(metadata.entityTag)
        assertNull(metadata.lastModifiedMillis)
        assertNull(metadata.contentLengthBytes)
        assertEquals(404, metadata.httpStatusCode)
    }

    @Test
    fun knownUnavailableRoutingMergesCompletedAndRecoveryAndDropsAvailableOrUnexpectedTiles() {
        val existing = bundle(unavailableRouting = listOf("routing/E5_N45.rd5", "E10_N45.rd5"))
        val recovery = recovery(unavailableRouting = listOf("E5_N45.rd5", "E0_N45.rd5", "W5_N40.rd5"))

        val names =
            phoneOfflineKnownUnavailableRoutingFileNames(
                existing = existing,
                recovery = recovery,
                expected = listOf("E0_N45.rd5", "E5_N45.rd5", "E10_N45.rd5"),
                available = listOf("E10_N45.rd5"),
            )

        assertEquals(listOf("E5_N45.rd5", "E0_N45.rd5"), names)
    }

    @Test
    fun knownUnavailableDemIgnoresAnotherSourceAndNormalizesTileIds() {
        val existing =
            bundle(
                demSource = PhoneOfflineDemSource.DETAILED,
                unavailableDem = listOf("N45E006"),
            )
        val recovery =
            recovery(
                demSource = PhoneOfflineDemSource.STANDARD,
                unavailableDem = listOf("n45e007", "N45E008", "N46E006"),
            )

        val tileIds =
            phoneOfflineKnownUnavailableDemTileIds(
                existing = existing,
                recovery = recovery,
                source = PhoneOfflineDemSource.STANDARD,
                expected = listOf("N45E006", "N45E007", "N45E008"),
                available = listOf("N45E008"),
            )

        assertEquals(listOf("N45E007"), tileIds)
    }

    @Test
    fun knownUnavailableListsAreEmptyWithoutHistory() {
        assertEquals(
            emptyList<String>(),
            phoneOfflineKnownUnavailableRoutingFileNames(null, null, listOf("E5_N45.rd5"), emptyList()),
        )
        assertEquals(
            emptyList<String>(),
            phoneOfflineKnownUnavailableDemTileIds(
                null,
                null,
                PhoneOfflineDemSource.STANDARD,
                listOf("N45E006"),
                emptyList(),
            ),
        )
    }

    @Test
    fun bboxUsesLongitudeLatitudeOrderWithFiveDecimals() {
        val bounds = BoundingBox(45.1, 6.25, 46.123456, 7.0)

        assertEquals("6.25000,45.10000,7.00000,46.12346", bounds.asPhoneBbox())
    }

    private fun status(
        repair: List<String> = emptyList(),
        changed: List<String> = emptyList(),
        unknown: List<String> = emptyList(),
        requestCount: Int = 4,
        checked: Int = 4,
    ): PhoneOfflineBundleUpdateStatus =
        phoneOfflineBundleUpdateStatus(
            repairFileNames = repair,
            changedFileNames = changed,
            unknownFileNames = unknown,
            requestCount = requestCount,
            checkedFileCount = checked,
        )

    private fun bundle(
        refugesInfoFileName: String? = null,
        demSource: PhoneOfflineDemSource = PhoneOfflineDemSource.STANDARD,
        unavailableRouting: List<String> = emptyList(),
        unavailableDem: List<String> = emptyList(),
    ): PhoneInstalledBundle =
        PhoneInstalledBundle(
            areaId = "area",
            areaLabel = "Area",
            mapFileName = "Area.map",
            poiFileName = "Area.poi",
            refugesInfoFileName = refugesInfoFileName,
            routingFileNames = listOf("E5_N45.rd5"),
            demSource = demSource,
            demTileIds = listOf("N45E006"),
            installedAtMillis = 1L,
            unavailableRoutingFileNames = unavailableRouting,
            unavailableDemTileIds = unavailableDem,
        )

    private fun recovery(
        demSource: PhoneOfflineDemSource = PhoneOfflineDemSource.STANDARD,
        unavailableRouting: List<String> = emptyList(),
        unavailableDem: List<String> = emptyList(),
    ): PhoneOfflineBundleRecovery =
        PhoneOfflineBundleRecovery(
            areaId = "area",
            areaLabel = "Area",
            includeMap = true,
            includePoi = true,
            includeRouting = true,
            includeDem = true,
            includeRefugesInfo = false,
            demSource = demSource,
            phase = PhoneOfflineBundlePhase.DOWNLOADING_ROUTING,
            unavailableRoutingFileNames = unavailableRouting,
            unavailableDemTileIds = unavailableDem,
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
