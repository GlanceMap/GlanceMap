package com.glancemap.glancemapcompanionapp.health

import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.CyclingPedalingCadenceRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ElevationGainedRecord
import androidx.health.connect.client.records.ExerciseRouteResult
import androidx.health.connect.client.records.ExerciseSegment
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.PowerRecord
import androidx.health.connect.client.records.SpeedRecord
import androidx.health.connect.client.records.StepsCadenceRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import com.glancemap.glancemapcompanionapp.routes.RecordedActivityStatistics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant

/** Made-up values only. The library checks each record's limits, so building one here also tests those. */
class HealthConnectRecordsTest {
    private val totals =
        RecordedActivityStatistics(
            distanceMeters = 5_000.0,
            elevationGainMeters = 300.0,
            caloriesActiveKcal = 400.0,
            caloriesGrossKcal = 500.0,
        )
    private val bare = listOf(point(0), point(60), point(120))
    private val measured =
        bare.map { it.copy(speedMps = 1.5, heartRateBpm = 120, cadence = 100.0, powerWatts = 200.0) }

    private fun point(seconds: Long) = HealthRoutePoint(Instant.ofEpochSecond(seconds), 45.0, 6.0, 1_000.0)

    private fun upload(
        points: List<HealthRoutePoint> = measured,
        statistics: RecordedActivityStatistics = totals,
        granted: Set<String> = healthConnectPermissions,
        profile: String? = "HIKE",
    ) = healthConnectUpload(HealthRecordedActivity(profile, points), statistics, "Test", granted)

    private inline fun <reified T> HealthConnectUpload.only(): T = records.filterIsInstance<T>().single()

    private val ExerciseSessionRecord.routeSize: Int
        get() = (exerciseRouteResult as? ExerciseRouteResult.Data)?.exerciseRoute?.route?.size ?: 0

    @Test
    fun everythingRecordedIsSent() {
        val upload = upload()
        assertTrue(upload.notSent.isEmpty())
        val session = upload.only<ExerciseSessionRecord>()
        assertEquals(ExerciseSessionRecord.EXERCISE_TYPE_HIKING, session.exerciseType)
        assertEquals(3, session.routeSize)
        assertEquals(5_000.0, upload.only<DistanceRecord>().distance.inMeters, 0.0)
        assertEquals(300.0, upload.only<ElevationGainedRecord>().elevation.inMeters, 0.0)
        assertEquals(400.0, upload.only<ActiveCaloriesBurnedRecord>().energy.inKilocalories, 0.001)
        assertEquals(500.0, upload.only<TotalCaloriesBurnedRecord>().energy.inKilocalories, 0.001)
        assertEquals(listOf(120L, 120L, 120L), upload.only<HeartRateRecord>().samples.map { it.beatsPerMinute })
        val speed = upload.only<SpeedRecord>().samples.first()
        assertEquals(1.5, speed.speed.inMetersPerSecond, 0.0)
        val power = upload.only<PowerRecord>().samples.first()
        assertEquals(200.0, power.power.inWatts, 0.0)
        val cadence = upload.only<StepsCadenceRecord>().samples.first()
        assertEquals(100.0, cadence.rate, 0.0)
    }

    @Test
    fun aBikesCadenceIsPedallingCadence() {
        val upload = upload(profile = "bike")
        val cadence = upload.only<CyclingPedalingCadenceRecord>().samples.first()
        assertEquals(100.0, cadence.revolutionsPerMinute, 0.0)
        assertFalse(upload.records.any { it is StepsCadenceRecord })
        assertEquals(ExerciseSessionRecord.EXERCISE_TYPE_BIKING, upload.only<ExerciseSessionRecord>().exerciseType)
        assertEquals(
            HEALTH_WORKOUT_PERMISSION,
            HealthPermission.getWritePermission(CyclingPedalingCadenceRecord::class),
        )
    }

    @Test
    fun whatWasNotRecordedIsNeitherSentNorReportedMissing() {
        val upload = upload(bare, RecordedActivityStatistics(distanceMeters = 0.0), setOf(HEALTH_WORKOUT_PERMISSION))
        assertEquals(0, upload.only<ExerciseSessionRecord>().routeSize)
        assertEquals(1, upload.records.size)
        assertEquals(listOf(HealthDataType.ROUTE), upload.notSent)
    }

    @Test
    fun samplesOutsideTheLimitsAreLeftOut() {
        val bad = point(60).copy(speedMps = -1.0, heartRateBpm = 0, cadence = 0.0, powerWatts = -5.0)
        val upload = upload(listOf(measured[0], bad, measured[2]))
        assertEquals(2, upload.only<HeartRateRecord>().samples.size)
        assertEquals(2, upload.only<SpeedRecord>().samples.size)
        assertEquals(2, upload.only<StepsCadenceRecord>().samples.size)
        assertEquals(2, upload.only<PowerRecord>().samples.size)
    }

    @Test
    fun onlyAllowedDataIsSentAndTheRestIsNamed() {
        val upload =
            upload(granted = setOf(HEALTH_WORKOUT_PERMISSION, HealthDataType.HEART_RATE.permission, "unrelated"))
        assertEquals(
            setOf(ExerciseSessionRecord::class, HeartRateRecord::class),
            upload.records.map { it::class }.toSet(),
        )
        assertEquals(HealthDataType.entries - HealthDataType.HEART_RATE, upload.notSent)
    }

    @Test
    fun sendingAgainUpdatesTheSameRecordsAndAddsNewlyAllowedOnes() {
        fun HealthConnectUpload.ids() = records.map { requireNotNull(it.metadata.clientRecordId) }
        val some = upload(granted = setOf(HEALTH_WORKOUT_PERMISSION, HealthDataType.DISTANCE.permission)).ids()
        val all = upload()
        assertEquals(all.ids(), upload().ids())
        assertEquals(all.records.size, all.ids().toSet().size)
        assertTrue(all.ids().containsAll(some))
        // The workout keeps the identifier made from the route points alone.
        assertEquals(healthActivityId(HealthRecordedActivity(null, bare)), some.first())
        assertTrue(all.records.all { it.metadata.clientRecordVersion > 0 })
    }

    @Test
    fun pausesAreMarkedInsideTheWorkout() {
        val points = bare + point(600).copy(isAfterPause = true) + point(660)
        val pause = upload(points).only<ExerciseSessionRecord>().segments.single()
        assertEquals(ExerciseSegment.EXERCISE_SEGMENT_TYPE_PAUSE, pause.segmentType)
        assertEquals(Instant.ofEpochSecond(120), pause.startTime)
        assertEquals(Instant.ofEpochSecond(600), pause.endTime)
        upload(points, profile = "BIKE")
        upload(points, profile = null)
    }

    @Test
    fun aVeryLongRecordingIsSplitAndItsRouteThinned() {
        val points = (0L until 25_000L).map { point(it).copy(heartRateBpm = 100) }
        val upload = upload(points)
        val parts = upload.records.filterIsInstance<HeartRateRecord>()
        assertEquals(listOf(10_000, 10_000, 5_000), parts.map { it.samples.size })
        val session = upload.only<ExerciseSessionRecord>()
        assertEquals(HEALTH_ROUTE_POINT_LIMIT, session.routeSize)
        val route = (session.exerciseRouteResult as ExerciseRouteResult.Data).exerciseRoute.route
        assertEquals(points.first().time, route.first().time)
        assertEquals(points.last().time, route.last().time)
    }

    @Test
    fun theManifestDeclaresExactlyTheseHealthPermissions() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        val declared = Regex("android\\.permission\\.health\\.\\w+").findAll(manifest).map { it.value }.toSet()
        assertEquals(healthConnectPermissions, declared)
    }
}
