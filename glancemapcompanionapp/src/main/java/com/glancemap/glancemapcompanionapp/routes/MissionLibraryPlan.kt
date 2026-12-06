package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.glancemapcompanionapp.library.PhoneLibraryFilter
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryOrganization
import com.glancemap.glancemapcompanionapp.library.preset
import com.glancemap.glancemapcompanionapp.library.renameFolder
import com.glancemap.glancemapcompanionapp.map.gpx.phoneGpxDisplayNameFromFileName
import com.glancemap.glancemapcompanionapp.map.poi.phoneMapPoiFileName

/** Shown names of the files a mission writes, in the current language. */
internal data class MissionLibraryNames(
    val day: (Int) -> String,
    val namedDay: (Int, String) -> String,
    val night: (Int) -> String,
    val nightsCategory: String,
)

/** One hiking day's GPX as the mission wants it in its route folder. */
internal data class MissionLibraryWantedDay(
    val day: MissionPlanDay,
    val name: String,
    val contentKey: String,
)

internal data class MissionLibraryDayChanges(
    val create: List<MissionLibraryWantedDay> = emptyList(),
    /** Days whose GPX is rewritten in place, with the route id that keeps their map and Library state. */
    val rewrite: List<Pair<MissionLibraryWantedDay, String>> = emptyList(),
    /** Route id to the name it gets back, after a renumbering or a rename in the Library. */
    val rename: Map<String, String> = emptyMap(),
    val delete: Set<String> = emptySet(),
)

/** One of a mission's two folders: the id it has, the name the mission gave it, and whether the user deleted it. */
internal data class MissionFolderLink(
    val id: String?,
    val name: String?,
    val removed: Boolean,
)

/**
 * Hiking days with a route get a GPX each, named "Day N" with the day's own name after it. Rest days get none
 * but keep their number, because [MissionPlanDay.dayNumber] counts them.
 */
internal fun missionLibraryWantedDays(
    days: List<MissionPlanDay>,
    names: MissionLibraryNames,
): List<MissionLibraryWantedDay> =
    days
        .filter { !it.isRestDay && it.routeId != null }
        .sortedBy(MissionPlanDay::dayNumber)
        .map { day ->
            val label = day.name?.trim()?.takeIf(String::isNotEmpty)
            val name = if (label == null) names.day(day.dayNumber) else names.namedDay(day.dayNumber, label)
            MissionLibraryWantedDay(day, phoneGpxDisplayNameFromFileName(name), day.libraryContentKey())
        }

/** Everything the day's GPX is cut from: its source, its stretch and the day number in its track name. */
internal fun MissionPlanDay.libraryContentKey(): String {
    val parts = listOf(routeId, startDistanceMeters, endDistanceMeters, dayNumber)
    return parts.joinToString("|")
}

/**
 * Compares the wanted day files with those already written. [libraryNames] holds the Library's routes by id
 * with their shown names, so a file the user deleted is created again and a renamed one gets its name back.
 */
internal fun missionLibraryDayChanges(
    wanted: List<MissionLibraryWantedDay>,
    written: Map<String, MissionLibraryDayFile>,
    libraryNames: Map<String, String>,
): MissionLibraryDayChanges {
    val create = mutableListOf<MissionLibraryWantedDay>()
    val rewrite = mutableListOf<Pair<MissionLibraryWantedDay, String>>()
    val rename = mutableMapOf<String, String>()
    wanted.forEach { want ->
        val file = written[want.day.id]
        val shownName = file?.let { libraryNames[it.routeId] }
        when {
            file == null || shownName == null -> create += want
            file.contentKey != want.contentKey -> rewrite += want to file.routeId
            shownName != want.name -> rename[file.routeId] = want.name
        }
    }
    val wantedIds = wanted.mapTo(HashSet()) { it.day.id }
    val delete =
        written
            .filterKeys { it !in wantedIds }
            .values
            .map(MissionLibraryDayFile::routeId)
            .filterTo(LinkedHashSet()) { it in libraryNames }
    return MissionLibraryDayChanges(create, rewrite, rename, delete)
}

/** The mission name, or "Name (2)", "Name (3)"… when a folder beside it already has that name. */
internal fun uniqueMissionFolderName(
    base: String,
    taken: Collection<String>,
): String {
    val names = taken.mapTo(HashSet()) { it.lowercase() }
    val trimmed = base.trim()
    return generateSequence(1) { it + 1 }
        .map { number ->
            val suffix = if (number == 1) "" else " ($number)"
            trimmed.take(MAX_LIBRARY_FOLDER_NAME_LENGTH - suffix.length).trimEnd() + suffix
        }.first { it.lowercase() !in names }
}

/**
 * The name of a new mission POI file: the mission name, or "Name (2)", "Name (3)"… Each candidate is compared as
 * the finished file name, after the clean-up [phoneMapPoiFileName] applies, so a mission called "Alps.poi" or
 * "ALPS" never lands on the user's Alps.poi. [fallback] names a mission whose name leaves nothing usable.
 */
internal fun missionPoiFileName(
    missionName: String,
    existingFileNames: Collection<String>,
    fallback: String,
): String {
    val taken = existingFileNames.mapTo(HashSet()) { it.lowercase() }
    val base =
        missionName
            .replace('/', '-')
            .replace('\\', '-')
            .withoutPoiExtension()
            .ifBlank { fallback }
    return generateSequence(1) { it + 1 }
        .map { number -> missionPoiCandidate(base, number) ?: checkNotNull(missionPoiCandidate(fallback, number)) }
        .first { it.lowercase() !in taken }
}

private fun missionPoiCandidate(
    base: String,
    number: Int,
): String? {
    val suffix = if (number == 1) "" else " ($number)"
    val name = base.trim().take(MAX_LIBRARY_FOLDER_NAME_LENGTH - suffix.length).trimEnd() + suffix
    return runCatching { phoneMapPoiFileName(name) }.getOrNull()
}

private fun String.withoutPoiExtension(): String {
    var name = trim()
    while (name.endsWith(POI_EXTENSION, ignoreCase = true)) name = name.dropLast(POI_EXTENSION.length).trimEnd()
    return name
}

/** Whether [name] is one the mission gave from [base], so a renamed mission may rename the folder too. */
internal fun String.isMissionFolderNameFor(base: String): Boolean {
    val wanted = base.trim()
    val stem = Regex(" \\(\\d+\\)$").find(this)?.let { removeSuffix(it.value) } ?: this
    return equals(wanted, ignoreCase = true) || stem.equals(wanted, ignoreCase = true)
}

/**
 * Keeps a mission's top-level folder of [category]: creates it on first use, follows a mission rename while the
 * folder still has the name the mission gave it, and gives up once the user deleted it.
 */
internal fun PhoneLibraryOrganization.withMissionFolder(
    link: MissionFolderLink,
    missionName: String,
    category: PhoneLibraryFilter,
    newId: () -> String,
): Pair<PhoneLibraryOrganization, MissionFolderLink> {
    val folder = link.id?.let(::folder)
    val siblings =
        folders
            .filter { it.parentId == null && it.category == category && it.preset == null && it.id != link.id }
            .map { it.name }
    val wantedName = uniqueMissionFolderName(missionName, siblings)
    return when {
        link.removed -> this to link
        link.id != null && folder == null -> this to MissionFolderLink(null, link.name, removed = true)
        folder == null -> {
            val id = newId()
            createFolder(id, wantedName, null, category) to MissionFolderLink(id, wantedName, removed = false)
        }
        folder.name == link.name && !folder.name.isMissionFolderNameFor(missionName) ->
            renameFolder(folder.id, wantedName) to link.copy(name = wantedName)
        else -> this to link
    }
}

private const val MAX_LIBRARY_FOLDER_NAME_LENGTH = 80
private const val POI_EXTENSION = ".poi"
