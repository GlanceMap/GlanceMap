package com.glancemap.glancemapcompanionapp.map.offline.bundle

import com.glancemap.glancemapcompanionapp.saveAndRestore
import com.glancemap.trailcore.oam.OamDownloadArea
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneOfflineBundlePoiSourceTest {
    @Test
    fun `stored source round trips for OpenAndroMaps and OpenStreetMap`() {
        val osm = PhoneOfflineBundlePoiSource.osm(setOf("huts", "water", "camping"))

        assertEquals("oam", PhoneOfflineBundlePoiSource.ALL.encode())
        assertEquals(PhoneOfflineBundlePoiSource.ALL, decodePhoneOfflineBundlePoiSource("oam"))
        assertEquals(osm, decodePhoneOfflineBundlePoiSource(osm.encode()))
    }

    @Test
    fun `bundles saved before the choice existed read as OpenAndroMaps`() {
        assertEquals(PhoneOfflineBundlePoiSource.ALL, decodePhoneOfflineBundlePoiSource(null))
        assertEquals(PhoneOfflineBundlePoiSource.ALL, decodePhoneOfflineBundlePoiSource("something else"))
        val legacy = PhoneInstalledBundle("a", "A", "A.map", "A.poi", installedAtMillis = 1L)
        assertEquals(PhoneOfflineBundlePoiSource.ALL, legacy.poiSource)
    }

    @Test
    fun `unknown categories are dropped and an OSM choice without any reads as OpenAndroMaps`() {
        assertEquals(setOf("peaks"), decodePhoneOfflineBundlePoiSource("osm:peaks,lighthouses").osmCategoryIds)
        assertEquals(PhoneOfflineBundlePoiSource.ALL, decodePhoneOfflineBundlePoiSource("osm:lighthouses"))
        assertEquals(PhoneOfflineBundlePoiSource.ALL, decodePhoneOfflineBundlePoiSource("osm:"))
    }

    @Test
    fun `the OSM choice starts from the essentials categories`() {
        assertEquals(setOf("huts", "water", "peaks"), PhoneOfflineBundlePoiSource.osm().osmCategoryIds)
    }

    @Test
    fun `OpenAndroMaps candidates are the earlier list unchanged`() {
        val existing = bundle(poiFileName = "Area.poi")
        val recovery = recovery(poiFileName = "Area-recovered.poi")

        assertEquals(
            phoneOfflineBundlePoiCandidateFileNames(area(), "Area.poi", "Area-recovered.poi"),
            phoneOfflineBundlePoiCandidates(selection(PhoneOfflineBundlePoiSource.ALL), existing, recovery),
        )
    }

    @Test
    fun `OSM candidates never include the OpenAndroMaps file`() {
        val existing = bundle(poiFileName = "Area.poi")

        val candidates = phoneOfflineBundlePoiCandidates(selection(PhoneOfflineBundlePoiSource.osm()), existing, null)

        assertTrue(candidates.filterNotNull().isEmpty())
    }

    @Test
    fun `an OSM file is reused only for the same categories`() {
        val source = PhoneOfflineBundlePoiSource.osm(setOf("huts"))
        val existing = bundle(poiFileName = "Area-osm.poi", poiSource = source)

        assertEquals(
            listOf("Area-osm.poi"),
            phoneOfflineBundlePoiCandidates(selection(source), existing, null).filterNotNull(),
        )
        assertTrue(
            phoneOfflineBundlePoiCandidates(selection(PhoneOfflineBundlePoiSource.osm(setOf("water"))), existing, null)
                .filterNotNull()
                .isEmpty(),
        )
    }

    @Test
    fun `an interrupted OSM run reuses its own file`() {
        val source = PhoneOfflineBundlePoiSource.osm(setOf("huts"))
        val recovery = recovery(poiFileName = "Area-osm.poi", poiSource = source)

        assertEquals(
            listOf("Area-osm.poi"),
            phoneOfflineBundlePoiCandidates(selection(source), bundle("Area.poi"), recovery).filterNotNull(),
        )
    }

    @Test
    fun `switching back to OpenAndroMaps does not reuse the OSM file`() {
        val existing = bundle(poiFileName = "Area-osm.poi", poiSource = PhoneOfflineBundlePoiSource.osm())

        val candidates = phoneOfflineBundlePoiCandidates(selection(PhoneOfflineBundlePoiSource.ALL), existing, null)

        assertFalse("Area-osm.poi" in candidates)
        assertTrue("Area.poi" in candidates)
    }

    @Test
    fun `a run without POI keeps the installed choice`() {
        val source = PhoneOfflineBundlePoiSource.osm(setOf("huts"))
        val existing = bundle(poiFileName = "Area-osm.poi", poiSource = source)
        val mapDataOnly = selection(PhoneOfflineBundlePoiSource.ALL).copy(includePoi = false)

        assertEquals(source, mapDataOnly.effectivePoiSource(existing))
        assertEquals(
            listOf("Area-osm.poi"),
            phoneOfflineBundlePoiCandidates(mapDataOnly, existing, null).filterNotNull(),
        )
    }

    @Test
    fun `stage plan builds OSM POI without the OpenAndroMaps zip`() {
        assertEquals(
            PhoneOfflineBundlePoiPlan.BUILD_FROM_OSM,
            phoneOfflineBundlePoiPlan(selection(PhoneOfflineBundlePoiSource.osm()), hasReusableFile = false),
        )
        assertEquals(
            PhoneOfflineBundlePoiPlan.DOWNLOAD_OPEN_ANDRO_MAPS,
            phoneOfflineBundlePoiPlan(selection(PhoneOfflineBundlePoiSource.ALL), hasReusableFile = false),
        )
        assertEquals(
            PhoneOfflineBundlePoiPlan.NONE,
            phoneOfflineBundlePoiPlan(selection(PhoneOfflineBundlePoiSource.osm()), hasReusableFile = true),
        )
        assertEquals(
            PhoneOfflineBundlePoiPlan.NONE,
            phoneOfflineBundlePoiPlan(selection(PhoneOfflineBundlePoiSource.osm()).copy(includePoi = false), false),
        )
    }

    @Test
    fun `record stores the fetch time of a freshly built OSM file only`() {
        val osm = PhoneOfflineBundlePoiSource.osm()
        val built = PhoneOfflineInstalledPoi("Area-osm.poi", reusedExisting = false)

        assertEquals(
            PhoneOfflineBundlePoiRecord(osm, NOW),
            phoneOfflineBundlePoiRecord(selection(osm), null, built, NOW) { 5L },
        )
        assertEquals(
            PhoneOfflineBundlePoiRecord(PhoneOfflineBundlePoiSource.ALL, null),
            phoneOfflineBundlePoiRecord(
                selection(PhoneOfflineBundlePoiSource.ALL),
                null,
                PhoneOfflineInstalledPoi("Area.poi", reusedExisting = false),
                NOW,
            ) { 5L },
        )
    }

    @Test
    fun `record of a reused OSM file keeps its earlier fetch time or falls back to the file date`() {
        val osm = PhoneOfflineBundlePoiSource.osm()
        val reused = PhoneOfflineInstalledPoi("Area-osm.poi", reusedExisting = true)
        val existing = bundle(poiFileName = "Area-osm.poi", poiSource = osm, poiFetchedAtMillis = 42L)

        val kept = phoneOfflineBundlePoiRecord(selection(osm), existing, reused, NOW) { 5L }
        val fromFile = phoneOfflineBundlePoiRecord(selection(osm), bundle("Area.poi"), reused, NOW) { 5L }

        assertEquals(42L, kept.fetchedAtMillis)
        assertEquals(5L, fromFile.fetchedAtMillis)
    }

    @Test
    fun `record of a run without POI keeps the installed source and time`() {
        val osm = PhoneOfflineBundlePoiSource.osm()
        val existing = bundle(poiFileName = "Area-osm.poi", poiSource = osm, poiFetchedAtMillis = 42L)

        val record =
            phoneOfflineBundlePoiRecord(
                selection(PhoneOfflineBundlePoiSource.ALL).copy(includePoi = false),
                existing,
                null,
                NOW,
            ) { 5L }

        assertEquals(PhoneOfflineBundlePoiRecord(osm, 42L), record)
        val noBundle = phoneOfflineBundlePoiRecord(selection(osm).copy(includePoi = false), null, null, NOW) { 5L }
        assertNull(noBundle.fetchedAtMillis)
    }

    @Test
    fun `OSM file name differs from the OpenAndroMaps file`() {
        assertEquals("Area-osm.poi", phoneOfflineBundleOsmPoiFileName(area()))
    }

    private fun selection(source: PhoneOfflineBundlePoiSource) = PhoneOfflineBundleSelection(area(), poiSource = source)

    private fun bundle(
        poiFileName: String,
        poiSource: PhoneOfflineBundlePoiSource = PhoneOfflineBundlePoiSource.ALL,
        poiFetchedAtMillis: Long? = null,
    ) = PhoneInstalledBundle(
        areaId = "area",
        areaLabel = "Area",
        mapFileName = "Area.map",
        poiFileName = poiFileName,
        installedAtMillis = 1L,
        poiSource = poiSource,
        poiFetchedAtMillis = poiFetchedAtMillis,
    )

    private fun recovery(
        poiFileName: String,
        poiSource: PhoneOfflineBundlePoiSource = PhoneOfflineBundlePoiSource.ALL,
    ) = PhoneOfflineBundleRecovery(
        areaId = "area",
        areaLabel = "Area",
        includeMap = true,
        includePoi = true,
        includeRouting = false,
        includeDem = false,
        includeRefugesInfo = false,
        demSource = PhoneOfflineDemSource.DEFAULT,
        phase = PhoneOfflineBundlePhase.DOWNLOADING_ROUTING,
        poiFileName = poiFileName,
        poiSource = poiSource,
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
        const val NOW = 1_000_000L
    }

    @Test
    fun `the POI choice stays after a rotation, even with every type switched off`() {
        val none = PhoneOfflineBundlePoiSource(PhoneOfflineBundlePoiSourceKind.OSM)
        listOf(PhoneOfflineBundlePoiSource.ALL, PhoneOfflineBundlePoiSource.osm(), none).forEach { source ->
            val state = PhoneOfflineBundlePoiSourceState().apply { chosen = source }
            assertEquals(source, PhoneOfflineBundlePoiSourceState.Saver.saveAndRestore(state)?.chosen)
        }
    }
}
