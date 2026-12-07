package com.glancemap.glancemapcompanionapp.routes

/** What the Trips list says about one trip without loading its GPX files. */
data class TripListInfo(
    val hikingDays: Int = 0,
    val restDays: Int = 0,
    val doneDays: Int = 0,
    val daysWithRoute: Int = 0,
) {
    val totalDays: Int get() = hikingDays + restDays
}

/** Day counts per trip ID, from every saved day. */
internal fun tripListInfo(days: List<TripPlanDay>): Map<String, TripListInfo> =
    days
        .filter { it.tripId != null }
        .groupBy { requireNotNull(it.tripId) }
        .mapValues { (_, tripDays) ->
            val hiking = tripDays.filterNot(TripPlanDay::isRestDay)
            TripListInfo(
                hikingDays = hiking.size,
                restDays = tripDays.size - hiking.size,
                doneDays = hiking.count(TripPlanDay::completed),
                daysWithRoute = hiking.count { it.routeId != null },
            )
        }

/** The hiking days of one trip, in order, that have a GPX to share. */
internal fun List<TripPlanDay>.tripShareableDays(tripId: String): List<TripPlanDay> {
    val shareable = filter { it.tripId == tripId && !it.isRestDay && it.routeId != null }
    return shareable.sortedBy(TripPlanDay::dayNumber)
}

private val unsafeFileNameCharacters = Regex("""[\\/:*?"<>|\p{Cntrl}]""")
private const val MAX_SHARE_NAME_LENGTH = 80

/**
 * A readable, file-system-safe GPX name such as `GR34 - Day 2 - Erquy.gpx`; [used] keeps names unique
 * when several trips or days would otherwise collide.
 */
internal fun tripShareFileName(
    tripName: String,
    dayLabel: String,
    dayName: String?,
    used: MutableSet<String>,
): String {
    val base =
        listOfNotNull(tripName, dayLabel, dayName?.takeIf(String::isNotBlank))
            .joinToString(" - ")
            .replace(unsafeFileNameCharacters, "_")
            .trim()
            .take(MAX_SHARE_NAME_LENGTH)
            .ifBlank { "trip" }
    var name = "$base.gpx"
    var copy = 2
    while (!used.add(name.lowercase())) {
        name = "$base ($copy).gpx"
        copy++
    }
    return name
}
