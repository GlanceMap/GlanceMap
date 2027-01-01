package com.glancemap.glancemapcompanionapp.map.recording

import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.recording.RecordingHybridElevationFilter
import com.glancemap.trailcore.recording.RecordingPoint
import com.glancemap.trailcore.recording.RecordingSessionLifecycleState
import com.glancemap.trailcore.recording.RecordingSessionPhase
import com.glancemap.trailcore.recording.fastestRecordingPointSegmentSpeedMps
import com.glancemap.trailcore.recording.recordingHaversineMeters
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneRecordingLiveStatisticsTest {
    @Test
    fun incrementalStatisticsMatchFullCalculationAfterAppendsRevisionsAndMissedUpdates() {
        val settings = PhoneGeneralSettings()
        val session = RecordingSessionLifecycleState(phase = RecordingSessionPhase.RECORDING, startedAtMillis = 1_000L)
        val cache = PhoneRecordingStatisticsCache()
        var points = emptyList<RecordingPoint>()
        var revision = 0L
        repeat(40) { index ->
            val next =
                point(index * 0.0001, 1_000L + index * 3_000L, startsNewSegment = index == 20)
                    .copy(elevationMeters = if (index % 7 == 0) null else 100.0 + index)
            points = points + next
            val previous = revision
            revision++
            val state =
                PhoneRecordingUiState(
                    session = session,
                    points = points,
                    pointsRevision = revision,
                    pointsBaseRevision = previous,
                    pointsChangedFromIndex = points.lastIndex,
                )
            assertCachedMatchesFull(state, settings, cache)
            val geometry = cache.geometry(state)
            val expectedLengths = expectedSegmentLengths(points)
            val expectedDistances = DoubleArray(points.size)
            for (i in 1 until points.size) expectedDistances[i] = expectedDistances[i - 1] + expectedLengths[i - 1]
            assertArrayEquals(expectedLengths, geometry.segmentLengths, 0.0)
            assertArrayEquals(expectedDistances, geometry.cumulativeDistances, 0.0)
            assertEquals(points.fastestRecordingPointSegmentSpeedMps(), geometry.fastestSpeedMps)
        }
        points = points.toMutableList().apply { this[35] = this[35].copy(location = GeoPoint(46.0, 0.01)) }
        val revised =
            PhoneRecordingUiState(
                session = session,
                points = points,
                pointsRevision = revision + 1,
                pointsBaseRevision = revision,
                pointsChangedFromIndex = 35,
            )
        assertCachedMatchesFull(revised, settings, cache)
        assertEquals(points.fastestRecordingPointSegmentSpeedMps(), cache.geometry(revised).fastestSpeedMps)
        revision++
        points = points.toMutableList().apply { this[10] = this[10].copy(location = GeoPoint(46.0, 0.003)) }
        revision++
        val missed =
            PhoneRecordingUiState(
                session = session,
                points = points,
                pointsRevision = revision + 1,
                pointsBaseRevision = revision,
                pointsChangedFromIndex = 10,
            )
        assertCachedMatchesFull(missed, settings, cache)
    }

    @Test
    fun idleStatisticsUseTheSelectedProfile() {
        val state = PhoneRecordingUiState()
        val settings = PhoneGeneralSettings(recordingActivity = PhoneActivityProfile.BIKE)
        val track = phoneRecordingTrackStatistics(state, settings)
        val statistics = phoneRecordingLiveStatistics(state, track, 1_000L)
        assertEquals(PhoneActivityProfile.BIKE.storageValue, statistics.activityProfile)
        assertNull(statistics.distanceMeters)
    }

    @Test
    fun liveTimingExcludesPausesAndLeavesUnavailableSensorsUnknown() {
        val state =
            PhoneRecordingUiState(
                session =
                    RecordingSessionLifecycleState(
                        phase = RecordingSessionPhase.PAUSED,
                        startedAtMillis = 1_000L,
                        pausedAtMillis = 11_000L,
                    ),
                distanceMeters = 100.0,
            )
        val track = phoneRecordingTrackStatistics(state, PhoneGeneralSettings())
        val statistics = phoneRecordingLiveStatistics(state, track, 21_000L)

        assertEquals(100.0, requireNotNull(statistics.distanceMeters), 0.0)
        assertEquals(10.0, requireNotNull(statistics.durationSeconds), 0.0)
        assertEquals(20.0, requireNotNull(statistics.totalDurationSeconds), 0.0)
        assertEquals(10.0, requireNotNull(statistics.averageSpeedMps), 0.0)
        assertNull(statistics.stepCount)
        assertNull(statistics.averageHeartRateBpm)
        assertNull(statistics.elevationGainMeters)
    }

    @Test
    fun liveTrackDoesNotCountTheGapBetweenSegmentsAsSpeed() {
        val points =
            listOf(
                point(0.0, 1_000L),
                point(0.001, 11_000L, startsNewSegment = true),
            )
        val state =
            PhoneRecordingUiState(
                session =
                    RecordingSessionLifecycleState(phase = RecordingSessionPhase.RECORDING, startedAtMillis = 1_000L),
                points = points,
            )
        val track = phoneRecordingTrackStatistics(state, PhoneGeneralSettings())
        val statistics = phoneRecordingLiveStatistics(state, track, 11_000L)
        assertNull(statistics.fastestSpeedMps)
        assertEquals(0.0, requireNotNull(statistics.caloriesGrossKcal), 0.0)
        assertEquals(2, statistics.pointCount)
    }

    @Test
    fun liveStepCountUsesActiveTimeForHikingCadence() {
        val state =
            PhoneRecordingUiState(
                session =
                    RecordingSessionLifecycleState(phase = RecordingSessionPhase.RECORDING, startedAtMillis = 1_000L),
            )
        val track = phoneRecordingTrackStatistics(state, PhoneGeneralSettings())
        val statistics = phoneRecordingLiveStatistics(state, track, 61_000L, stepCount = 90)
        assertEquals(90, statistics.stepCount)
        assertEquals(90, statistics.averageCadenceSpm)
    }

    @Test
    fun aRideCountsTheLuggageLiveAndOnceSavedAndAHikeDoesNot() {
        val session = RecordingSessionLifecycleState(phase = RecordingSessionPhase.RECORDING, startedAtMillis = 1_000L)
        val points = (0..6).map { point(longitude = it * 0.0005, timestamp = 1_000L + it * 10_000L) }
        val backpack = PhoneGeneralSettings(backpackWeightKg = 8f)
        val both = backpack.copy(luggageWeightKg = 12f)

        fun kcal(
            profile: PhoneActivityProfile,
            weights: PhoneGeneralSettings,
        ): Pair<Double, Double> {
            val state = PhoneRecordingUiState(session = session, points = points, activityProfile = profile)
            val saved =
                PhoneRecordedTraceSummaryInput(
                    state = state,
                    points = points,
                    profile = profile,
                    settings = PhoneRecordingSettings(),
                    gpsActiveDurationMillis = 60_000L,
                    sessionStepCount = null,
                    elevationDiagnostics = RecordingHybridElevationFilter().diagnostics(),
                    generalSettings = weights,
                    nowMillis = 61_000L,
                    heartRate = null,
                )
            val live = requireNotNull(phoneRecordingTrackStatistics(state, weights).caloriesGrossKcal)
            return live to buildPhoneRecordedTraceSummary(saved).caloriesGrossKcal
        }
        val ride = kcal(PhoneActivityProfile.BIKE, both)

        assertTrue(ride.first > kcal(PhoneActivityProfile.BIKE, backpack).first)
        assertEquals(ride.first, ride.second, 0.001)
        assertEquals(kcal(PhoneActivityProfile.HIKE, backpack), kcal(PhoneActivityProfile.HIKE, both))
    }

    private fun expectedSegmentLengths(points: List<RecordingPoint>): DoubleArray =
        DoubleArray((points.size - 1).coerceAtLeast(0)) { i ->
            if (points[i + 1].startsNewSegment) {
                0.0
            } else {
                recordingHaversineMeters(points[i].location, points[i + 1].location)
            }
        }

    private fun assertCachedMatchesFull(
        state: PhoneRecordingUiState,
        settings: PhoneGeneralSettings,
        cache: PhoneRecordingStatisticsCache,
    ) {
        val full = phoneRecordingTrackStatistics(state, settings)
        assertEquals(full, phoneRecordingTrackStatistics(state, settings, cache))
    }

    private fun point(
        longitude: Double,
        timestamp: Long,
        startsNewSegment: Boolean = false,
    ) = RecordingPoint(
        location = GeoPoint(46.0, longitude),
        elevationMeters = null,
        timeMillis = timestamp,
        accuracyMeters = 5f,
        speedMps = null,
        startsNewSegment = startsNewSegment,
    )
}
