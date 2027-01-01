package com.glancemap.glancemapcompanionapp.map.gpx

import com.glancemap.glancemapcompanionapp.routes.ParsedCompanionRoute
import com.glancemap.glancemapcompanionapp.routes.RecordedActivityStatistics
import com.glancemap.glancemapcompanionapp.routes.RouteWaypoint
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailGuidanceHint
import com.glancemap.trailcore.profile.TrailGuidanceHintSource
import com.glancemap.trailcore.profile.TrailPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.lang.reflect.Modifier

class PhoneGpxParsedStoreTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val directory get() = File(temporaryFolder.root, "parsed-gpx")

    @Test
    fun everythingReadFromAGpxComesBackAsItWas() {
        store().save("full", FULL)
        store().save("bare", BARE)

        assertEquals(FULL, store().load("full"))
        assertEquals(BARE, store().load("bare"))
    }

    /** A new field must be added to the store, or the map would silently lose it from the second start on. */
    @Test
    fun theStoreKnowsEveryField() {
        assertEquals(4, fieldCount(ParsedCompanionRoute::class.java))
        assertEquals(3, fieldCount(RouteWaypoint::class.java))
        assertEquals(7, fieldCount(TrailPoint::class.java))
        assertEquals(3, fieldCount(TrailGuidanceHint::class.java))
        assertEquals(2, fieldCount(GeoPoint::class.java))
        assertEquals(19, fieldCount(RecordedActivityStatistics::class.java))
    }

    @Test
    fun aDamagedFileOrOneFromAnotherVersionIsNotUsed() {
        store().save("track", FULL)
        val file = File(directory, "track")
        val good = file.readBytes()

        assertNull(store(stamp = 2L).load("track"))
        listOf(ByteArray(0), good.copyOf(10), good.copyOf(good.size / 2), good.copyOf().also { it[30] = 99 })
            .forEach { damaged ->
                file.writeBytes(damaged)
                assertNull(store().load("track"))
            }
        file.writeBytes(good)
        assertEquals(FULL, store().load("track"))
    }

    @Test
    fun theLeastRecentlyUsedFilesGoWhenTheStoreIsFull() {
        store().save("old", FULL)
        val size = File(directory, "old").length()
        val small = store(maxBytes = size * 2)
        store().save("used", FULL)
        File(directory, "old").setLastModified(1_000_000L)
        File(directory, "used").setLastModified(2_000_000L)

        small.save("new", FULL)

        assertNull(small.load("old"))
        assertNotNull(small.load("used"))
        assertNotNull(small.load("new"))
    }

    @Test
    fun theNextStartUsesTheStoredFileAndAChangedGpxIsReadAgain() {
        val first = PhoneGpxContentCache(store = store()).parseContents(gpx(45.1))
        // Only the stored copy holds this title, so it shows where the next start reads from.
        val hash = directory.list().orEmpty().single()
        store().save(hash, first.copy(title = "stored"))

        val next = PhoneGpxContentCache(store = store())

        assertEquals("stored", next.parseContents(gpx(45.1)).title)
        assertEquals(
            45.2,
            next
                .parseContents(gpx(45.2))
                .points
                .last()
                .location.latitude,
            0.0,
        )
    }

    private fun store(
        stamp: Long = 1L,
        maxBytes: Long = Long.MAX_VALUE,
    ) = PhoneGpxParsedStore(directory, stamp, maxBytes)

    private fun fieldCount(type: Class<*>): Int = type.declaredFields.count { !Modifier.isStatic(it.modifiers) }

    private fun gpx(lastLatitude: Double): ByteArray =
        (
            """<gpx version="1.1"><trk><trkseg><trkpt lat="45.0" lon="6.0"/>""" +
                """<trkpt lat="$lastLatitude" lon="6.1"/></trkseg></trk></gpx>"""
        ).toByteArray()

    private companion object {
        val BARE = ParsedCompanionRoute(title = null, points = emptyList(), waypoints = emptyList())
        val FULL =
            ParsedCompanionRoute(
                title = "Tour du Mont-Blanc – été",
                points =
                    listOf(
                        TrailPoint(GeoPoint(45.0, 6.0)),
                        TrailPoint(
                            location = GeoPoint(45.123456789, -6.987654321),
                            elevationMeters = 2_469.5,
                            startsNewSegment = true,
                            guidanceHint = TrailGuidanceHint("TL", "Turn left", TrailGuidanceHintSource.GPX_SYMBOL),
                            hasTimestamp = true,
                            timestampMillis = 1_790_000_000_123L,
                            hasPlaybackDiscontinuity = true,
                        ),
                        TrailPoint(
                            location = GeoPoint(45.2, 6.2),
                            guidanceHint = TrailGuidanceHint(null, null, TrailGuidanceHintSource.BROUTER),
                        ),
                    ),
                waypoints =
                    listOf(
                        RouteWaypoint(GeoPoint(45.1, 6.1), "Refuge", "x".repeat(70_000)),
                        RouteWaypoint(GeoPoint(45.2, 6.2), null, null),
                    ),
                activityStatistics =
                    RecordedActivityStatistics(
                        activityProfile = "HIKE",
                        pointCount = 3,
                        distanceMeters = 1.5,
                        durationSeconds = 2.5,
                        totalDurationSeconds = 3.5,
                        elevationGainMeters = 4.5,
                        elevationLossMeters = 5.5,
                        averageSpeedMps = 6.5,
                        fastestSpeedMps = 7.5,
                        averageHeartRateBpm = 8,
                        maxHeartRateBpm = 9,
                        averagePowerWatts = 10,
                        maxPowerWatts = 11,
                        averageCadenceSpm = 12,
                        maxCadenceSpm = 13,
                        stepCount = 14,
                        caloriesGrossKcal = 15.5,
                        caloriesActiveKcal = 16.5,
                        caloriesRestingKcal = null,
                    ),
            )
    }
}
