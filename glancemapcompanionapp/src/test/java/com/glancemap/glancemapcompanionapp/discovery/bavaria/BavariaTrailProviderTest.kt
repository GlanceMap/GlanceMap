package com.glancemap.glancemapcompanionapp.discovery.bavaria

import com.glancemap.glancemapcompanionapp.discovery.TrailDiscoveryQuery
import com.glancemap.glancemapcompanionapp.discovery.TrailOrigin
import com.glancemap.glancemapcompanionapp.discovery.TrailSign
import com.glancemap.glancemapcompanionapp.discovery.TrailSignColor
import com.glancemap.trailcore.geo.GeoPoint
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class BavariaTrailProviderTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val here = BavariaGrid.toGeoPoint(600_000.0, 5_300_000.0)
    private val query = TrailDiscoveryQuery(here, radiusMeters = 2000)
    private val round =
        TestPiece(
            "7",
            "weiß auf rot W2 (Achrundweg)",
            planar(0 to 0, 1000 to 0, 1000 to 1000, 0 to 1000, 0 to 0),
            region = "Gemeinde A/Gemeinde B",
        )
    private val oneWay = TestPiece("8", "Seeweg", planar(0 to 500, 1500 to 500))
    private val pieces =
        listOf(planar(0 to 0, 300 to 0), planar(900 to 0, 1500 to 0)).map { TestPiece("9", "642", it) }

    @Test
    fun aSearchFindsWhatRunsThroughTheAreaWithItsStartAndKind() =
        runBlocking {
            val far = TestPiece("10", "Weit weg", planar(50_000 to 0, 51_000 to 0))
            val result = provider(listOf(round, oneWay, far) + pieces).discover(query)
            assertTrue(result.complete)
            val trails = result.trails.associateBy { it.trail.id }
            assertEquals(setOf("by:7", "by:8", "by:9"), trails.keys)
            assertEquals(true, trails.getValue("by:7").ends?.isLoop)
            assertEquals(false, trails.getValue("by:8").ends?.isLoop)
            // In pieces, so where it starts is not known.
            assertNull(trails.getValue("by:9").ends)

            val trail = trails.getValue("by:7").trail
            assertEquals("Achrundweg", trail.title)
            assertEquals(TrailSign("W2", TrailSignColor.RED, TrailSignColor.WHITE), trail.sign)
            assertEquals("Gemeinde A / Gemeinde B", trail.description)
            assertEquals(TrailOrigin.BAVARIA, trail.source.origin)
        }

    @Test
    fun anOpenedTrailHasItsMeasuredLengthAndHeightsOnlyWhereAllAreKnown() =
        runBlocking {
            val level = provider(listOf(round)) { 700.0 }
            val found =
                level
                    .discover(query)
                    .trails
                    .single()
                    .trail
            val detail = level.detail(found, heights = true)
            assertTrue(detail.canSave)
            assertEquals(4000.0, detail.distanceMeters!!, 0.5)
            assertTrue(detail.geometry.all { it.elevationMeters != null })
            assertNull(detail.difficulty)
            assertTrue(level.detail(found, heights = false).geometry.all { it.elevationMeters == null })

            val partly = provider(listOf(round)) { point -> 700.0.takeIf { point.longitude < here.longitude + 0.005 } }
            val flat = partly.detail(found, heights = true)
            assertTrue(flat.geometry.all { it.elevationMeters == null })
            assertEquals(4000.0, flat.distanceMeters!!, 0.5)
        }

    @Test
    fun aHillBetweenTwoFarPointsIsClimbed() =
        runBlocking {
            val middle = BavariaGrid.toGeoPoint(600_750.0, 5_300_500.0)
            val hill = { point: GeoPoint -> if (point.longitude > middle.longitude) 800.0 else 700.0 }
            val back = TestPiece("8", "Seeweg", planar(0 to 500, 1500 to 500))
            val provider = provider(listOf(back), hill)
            val trail =
                provider
                    .discover(query)
                    .trails
                    .single()
                    .trail
            assertTrue(provider.detail(trail, heights = true).geometry.size > 20)
        }

    @Test
    fun aTrailInPiecesSaysSo() =
        runBlocking {
            val provider = provider(pieces)
            val trail =
                provider
                    .discover(query)
                    .trails
                    .single()
                    .trail
            val detail = provider.detail(trail, heights = true)
            assertTrue(detail.hasGaps)
            assertEquals(1, detail.geometry.count { it.startsNewSegment })
        }

    @Test
    fun withoutTheFileItFailsLikeAnyOtherSource() {
        val provider = BavariaTrailProvider({ null }, { null })
        assertTrue(runCatching { runBlocking { provider.discover(query) } }.exceptionOrNull() is IOException)
    }

    @Test
    fun aSignIsReadOnlyWhenTheNameSpellsItOut() {
        assertEquals(TrailSign("642"), bavariaName("642").sign)
        assertEquals("642", bavariaName("642").title)
        val town = bavariaName("schwarz auf gelb 3a (Rund um den See)")
        assertEquals(TrailSign("3a", TrailSignColor.YELLOW, TrailSignColor.BLACK), town.sign)
        assertEquals("Rund um den See", town.title)
        listOf(
            "König-Ludwig-Weg",
            "rotes Kreuz auf weiß",
            "weiß auf rot Dreieck",
            "türkis auf weiß 4",
            "Rundweg 12",
            "",
        ).forEach { name ->
            assertNull(name, bavariaName(name).sign)
            assertEquals(name, bavariaName(name).title)
        }
    }

    @Test
    fun theDownloadIsOfferedInAndRightBesideBavariaOnly() {
        listOf(48.14 to 11.58, 47.49 to 11.10, 47.63 to 13.0, 50.31 to 11.91, 48.57 to 13.46)
            .forEach { (latitude, longitude) -> assertTrue("$latitude", touches(latitude, longitude)) }
        listOf(47.27 to 11.39, 46.65 to 7.95, 48.78 to 9.18, 50.08 to 14.43, 47.25 to 9.6)
            .forEach { (latitude, longitude) -> assertFalse("$latitude", touches(latitude, longitude)) }
        assertNotNull(TrailOrigin.covering(query).find { it == TrailOrigin.BAVARIA })
    }

    private fun touches(
        latitude: Double,
        longitude: Double,
    ) = touchesBavaria(TrailDiscoveryQuery(GeoPoint(latitude, longitude), radiusMeters = 2000))

    private fun provider(
        local: List<TestPiece>,
        heightAt: (GeoPoint) -> Double? = { null },
    ): BavariaTrailProvider {
        val target = folder.newFile()
        BavariaConverter {}.convert(bavariaArchive(folder.newFile(), local = local), target, 1000)
        val file = BavariaTrailFile.open(target)
        return BavariaTrailProvider({ file }, heightAt)
    }
}
