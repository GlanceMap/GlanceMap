package com.glancemap.glancemapcompanionapp.map.mapsforge

import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.cos

class PhoneOfflineMapFeatureIdentificationTest {
    private val tap = GeoPoint(45.0, 6.0)

    @Test
    fun pointWithinToleranceWinsOverACloserLine() {
        val peakTags = mapOf("name" to "Pointe Percée", "natural" to "peak", "ele" to "2750")
        val peak = point(northMeters = 15.0, tags = peakTags)
        val trail = line(eastMeters = -50.0, northMeters = 2.0, toEastMeters = 50.0, tags = trailTags("GR 5"))

        val feature = pickPhoneOfflineMapFeature(listOf(trail, peak), tap, TOLERANCE_METERS)

        assertEquals("Pointe Percée", feature?.name)
        assertEquals(PhoneOfflineMapFeatureKind.POINT, feature?.kind)
        assertEquals(PhoneOfflineMapFeatureType.PEAK, feature?.type)
        assertEquals(2750, feature?.elevationMeters)
    }

    @Test
    fun pointOutsideToleranceFallsBackToTheNearestLine() {
        val farPeak = point(northMeters = 60.0, tags = mapOf("name" to "Far peak", "natural" to "peak"))
        val nearTrail = line(eastMeters = -50.0, northMeters = 5.0, toEastMeters = 50.0, tags = trailTags("Near"))
        val farTrail = line(eastMeters = -50.0, northMeters = -20.0, toEastMeters = 50.0, tags = trailTags("Far"))

        val feature = pickPhoneOfflineMapFeature(listOf(farPeak, farTrail, nearTrail), tap, TOLERANCE_METERS)

        assertEquals("Near", feature?.name)
        assertEquals(PhoneOfflineMapFeatureKind.LINE, feature?.kind)
        assertEquals(PhoneOfflineMapFeatureType.TRAIL, feature?.type)
        // The reported location is the closest point on the trail, straight north of the tap.
        assertEquals(tap.longitude, feature!!.location.longitude, 1e-7)
        assertEquals(5.0, (feature.location.latitude - tap.latitude) * METERS_PER_DEGREE, 0.01)
    }

    @Test
    fun smallestContainingAreaIsChosenWhenNoPointOrLineIsNear() {
        val forest = square(halfSizeMeters = 500.0, tags = mapOf("name" to "Big forest", "landuse" to "forest"))
        val lake = square(halfSizeMeters = 80.0, tags = mapOf("name" to "Lac Blanc", "natural" to "water"))

        val feature = pickPhoneOfflineMapFeature(listOf(forest, lake), tap, TOLERANCE_METERS)

        assertEquals("Lac Blanc", feature?.name)
        assertEquals(PhoneOfflineMapFeatureKind.AREA, feature?.kind)
        assertEquals(PhoneOfflineMapFeatureType.LAKE, feature?.type)
    }

    @Test
    fun areaHoleAndOutsideAreNotHits() {
        val outerRing = squareRing(halfSizeMeters = 200.0)
        val holeRing = squareRing(halfSizeMeters = 50.0)
        val withHole =
            PhoneOfflineMapFeatureCandidate(
                tags = mapOf("name" to "Forest with clearing", "natural" to "wood"),
                rings = listOf(outerRing, holeRing),
                isPoint = false,
            )
        val elsewhere =
            square(
                halfSizeMeters = 50.0,
                centerEastMeters = 500.0,
                tags = mapOf("name" to "Other lake", "natural" to "water"),
            )

        assertNull(pickPhoneOfflineMapFeature(listOf(withHole, elsewhere), tap, TOLERANCE_METERS))
    }

    @Test
    fun closedRoadLoopIsALineNotAFilledArea() {
        val roundabout = square(halfSizeMeters = 100.0, tags = mapOf("name" to "Rond-point", "highway" to "primary"))

        assertNull(pickPhoneOfflineMapFeature(listOf(roundabout), tap, TOLERANCE_METERS))
    }

    @Test
    fun unnamedAndAdministrativeFeaturesAreIgnoredButLineRefsAreNames() {
        val unnamedPeak = point(northMeters = 2.0, tags = mapOf("natural" to "peak"))
        val boundaryTags = mapOf("name" to "Commune", "boundary" to "administrative")
        val boundary = line(eastMeters = -50.0, northMeters = 1.0, toEastMeters = 50.0, tags = boundaryTags)
        val roadTags = mapOf("ref" to "D 902", "highway" to "secondary")
        val road = line(eastMeters = -50.0, northMeters = 8.0, toEastMeters = 50.0, tags = roadTags)

        val feature = pickPhoneOfflineMapFeature(listOf(unnamedPeak, boundary, road), tap, TOLERANCE_METERS)

        assertEquals("D 902", feature?.name)
        assertEquals(PhoneOfflineMapFeatureType.ROAD, feature?.type)
    }

    @Test
    fun namedRoadKeepsItsNumberAndARefTitleIsNotRepeated() {
        val tags = mapOf("name" to "Schweinfurter Straße", "ref" to "B 8", "highway" to "primary")
        val road = line(eastMeters = -50.0, northMeters = 5.0, toEastMeters = 50.0, tags = tags)
        val numberOnly =
            line(eastMeters = -50.0, northMeters = 5.0, toEastMeters = 50.0, tags = tags - "name")
        val numberedTrailTags = trailTags("Sentier") + ("ref" to "12")
        val trail = line(eastMeters = -50.0, northMeters = 5.0, toEastMeters = 50.0, tags = numberedTrailTags)

        val named = pickPhoneOfflineMapFeature(listOf(road), tap, TOLERANCE_METERS)
        assertEquals("Schweinfurter Straße", named?.name)
        assertEquals("B 8", named?.roadNumber)
        assertNull(pickPhoneOfflineMapFeature(listOf(numberOnly), tap, TOLERANCE_METERS)?.roadNumber)
        assertNull(pickPhoneOfflineMapFeature(listOf(trail), tap, TOLERANCE_METERS)?.roadNumber)
    }

    @Test
    fun houseNumberNearTheTapIsAddedToAStreetButNotToAnotherNamedPoint() {
        val streetTags = mapOf("name" to "Rue A", "highway" to "residential")
        val street = line(-50.0, northMeters = 8.0, toEastMeters = 50.0, tags = streetTags)
        val house = point(northMeters = 4.0, tags = mapOf("addr:housenumber" to "12 a"))
        val farHouse = point(northMeters = 20.0, tags = mapOf("addr:housenumber" to "14"))
        val peak = point(northMeters = 10.0, tags = mapOf("name" to "Peak", "natural" to "peak"))
        val shopTags = mapOf("name" to "Shop", "shop" to "bakery", "addr:housenumber" to "3")
        val shop = point(northMeters = 1.0, tags = shopTags)

        val onStreet = pickPhoneOfflineMapFeature(listOf(street, farHouse, house), tap, TOLERANCE_METERS)
        assertEquals("Rue A", onStreet?.name)
        assertEquals("12 a", onStreet?.houseNumber)
        assertNull(pickPhoneOfflineMapFeature(listOf(street, farHouse), tap, TOLERANCE_METERS)?.houseNumber)
        assertNull(pickPhoneOfflineMapFeature(listOf(house, peak), tap, TOLERANCE_METERS)?.houseNumber)
        assertEquals("3", pickPhoneOfflineMapFeature(listOf(house, shop), tap, TOLERANCE_METERS)?.houseNumber)
    }

    @Test
    fun houseNumberAloneIsAFeatureAndTheBuildingUnderTheTapWins() {
        val building = square(halfSizeMeters = 8.0, tags = mapOf("building" to "yes", "addr:housenumber" to "7"))
        // Map files often leave a clipped building's outline open.
        val openBuilding = building.copy(rings = building.rings.map { it.dropLast(1) })
        val neighbour = point(northMeters = 2.0, tags = mapOf("addr:housenumber" to "9"))

        listOf(building, openBuilding).forEach { candidate ->
            val feature = pickPhoneOfflineMapFeature(listOf(neighbour, candidate), tap, TOLERANCE_METERS)
            assertEquals("7", feature?.name)
            assertEquals(PhoneOfflineMapFeatureType.HOUSE, feature?.type)
            assertNull(feature?.houseNumber)
        }
    }

    @Test
    fun reusedHouseNumberFieldsAreNotHouseNumbers() {
        listOf("highway" to "motorway_junction", "highway" to "emergency_access_point", "hike_node" to "yes").forEach {
            val marker = point(northMeters = 1.0, tags = mapOf("addr:housenumber" to "62", it))
            assertNull(pickPhoneOfflineMapFeature(listOf(marker), tap, TOLERANCE_METERS))
        }
    }

    @Test
    fun invalidToleranceFindsNothing() {
        val peak = point(northMeters = 0.0, tags = mapOf("name" to "Here", "natural" to "peak"))

        assertNull(pickPhoneOfflineMapFeature(listOf(peak), tap, 0.0))
        assertNull(pickPhoneOfflineMapFeature(listOf(peak), tap, Double.NaN))
    }

    @Test
    fun typesFollowCommonOsmTags() {
        assertEquals(PhoneOfflineMapFeatureType.PASS, phoneOfflineMapFeatureType(mapOf("natural" to "saddle")))
        assertEquals(PhoneOfflineMapFeatureType.PASS, phoneOfflineMapFeatureType(mapOf("mountain_pass" to "yes")))
        assertEquals(PhoneOfflineMapFeatureType.HUT, phoneOfflineMapFeatureType(mapOf("tourism" to "alpine_hut")))
        assertEquals(PhoneOfflineMapFeatureType.STREAM, phoneOfflineMapFeatureType(mapOf("waterway" to "stream")))
        assertEquals(PhoneOfflineMapFeatureType.TRACK, phoneOfflineMapFeatureType(mapOf("highway" to "track")))
        assertEquals(PhoneOfflineMapFeatureType.PLACE, phoneOfflineMapFeatureType(mapOf("place" to "hamlet")))
        assertEquals(PhoneOfflineMapFeatureType.LAKE, phoneOfflineMapFeatureType(mapOf("natural" to "water_tiny")))
        assertEquals(PhoneOfflineMapFeatureType.WATERFALL, phoneOfflineMapFeatureType(mapOf("natural" to "waterfall")))
        assertEquals(PhoneOfflineMapFeatureType.OTHER, phoneOfflineMapFeatureType(mapOf("building" to "yes")))
    }

    @Test
    fun idleTapMatchesOnlyTheSameRecentTap() {
        val idle = PhoneMapIdleTap(PhoneMapCoordinate(45.0, 6.0), atUptimeMillis = 10_000L, toggledToolbar = false)
        val sameTap = query(PhoneMapCoordinate(45.0, 6.0))
        val otherTap = query(PhoneMapCoordinate(45.001, 6.0))

        assertTrue(idle.matches(sameTap, nowUptimeMillis = 10_350L))
        assertFalse(idle.matches(sameTap, nowUptimeMillis = 12_000L))
        assertFalse(idle.matches(sameTap, nowUptimeMillis = 9_000L))
        assertFalse(idle.matches(otherTap, nowUptimeMillis = 10_350L))
    }

    private fun query(point: PhoneMapCoordinate) =
        PhoneOfflineMapFeatureQuery(
            mapFile = File("unused.map"),
            point = point,
            zoom = 14,
            tileSizePx = 512,
            toleranceMeters = TOLERANCE_METERS,
        )

    private fun offset(
        eastMeters: Double,
        northMeters: Double,
    ): GeoPoint =
        GeoPoint(
            latitude = tap.latitude + northMeters / METERS_PER_DEGREE,
            longitude = tap.longitude + eastMeters / (METERS_PER_DEGREE * cos(Math.toRadians(tap.latitude))),
        )

    private fun point(
        northMeters: Double,
        tags: Map<String, String>,
    ) = PhoneOfflineMapFeatureCandidate(tags, listOf(listOf(offset(0.0, northMeters))), isPoint = true)

    private fun line(
        eastMeters: Double,
        northMeters: Double,
        toEastMeters: Double,
        tags: Map<String, String>,
    ) = PhoneOfflineMapFeatureCandidate(
        tags,
        listOf(listOf(offset(eastMeters, northMeters), offset(toEastMeters, northMeters))),
        isPoint = false,
    )

    private fun squareRing(
        halfSizeMeters: Double,
        centerEastMeters: Double = 0.0,
    ): List<GeoPoint> {
        val west = centerEastMeters - halfSizeMeters
        val east = centerEastMeters + halfSizeMeters
        return listOf(
            offset(west, -halfSizeMeters),
            offset(east, -halfSizeMeters),
            offset(east, halfSizeMeters),
            offset(west, halfSizeMeters),
            offset(west, -halfSizeMeters),
        )
    }

    private fun square(
        halfSizeMeters: Double,
        tags: Map<String, String>,
        centerEastMeters: Double = 0.0,
    ) = PhoneOfflineMapFeatureCandidate(tags, listOf(squareRing(halfSizeMeters, centerEastMeters)), isPoint = false)

    private fun trailTags(name: String) = mapOf("name" to name, "highway" to "path")

    private companion object {
        const val TOLERANCE_METERS = 30.0
        const val METERS_PER_DEGREE = 111_320.0
    }
}
