package com.glancemap.glancemapwearos.presentation.features.download

import com.glancemap.trailcore.dem.mapterhornHgtMarker
import com.glancemap.trailcore.dem.openHgtArchive
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class OamRemoteFileRequestsTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun elevationTilesAreNotAskedAboutBecauseTheyAreBuiltFromMapterhorn() {
        val requests =
            buildRemoteFileRequestsForBundle(
                area = area(),
                bundle = installedBundle(demTileIds = listOf("N45E006", "N45E007")),
            )

        assertEquals(listOf("map.zip", "segment.rd5"), requests.map { it.fileName })
    }

    @Test
    fun onlyElevationFilesWithoutTheMapterhornMarkerAreOutdated() {
        val built = File(folder.root, "N45E006.hgt.zip")
        openHgtArchive(built.outputStream(), built.name, mapterhornHgtMarker(10)).use { it.write(ByteArray(8)) }
        val older = File(folder.root, "N45E007.hgt.zip").apply { writeText("dem3 download") }
        val bundle = installedBundle(demTileIds = listOf("N45E006", "N45E007", "N45E008"))

        val outdated = outdatedDemFileNames(bundle) { tileId -> File(folder.root, "$tileId.hgt.zip") }

        assertEquals(listOf(older.name), outdated)
    }

    @Test
    fun placesStillBeingUnpackedKeepTheVersionInstalledBefore() {
        val map = remoteFile("https://example.test/maps/map.zip", version = "new")
        val poiUrl = area().poiZipUrl
        val downloaded = listOf(map, remoteFile(poiUrl, version = "new"))
        val installed =
            installedBundle(demTileIds = emptyList()).copy(remoteFiles = listOf(remoteFile(poiUrl, version = "old")))

        assertEquals(
            listOf(map, remoteFile(poiUrl, version = "old")),
            downloaded.withInstalledVersionOf(poiUrl, installed),
        )
        assertEquals(listOf(map), downloaded.withInstalledVersionOf(poiUrl, installed = null))
    }

    private fun remoteFile(
        url: String,
        version: String,
    ) = OamRemoteFileMetadata(
        url = url,
        fileName = oamRemoteFileName(url),
        entityTag = version,
        lastModifiedMillis = null,
        contentLengthBytes = null,
    )

    private fun area(): OamDownloadArea =
        OamDownloadArea(
            id = "test-area",
            continent = "Europe",
            region = "Test Area",
            mapSizeLabel = "1 MB",
            mapSizeBytes = 1L,
            poiSizeLabel = "1 MB",
            poiSizeBytes = 1L,
            notes = "",
            contourLabel = "",
            mapZipUrl = "https://example.test/maps/map.zip",
            poiZipUrl = "https://example.test/pois/poi.zip",
        )

    private fun installedBundle(
        includeMap: Boolean = true,
        routingFileNames: List<String> = listOf("segment.rd5"),
        demTileIds: List<String>,
    ): OamInstalledBundle =
        OamInstalledBundle(
            areaId = "test-area",
            areaLabel = "Test Area",
            bundleChoice = OamBundleChoice.MAP_ONLY,
            mapFileName = "map.map".takeIf { includeMap },
            poiFileName = null,
            routingFileNames = routingFileNames,
            demTileIds = demTileIds,
            installedAtMillis = 1L,
        )
}
