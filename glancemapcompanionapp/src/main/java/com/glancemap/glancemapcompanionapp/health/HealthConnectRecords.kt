package com.glancemap.glancemapcompanionapp.health

import androidx.annotation.StringRes
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ElevationGainedRecord
import androidx.health.connect.client.records.ExerciseRoute
import androidx.health.connect.client.records.ExerciseSegment
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.PowerRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.SpeedRecord
import androidx.health.connect.client.records.StepsCadenceRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Length
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.routes.RecordedActivityStatistics
import com.glancemap.trailcore.recording.RecordingSettings

/** Health Connect refuses a record over about 1 MB; a route point takes some 50 bytes. */
internal const val HEALTH_ROUTE_POINT_LIMIT = 15_000

/** Writing the workout itself, which also covers its pauses and pedalling cadence. Nothing is sent without it. */
internal val HEALTH_WORKOUT_PERMISSION: String = HealthPermission.getWritePermission(ExerciseSessionRecord::class)

/** What can be sent with the workout, each with its own permission. */
internal enum class HealthDataType(
    val permission: String,
    @param:StringRes val labelRes: Int,
) {
    ROUTE(HealthPermission.PERMISSION_WRITE_EXERCISE_ROUTE, R.string.health_connect_data_route),
    DISTANCE(HealthPermission.getWritePermission(DistanceRecord::class), R.string.health_connect_data_distance),
    ELEVATION(
        HealthPermission.getWritePermission(ElevationGainedRecord::class),
        R.string.health_connect_data_elevation,
    ),
    ACTIVE_CALORIES(
        HealthPermission.getWritePermission(ActiveCaloriesBurnedRecord::class),
        R.string.health_connect_data_active_calories,
    ),
    TOTAL_CALORIES(
        HealthPermission.getWritePermission(TotalCaloriesBurnedRecord::class),
        R.string.health_connect_data_total_calories,
    ),
    HEART_RATE(HealthPermission.getWritePermission(HeartRateRecord::class), R.string.health_connect_data_heart_rate),
    SPEED(HealthPermission.getWritePermission(SpeedRecord::class), R.string.health_connect_data_speed),

    /** Health Connect keeps steps a minute under its Steps permission. GlanceMap sends no step count. */
    STEP_CADENCE(
        HealthPermission.getWritePermission(StepsCadenceRecord::class),
        R.string.health_connect_data_step_cadence,
    ),
    POWER(HealthPermission.getWritePermission(PowerRecord::class), R.string.health_connect_data_power),
}

internal val healthConnectPermissions: Set<String> =
    HealthDataType.entries.mapTo(mutableSetOf(HEALTH_WORKOUT_PERMISSION)) { it.permission }

/** The records of one activity, and what it has that the user does not allow to be sent. */
internal class HealthConnectUpload(
    val records: List<Record>,
    val notSent: List<HealthDataType>,
)

internal fun healthConnectUpload(
    activity: HealthRecordedActivity,
    statistics: RecordedActivityStatistics,
    title: String,
    granted: Set<String>,
): HealthConnectUpload {
    val records = HealthConnectRecords(activity, System.currentTimeMillis())
    val optional =
        mapOf(
            HealthDataType.DISTANCE to records.distance(statistics.distanceMeters),
            HealthDataType.ELEVATION to records.elevation(statistics.elevationGainMeters),
            HealthDataType.ACTIVE_CALORIES to records.activeCalories(statistics.caloriesActiveKcal),
            HealthDataType.TOTAL_CALORIES to records.totalCalories(statistics.caloriesGrossKcal),
            HealthDataType.HEART_RATE to records.series.heartRate(),
            HealthDataType.SPEED to records.series.speed(),
            HealthDataType.STEP_CADENCE to records.series.stepCadence(),
            HealthDataType.POWER to records.series.power(),
        ).filterValues { it.isNotEmpty() }
    val (allowed, refused) = (optional.keys + HealthDataType.ROUTE).partition { it.permission in granted }
    val workout = records.workout(title, withRoute = HealthDataType.ROUTE in allowed)
    return HealthConnectUpload(
        records = listOf(workout) + records.series.pedallingCadence() + allowed.flatMap { optional[it].orEmpty() },
        notSent = refused.sorted(),
    )
}

/**
 * Builds the records. Each has its own identifier made from the activity's, so sending again updates it, also when
 * more or fewer data types are allowed than before.
 */
internal class HealthConnectRecords(
    private val activity: HealthRecordedActivity,
    private val version: Long,
) {
    private val id = healthActivityId(activity)
    private val start = activity.points.first().time
    private val end = healthSessionEnd(activity)
    private val isBike = activity.profile.equals(RecordingSettings.ACTIVITY_PROFILE_BIKE, ignoreCase = true)
    val series = HealthConnectSeries(activity.points, isBike, ::metadata)

    fun workout(
        title: String,
        withRoute: Boolean,
    ): ExerciseSessionRecord =
        ExerciseSessionRecord(
            startTime = start,
            startZoneOffset = null,
            endTime = end,
            endZoneOffset = null,
            metadata = metadata(),
            exerciseType =
                when {
                    isBike -> ExerciseSessionRecord.EXERCISE_TYPE_BIKING
                    activity.profile.equals(RecordingSettings.ACTIVITY_PROFILE_HIKE, ignoreCase = true) ->
                        ExerciseSessionRecord.EXERCISE_TYPE_HIKING
                    else -> ExerciseSessionRecord.EXERCISE_TYPE_OTHER_WORKOUT
                },
            title = title,
            segments = pauses(),
            exerciseRoute = if (withRoute) route() else null,
        )

    private fun pauses(): List<ExerciseSegment> =
        activity.points.zipWithNext().filter { (_, resumed) -> resumed.isAfterPause }.map { (paused, resumed) ->
            ExerciseSegment(paused.time, resumed.time, ExerciseSegment.EXERCISE_SEGMENT_TYPE_PAUSE)
        }

    private fun route(): ExerciseRoute =
        ExerciseRoute(
            activity.points.thinnedTo(HEALTH_ROUTE_POINT_LIMIT).map { point ->
                ExerciseRoute.Location(
                    time = point.time,
                    latitude = point.latitude,
                    longitude = point.longitude,
                    altitude = point.altitudeMeters?.let(Length::meters),
                )
            },
        )

    fun distance(meters: Double?): List<Record> {
        val distance = meters.ifMeasured()?.let(Length::meters) ?: return emptyList()
        return listOf(DistanceRecord(start, null, end, null, distance, metadata("distance")))
    }

    fun elevation(meters: Double?): List<Record> {
        val gain = meters.ifMeasured()?.let(Length::meters) ?: return emptyList()
        return listOf(ElevationGainedRecord(start, null, end, null, gain, metadata("elevation")))
    }

    fun activeCalories(kilocalories: Double?): List<Record> {
        val energy = kilocalories.ifMeasured()?.let(Energy::kilocalories) ?: return emptyList()
        return listOf(ActiveCaloriesBurnedRecord(start, null, end, null, energy, metadata("active-calories")))
    }

    fun totalCalories(kilocalories: Double?): List<Record> {
        val energy = kilocalories.ifMeasured()?.let(Energy::kilocalories) ?: return emptyList()
        return listOf(TotalCaloriesBurnedRecord(start, null, end, null, energy, metadata("total-calories")))
    }

    private fun metadata(part: String? = null): Metadata =
        Metadata.activelyRecorded(
            device = Device(type = Device.TYPE_UNKNOWN),
            clientRecordId = listOfNotNull(id, part).joinToString("-"),
            clientRecordVersion = version,
        )
}

/** A recording writes zero for what it did not measure. */
private fun Double?.ifMeasured(): Double? = this?.takeIf { it.isFinite() && it > 0.0 }

/** Evenly spaced points, with the first and last. */
private fun List<HealthRoutePoint>.thinnedTo(limit: Int): List<HealthRoutePoint> {
    if (size <= limit) return this
    return List(limit) { this[(it.toLong() * lastIndex / (limit - 1)).toInt()] }
}
