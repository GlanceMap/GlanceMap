package com.glancemap.trailcore.recording

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import com.glancemap.trailcore.profile.buildTrailRouteProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlannedRouteCaloriesTest {
    @Test
    fun emptyOrZeroLengthSectionHasNoEnergy() {
        val profile = buildTrailRouteProfile(flatRoute(kilometers = 2.0, spacingMeters = 50.0))

        assertEquals(0.0, profile.estimatePlannedCalories(500.0, 500.0, 75f, 8f).grossKcal, 0.0)
        val empty = buildTrailRouteProfile(emptyList())
        assertEquals(0.0, empty.estimatePlannedCalories(0.0, 10.0, 75f, 8f).grossKcal, 0.0)
    }

    @Test
    fun plannedFlatSectionMatchesTheRecordingModelOnTheSamePacedTimeline() {
        val profile = buildTrailRouteProfile(flatRoute(kilometers = 5.0, spacingMeters = 50.0))
        val timed =
            profile.points.mapIndexed { index, point ->
                RecordingPoint(
                    location = point.location,
                    elevationMeters = point.elevationMeters,
                    timeMillis = (profile.cumulativeEstimatedDurationSeconds[index] * 1_000.0).toLong(),
                    accuracyMeters = null,
                    speedMps = null,
                )
            }

        val planned = profile.estimatePlannedCalories(0.0, profile.totalDistanceMeters, 75f, 8f)
        val recorded = estimateRecordingCalories(timed, 75f, 8f)

        assertEquals(recorded.grossKcal, planned.grossKcal, recorded.grossKcal * 0.005)
    }

    @Test
    fun sparseRoutedGpxIsSplitSoTheSegmentCapDoesNotDistortIt() {
        val dense = buildTrailRouteProfile(flatRoute(kilometers = 6.0, spacingMeters = 50.0))
        val sparse = buildTrailRouteProfile(flatRoute(kilometers = 6.0, spacingMeters = 3_000.0))

        val denseKcal = dense.estimatePlannedCalories(0.0, dense.totalDistanceMeters, 75f, 8f).grossKcal
        val sparseKcal = sparse.estimatePlannedCalories(0.0, sparse.totalDistanceMeters, 75f, 8f).grossKcal

        assertEquals(denseKcal, sparseKcal, denseKcal * 0.01)
    }

    @Test
    fun climbingAndHeavierPackCostMoreThanTheSameFlatDistance() {
        val flat = buildTrailRouteProfile(flatRoute(kilometers = 4.0, spacingMeters = 50.0))
        val climb = buildTrailRouteProfile(flatRoute(kilometers = 4.0, spacingMeters = 50.0, gradePercent = 10.0))

        val flatKcal = flat.estimatePlannedCalories(0.0, flat.totalDistanceMeters, 75f, 8f).grossKcal
        val climbKcal = climb.estimatePlannedCalories(0.0, climb.totalDistanceMeters, 75f, 8f).grossKcal
        val heavyKcal = flat.estimatePlannedCalories(0.0, flat.totalDistanceMeters, 75f, 18f).grossKcal

        assertTrue(climbKcal > flatKcal * 1.5)
        assertTrue(heavyKcal > flatKcal)
    }

    @Test
    fun aRideAddsLuggageToTheBackpackAndAHikeLeavesItOut() {
        val climb = buildTrailRouteProfile(flatRoute(kilometers = 4.0, spacingMeters = 50.0, gradePercent = 5.0))

        fun kcal(
            backpack: Float,
            luggage: Float,
            activity: String,
        ) = climb
            .estimatePlannedCalories(
                startDistanceMeters = 0.0,
                endDistanceMeters = climb.totalDistanceMeters,
                userWeightKg = 75f,
                backpackWeightKg = backpack,
                activityProfile = activity,
                luggageWeightKg = luggage,
            ).grossKcal
        val bike = RecordingSettings.ACTIVITY_PROFILE_BIKE
        val hike = RecordingSettings.DEFAULT_ACTIVITY_PROFILE

        assertEquals(kcal(20f, 0f, bike), kcal(8f, 12f, bike), 0.001)
        assertEquals(kcal(20f, 0f, bike), kcal(0f, 20f, bike), 0.001)
        assertEquals(kcal(8f, 0f, hike), kcal(8f, 12f, hike), 0.0)
        // Each keeps its own limit, so a full backpack does not hide the bags on the bike.
        assertTrue(kcal(40f, 15f, bike) > kcal(40f, 0f, bike))
    }

    @Test
    fun sectionOfAUniformRouteScalesWithItsShare() {
        val profile = buildTrailRouteProfile(flatRoute(kilometers = 8.0, spacingMeters = 50.0))

        val whole = profile.estimatePlannedCalories(0.0, profile.totalDistanceMeters, 75f, 8f).grossKcal
        val firstQuarter = profile.estimatePlannedCalories(0.0, profile.totalDistanceMeters / 4.0, 75f, 8f).grossKcal

        assertEquals(whole / 4.0, firstQuarter, whole * 0.01)
    }

    @Test
    fun dayEnergyAddsTheActivityToA24HourRestingBaseline() {
        val activity = RecordingCalorieEstimate(grossKcal = 1_500.0, activeKcal = 1_200.0, restingKcal = 300.0)

        assertEquals(1_200.0 + 70.0 * 24.0, plannedDayEnergyKcal(activity, 70f), 0.001)
        assertEquals(70.0 * 24.0, plannedDayEnergyKcal(RecordingCalorieEstimate(), 70f), 0.001)
    }

    private fun flatRoute(
        kilometers: Double,
        spacingMeters: Double,
        gradePercent: Double = 0.0,
    ): List<TrailPoint> {
        val count = (kilometers * 1_000.0 / spacingMeters).toInt()
        return (0..count).map { index ->
            val meters = index * spacingMeters
            TrailPoint(
                location = GeoPoint(45.0, 6.0 + meters / METERS_PER_DEGREE_LONGITUDE_AT_45),
                elevationMeters = 1_000.0 + meters * gradePercent / 100.0,
            )
        }
    }

    private companion object {
        const val METERS_PER_DEGREE_LONGITUDE_AT_45 = 78_847.0
    }
}
