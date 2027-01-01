package com.glancemap.glancemapcompanionapp.map.offline.bundle

import com.glancemap.trailcore.oam.OamDownloadArea
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class PhoneOfflineBundleOsmPoiUpdatesTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `an OSM POI is due after the refresh threshold or without a fetch time`() {
        val fetchedAt = 10_000L

        assertFalse(isPhoneOsmPoiRefreshDue(osmBundle(fetchedAt), fetchedAt + PHONE_OSM_POI_REFRESH_AFTER_MILLIS - 1))
        assertTrue(isPhoneOsmPoiRefreshDue(osmBundle(fetchedAt), fetchedAt + PHONE_OSM_POI_REFRESH_AFTER_MILLIS))
        assertTrue(isPhoneOsmPoiRefreshDue(osmBundle(null), fetchedAt))
    }

    @Test
    fun `an OpenAndroMaps POI is never due by age`() {
        assertFalse(isPhoneOsmPoiRefreshDue(oamBundle(), Long.MAX_VALUE))
    }

    @Test
    fun `a due OSM POI turns an up to date bundle into an update`() {
        val check = check(osmBundle(null), PhoneOfflineBundleUpdateStatus.UP_TO_DATE)

        val updated = check.withOsmPoiRefresh(NOW)

        assertEquals(PhoneOfflineBundleUpdateStatus.UPDATE_AVAILABLE, updated.status)
        assertEquals(listOf("Area-osm.poi"), updated.changedFileNames)
    }

    @Test
    fun `a due OSM POI keeps repair and unknown results`() {
        listOf(PhoneOfflineBundleUpdateStatus.REPAIR_NEEDED, PhoneOfflineBundleUpdateStatus.UNKNOWN).forEach { status ->
            assertEquals(status, check(osmBundle(null), status).withOsmPoiRefresh(NOW).status)
        }
    }

    @Test
    fun `a recent OSM POI and an OpenAndroMaps POI leave the check unchanged`() {
        val recent = check(osmBundle(NOW - 1), PhoneOfflineBundleUpdateStatus.UP_TO_DATE)
        val oam = check(oamBundle(), PhoneOfflineBundleUpdateStatus.UP_TO_DATE)

        assertSame(recent, recent.withOsmPoiRefresh(NOW))
        assertSame(oam, oam.withOsmPoiRefresh(NOW))
    }

    @Test
    fun `an OSM bundle can always be picked and its update always builds the POI again`() {
        val upToDate = check(osmBundle(NOW), PhoneOfflineBundleUpdateStatus.UP_TO_DATE)

        assertTrue(upToDate.canRefresh())
        assertFalse(check(oamBundle(), PhoneOfflineBundleUpdateStatus.UP_TO_DATE).canRefresh())
        val forces = upToDate.refreshForces(area())
        assertTrue(forces.forcePoi)
        assertFalse(forces.forceMap)
    }

    @Test
    fun `an OpenAndroMaps update forces POI only when the server file changed`() {
        val unchanged = check(oamBundle(), PhoneOfflineBundleUpdateStatus.UP_TO_DATE)
        val changed =
            check(oamBundle(), PhoneOfflineBundleUpdateStatus.UPDATE_AVAILABLE)
                .copy(changedFileNames = listOf("Area.Poi.zip"))

        assertFalse(unchanged.refreshForces(area()).forcePoi)
        assertTrue(changed.refreshForces(area()).forcePoi)
    }

    @Test
    fun `the update check asks the server about the OpenAndroMaps POI zip only`() {
        val oamRequests = buildPhoneOfflineRemoteFileRequestsForBundle(area(), oamBundle()).map { it.url }
        val osmRequests = buildPhoneOfflineRemoteFileRequestsForBundle(area(), osmBundle(NOW)).map { it.url }

        assertTrue(area().poiZipUrl in oamRequests)
        assertFalse(area().poiZipUrl in osmRequests)
        assertTrue(area().mapZipUrl in osmRequests)
    }

    @Test
    fun `a missing OSM POI is repaired with its own file`() {
        assertEquals(
            listOf("Area-osm.poi"),
            phoneOfflineBundleRepairRemoteFileNames(area(), osmBundle(NOW), listOf("poi")),
        )
        assertEquals(
            listOf("Area.Poi.zip"),
            phoneOfflineBundleRepairRemoteFileNames(area(), oamBundle(), listOf("poi")),
        )
    }

    @Test
    fun `replace moves the complete file over the installed one`() {
        val target = folder.newFile("Area-osm.poi").apply { writeText("old") }
        val journal = File(target.path + "-journal").apply { writeText("stale") }
        val temporary = folder.newFile(".Area-osm.poi.part").apply { writeText("new") }
        val temporaryJournal = File(temporary.path + "-journal").apply { writeText("") }

        replacePhoneOfflinePoiFile(temporary, target)

        assertEquals("new", target.readText())
        assertFalse(temporary.exists())
        assertFalse(journal.exists())
        assertFalse(temporaryJournal.exists())
    }

    @Test
    fun `a failed replace keeps the installed file and removes the temporary one`() {
        val target = folder.newFolder("Area-osm.poi")
        File(target, "keep").writeText("old")
        val temporary = folder.newFile(".Area-osm.poi.part").apply { writeText("new") }

        try {
            replacePhoneOfflinePoiFile(temporary, target)
            fail("Expected the replace to fail")
        } catch (expected: IOException) {
            assertTrue(expected.message.orEmpty().contains("Area-osm.poi"))
        }

        assertEquals("old", File(target, "keep").readText())
        assertFalse(temporary.exists())
    }

    private fun check(
        bundle: PhoneInstalledBundle,
        status: PhoneOfflineBundleUpdateStatus,
    ) = PhoneOfflineBundleUpdateCheck(bundle = bundle, status = status, checkedFileCount = 1)

    private fun osmBundle(fetchedAt: Long?) =
        PhoneInstalledBundle(
            areaId = "area",
            areaLabel = "Area",
            mapFileName = "Area.map",
            poiFileName = "Area-osm.poi",
            installedAtMillis = 1L,
            poiSource = PhoneOfflineBundlePoiSource.osm(),
            poiFetchedAtMillis = fetchedAt,
        )

    private fun oamBundle() =
        PhoneInstalledBundle(
            areaId = "area",
            areaLabel = "Area",
            mapFileName = "Area.map",
            poiFileName = "Area.poi",
            installedAtMillis = 1L,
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

    private companion object {
        const val NOW = 100_000_000_000L
    }
}
