package com.glancemap.glancemapcompanionapp.hike

import kotlin.math.roundToInt

/** Horizontal padding of the timeline graph, shared by drawing and touch mapping. */
internal const val PHONE_HIKE_GRAPH_INSET_DP = 6f

internal data class PhoneHikeProfilePoint(
    val seconds: Double,
    val elevation: Double?,
    val breakBefore: Boolean,
    /** Distance along the route, the graph's horizontal axis. */
    val distanceMeters: Double = 0.0,
)

/** The graph's profile; named in the capture when building it holds the main thread longer than a frame. */
internal fun phoneHikeProfilePoints(
    model: PhoneHikeRouteModel,
    timeline: PhoneHikeTimeline,
): List<PhoneHikeProfilePoint> = phoneHikeTimed("graph_profile") { buildPhoneHikeProfilePoints(model, timeline) }

private fun buildPhoneHikeProfilePoints(
    model: PhoneHikeRouteModel,
    timeline: PhoneHikeTimeline,
): List<PhoneHikeProfilePoint> {
    val route =
        model.graphPoints.mapNotNull { point ->
            model.atDistance(point.distanceMeters)?.let { position ->
                PhoneHikeProfilePoint(
                    timeline.secondsAt(position),
                    point.elevationMeters,
                    point.startsNewSegment,
                    position.distanceMeters,
                )
            }
        }
    return (
        route +
            timeline.stops.flatMap { stop ->
                listOf(
                    PhoneHikeProfilePoint(
                        stop.start,
                        stop.position.elevationMeters,
                        false,
                        stop.position.distanceMeters,
                    ),
                    PhoneHikeProfilePoint(
                        stop.end,
                        stop.position.elevationMeters,
                        false,
                        stop.position.distanceMeters,
                    ),
                )
            }
    ).sortedBy(PhoneHikeProfilePoint::seconds)
}

/** Continuous drawable stretches of the profile; missing elevation or a new GPX segment starts a new one. */
internal fun phoneHikeProfileRuns(points: List<PhoneHikeProfilePoint>): List<List<PhoneHikeProfilePoint>> {
    val runs = mutableListOf<MutableList<PhoneHikeProfilePoint>>()
    var previousDrawable = false
    points.forEach { point ->
        val drawable = point.elevation?.isFinite() == true
        if (drawable) {
            if (!previousDrawable || point.breakBefore) runs += mutableListOf<PhoneHikeProfilePoint>()
            runs.last() += point
        }
        previousDrawable = drawable
    }
    return runs
}

internal fun phoneHikeElevationText(
    meters: Double,
    metric: Boolean,
): String = if (metric) "${meters.roundToInt()} m" else "${(meters * 3.28084).roundToInt()} ft"
