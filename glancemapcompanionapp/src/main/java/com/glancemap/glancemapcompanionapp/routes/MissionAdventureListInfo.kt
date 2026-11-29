package com.glancemap.glancemapcompanionapp.routes

/** What the Adventures list says about one adventure without loading its GPX files. */
data class MissionAdventureListInfo(
    val hikingDays: Int = 0,
    val restDays: Int = 0,
    val doneDays: Int = 0,
    val daysWithRoute: Int = 0,
) {
    val totalDays: Int get() = hikingDays + restDays
}

/** Day counts per adventure ID, from every saved day. */
internal fun missionAdventureListInfo(days: List<MissionPlanDay>): Map<String, MissionAdventureListInfo> =
    days
        .filter { it.adventureId != null }
        .groupBy { requireNotNull(it.adventureId) }
        .mapValues { (_, adventureDays) ->
            val hiking = adventureDays.filterNot(MissionPlanDay::isRestDay)
            MissionAdventureListInfo(
                hikingDays = hiking.size,
                restDays = adventureDays.size - hiking.size,
                doneDays = hiking.count(MissionPlanDay::completed),
                daysWithRoute = hiking.count { it.routeId != null },
            )
        }

/** The hiking days of one adventure, in order, that have a GPX to share. */
internal fun List<MissionPlanDay>.missionShareableDays(adventureId: String): List<MissionPlanDay> {
    val shareable = filter { it.adventureId == adventureId && !it.isRestDay && it.routeId != null }
    return shareable.sortedBy(MissionPlanDay::dayNumber)
}

private val unsafeFileNameCharacters = Regex("""[\\/:*?"<>|\p{Cntrl}]""")
private const val MAX_SHARE_NAME_LENGTH = 80

/**
 * A readable, file-system-safe GPX name such as `GR34 - Day 2 - Erquy.gpx`; [used] keeps names unique
 * when several adventures or days would otherwise collide.
 */
internal fun missionShareFileName(
    adventureName: String,
    dayLabel: String,
    dayName: String?,
    used: MutableSet<String>,
): String {
    val base =
        listOfNotNull(adventureName, dayLabel, dayName?.takeIf(String::isNotBlank))
            .joinToString(" - ")
            .replace(unsafeFileNameCharacters, "_")
            .trim()
            .take(MAX_SHARE_NAME_LENGTH)
            .ifBlank { "adventure" }
    var name = "$base.gpx"
    var copy = 2
    while (!used.add(name.lowercase())) {
        name = "$base ($copy).gpx"
        copy++
    }
    return name
}
