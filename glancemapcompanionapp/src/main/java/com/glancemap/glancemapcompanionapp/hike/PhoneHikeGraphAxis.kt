package com.glancemap.glancemapcompanionapp.hike

/**
 * The Activity graph's horizontal axis: distance along the route in metres, so the terrain has the same shape for a
 * hike and a ride. What happens in time (forecast hours, rain, night, sunset, the cursor's planned time) is placed at
 * the distance the plan reaches at that time; a stop takes no width. Before the start and after the finish, where
 * the graph zooms out over the forecast around the walk, the axis goes on in time at the walk's average speed, so an
 * hour there is as wide as an average hour of the walk.
 *
 * Built from the profile's (planned seconds, distance) points, both never decreasing, so each lookup is a binary
 * search rather than the timeline's own search.
 */
internal class PhoneHikeGraphAxis private constructor(
    private val seconds: DoubleArray,
    private val meters: DoubleArray,
) {
    val totalSeconds: Double = seconds.last()
    val totalMeters: Double = meters.last()

    /** The walk's average speed, which also scales the time margins before and after it. */
    val metersPerSecond: Double =
        if (totalSeconds > 0.0 && totalMeters > 0.0) totalMeters / totalSeconds else 1.0

    /** Where the plan is at [plannedSeconds] from departure; before or after the walk, at the average speed. */
    fun metersAt(plannedSeconds: Double): Double =
        when {
            plannedSeconds <= 0.0 -> plannedSeconds * metersPerSecond
            plannedSeconds >= totalSeconds -> totalMeters + (plannedSeconds - totalSeconds) * metersPerSecond
            else -> interpolate(seconds, meters, plannedSeconds)
        }

    /** When the plan reaches [distanceMeters]: the arrival, before any stop there; past the walk, by the margins. */
    fun secondsAt(distanceMeters: Double): Double =
        when {
            distanceMeters <= 0.0 -> distanceMeters / metersPerSecond
            distanceMeters >= totalMeters -> totalSeconds + (distanceMeters - totalMeters) / metersPerSecond
            else -> interpolate(meters, seconds, distanceMeters)
        }

    companion object {
        /** From profile points in time order; the start and finish are added so the ends always map. */
        fun of(
            points: List<PhoneHikeProfilePoint>,
            totalSeconds: Double,
            totalMeters: Double,
        ): PhoneHikeGraphAxis = phoneHikeTimed("graph_axis") { build(points, totalSeconds, totalMeters) }

        private fun build(
            points: List<PhoneHikeProfilePoint>,
            totalSeconds: Double,
            totalMeters: Double,
        ): PhoneHikeGraphAxis {
            val ordered = points.sortedBy(PhoneHikeProfilePoint::seconds)
            val times = ArrayList<Double>(ordered.size + 2)
            val distances = ArrayList<Double>(ordered.size + 2)
            var furthest = 0.0
            times += 0.0
            distances += 0.0
            ordered.forEach { point ->
                if (point.seconds <= 0.0 || point.seconds >= totalSeconds) return@forEach
                furthest = maxOf(furthest, point.distanceMeters.coerceIn(0.0, totalMeters))
                times += point.seconds
                distances += furthest
            }
            times += totalSeconds.coerceAtLeast(0.0)
            distances += totalMeters.coerceAtLeast(0.0)
            return PhoneHikeGraphAxis(times.toDoubleArray(), distances.toDoubleArray())
        }

        /** A constant pace, for a timeline without profile points and for tests. */
        fun linear(
            totalSeconds: Double,
            totalMeters: Double,
        ) = PhoneHikeGraphAxis(doubleArrayOf(0.0, totalSeconds), doubleArrayOf(0.0, totalMeters))
    }
}

/**
 * [to] at [value] of [from], which never decreases; where [from] repeats (a stop on the distance axis), the first
 * of the equal entries wins.
 */
private fun interpolate(
    from: DoubleArray,
    to: DoubleArray,
    value: Double,
): Double {
    var low = 0
    var high = from.lastIndex
    while (low < high) {
        val middle = (low + high) ushr 1
        if (from[middle] < value) low = middle + 1 else high = middle
    }
    if (from[low] == value || low == 0) return to[low]
    val span = from[low] - from[low - 1]
    val t = if (span > 0.0) (value - from[low - 1]) / span else 0.0
    return to[low - 1] + t * (to[low] - to[low - 1])
}
