package com.glancemap.trailcore.recording

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailRouteProfile
import kotlin.math.ceil
import kotlin.math.roundToLong

/**
 * Estimates the energy for a planned, untimed section of a route.
 *
 * The section is replayed through the validated recording model ([estimateRecordingCalories]) with the
 * profile's own pacing estimate as its timeline, so a plan and a later recording of the same route use the
 * same physiology. Long gaps between GPX points are split so the model's per-segment duration cap does not
 * distort sparse, routed GPX files.
 */
@Suppress("LongParameterList") // Mirrors the recording model's profile inputs.
fun TrailRouteProfile.estimatePlannedCalories(
    startDistanceMeters: Double,
    endDistanceMeters: Double,
    userWeightKg: Float,
    backpackWeightKg: Float,
    bikeWeightKg: Float = RecordingSettings.DEFAULT_BIKE_WEIGHT_KG,
    activityProfile: String = RecordingSettings.DEFAULT_ACTIVITY_PROFILE,
    luggageWeightKg: Float = 0f,
): RecordingCalorieEstimate =
    estimateRecordingCalories(
        points = plannedRecordingPoints(startDistanceMeters, endDistanceMeters),
        userWeightKg = userWeightKg,
        backpackWeightKg = backpackWeightKg,
        bikeWeightKg = bikeWeightKg,
        activityProfile = activityProfile,
        luggageWeightKg = luggageWeightKg,
    )

/**
 * Energy for a whole planned day: the activity's active energy plus a 24-hour resting baseline at the
 * model's resting rate (1 MET). Pass an empty estimate for a day off.
 */
fun plannedDayEnergyKcal(
    activity: RecordingCalorieEstimate,
    userWeightKg: Float,
): Double =
    activity.activeKcal +
        RecordingSettings.normalizeUserWeightKg(userWeightKg) * HOURS_PER_DAY * RESTING_KCAL_PER_KG_HOUR

internal fun TrailRouteProfile.plannedRecordingPoints(
    startDistanceMeters: Double,
    endDistanceMeters: Double,
): List<RecordingPoint> {
    val from = startDistanceMeters.coerceIn(0.0, totalDistanceMeters)
    val to = endDistanceMeters.coerceIn(from, totalDistanceMeters)
    if (points.size < 2 || to <= from) return emptyList()
    val samples =
        buildList {
            add(sampleAtDistance(from))
            points.indices
                .filter { index -> cumulativeDistanceMeters[index] > from && cumulativeDistanceMeters[index] < to }
                .forEach { index ->
                    add(
                        PlannedSample(
                            location = points[index].location,
                            elevationMeters = points[index].elevationMeters,
                            offsetSeconds = cumulativeEstimatedDurationSeconds[index],
                            startsNewSegment = points[index].startsNewSegment,
                        ),
                    )
                }
            add(sampleAtDistance(to))
        }
    val startSeconds = samples.first().offsetSeconds
    return samples
        .densified()
        .map { sample ->
            RecordingPoint(
                location = sample.location,
                elevationMeters = sample.elevationMeters,
                timeMillis = ((sample.offsetSeconds - startSeconds) * MILLIS_PER_SECOND).roundToLong(),
                accuracyMeters = null,
                speedMps = null,
                startsNewSegment = sample.startsNewSegment,
            )
        }
}

private fun TrailRouteProfile.sampleAtDistance(distanceMeters: Double): PlannedSample {
    val segmentIndex =
        (0 until points.lastIndex)
            .firstOrNull { index -> distanceMeters <= cumulativeDistanceMeters[index + 1] }
            ?: (points.lastIndex - 1)
    val startDistance = cumulativeDistanceMeters[segmentIndex]
    val endDistance = cumulativeDistanceMeters[segmentIndex + 1]
    val fraction =
        if (endDistance <= startDistance) 0.0 else ((distanceMeters - startDistance) / (endDistance - startDistance))
    val start =
        PlannedSample(
            points[segmentIndex].location,
            points[segmentIndex].elevationMeters,
            cumulativeEstimatedDurationSeconds[segmentIndex],
        )
    val end =
        PlannedSample(
            points[segmentIndex + 1].location,
            points[segmentIndex + 1].elevationMeters,
            cumulativeEstimatedDurationSeconds[segmentIndex + 1],
        )
    return start.interpolateTo(end, fraction.coerceIn(0.0, 1.0))
}

private fun List<PlannedSample>.densified(): List<PlannedSample> {
    if (size < 2) return this
    val result = mutableListOf(first())
    zipWithNext().forEach { (start, end) ->
        val durationSeconds = end.offsetSeconds - start.offsetSeconds
        if (!end.startsNewSegment && durationSeconds > MAX_PLANNED_STEP_SECONDS) {
            val steps = ceil(durationSeconds / MAX_PLANNED_STEP_SECONDS).toInt()
            for (step in 1 until steps) result += start.interpolateTo(end, step.toDouble() / steps)
        }
        result += end
    }
    return result
}

private fun PlannedSample.interpolateTo(
    other: PlannedSample,
    fraction: Double,
): PlannedSample =
    PlannedSample(
        location =
            GeoPoint(
                latitude = location.latitude + fraction * (other.location.latitude - location.latitude),
                longitude = location.longitude + fraction * (other.location.longitude - location.longitude),
            ),
        elevationMeters =
            when {
                elevationMeters != null && other.elevationMeters != null ->
                    elevationMeters + fraction * (other.elevationMeters - elevationMeters)
                else -> elevationMeters ?: other.elevationMeters
            },
        offsetSeconds = offsetSeconds + fraction * (other.offsetSeconds - offsetSeconds),
    )

private data class PlannedSample(
    val location: GeoPoint,
    val elevationMeters: Double?,
    val offsetSeconds: Double,
    val startsNewSegment: Boolean = false,
)

/** Stays well below the recording model's 600 s segment cap. */
private const val MAX_PLANNED_STEP_SECONDS = 300.0
private const val MILLIS_PER_SECOND = 1_000.0
private const val HOURS_PER_DAY = 24.0
private const val RESTING_KCAL_PER_KG_HOUR = 1.0
