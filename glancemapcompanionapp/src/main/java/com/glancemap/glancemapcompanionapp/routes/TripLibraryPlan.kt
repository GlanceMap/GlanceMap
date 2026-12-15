package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.glancemapcompanionapp.library.PhoneLibraryFilter
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryOrganization
import com.glancemap.glancemapcompanionapp.library.preset
import com.glancemap.glancemapcompanionapp.library.renameFolder
import com.glancemap.glancemapcompanionapp.map.gpx.phoneGpxDisplayNameFromFileName
import com.glancemap.glancemapcompanionapp.map.poi.phoneMapPoiFileName

/** Shown names of the files a trip writes, in the current language. */
internal data class TripLibraryNames(
    val day: (Int) -> String,
    val namedDay: (Int, String) -> String,
    val night: (Int) -> String,
    val nightsCategory: String,
)

/** One hiking day's GPX as the trip wants it in its route folder. */
internal data class TripLibraryWantedDay(
    val day: TripPlanDay,
    val name: String,
    val contentKey: String,
)

internal data class TripLibraryDayChanges(
    val create: List<TripLibraryWantedDay> = emptyList(),
    /** Days whose GPX is rewritten in place, with the route id that keeps their map and Library state. */
    val rewrite: List<Pair<TripLibraryWantedDay, String>> = emptyList(),
    /** Route id to the name it gets back, after a renumbering or a rename in the Library. */
    val rename: Map<String, String> = emptyMap(),
    val delete: Set<String> = emptySet(),
)

/** One of a trip's two folders: the id it has, the name the trip gave it, and whether the user deleted it. */
internal data class TripFolderLink(
    val id: String?,
    val name: String?,
    val removed: Boolean,
)

/**
 * Hiking days with a route get a GPX each, named "Day N" with the day's own name after it. Rest days get none
 * but keep their number, because [TripPlanDay.dayNumber] counts them.
 */
internal fun tripLibraryWantedDays(
    days: List<TripPlanDay>,
    names: TripLibraryNames,
): List<TripLibraryWantedDay> =
    days
        .filter { !it.isRestDay && it.routeId != null }
        .sortedBy(TripPlanDay::dayNumber)
        .map { day ->
            val label = day.name?.trim()?.takeIf(String::isNotEmpty)
            val name = if (label == null) names.day(day.dayNumber) else names.namedDay(day.dayNumber, label)
            TripLibraryWantedDay(day, phoneGpxDisplayNameFromFileName(name), day.libraryContentKey())
        }

/** Everything the day's GPX is cut from: its source, its stretch and the day number in its track name. */
internal fun TripPlanDay.libraryContentKey(): String {
    val parts = listOf(routeId, startDistanceMeters, endDistanceMeters, dayNumber)
    return parts.joinToString("|")
}

/**
 * Compares the wanted day files with those already written. [libraryNames] holds the Library's routes by id
 * with their shown names, so a file the user deleted is created again and a renamed one gets its name back.
 */
internal fun tripLibraryDayChanges(
    wanted: List<TripLibraryWantedDay>,
    written: Map<String, TripLibraryDayFile>,
    libraryNames: Map<String, String>,
): TripLibraryDayChanges {
    val create = mutableListOf<TripLibraryWantedDay>()
    val rewrite = mutableListOf<Pair<TripLibraryWantedDay, String>>()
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
            .map(TripLibraryDayFile::routeId)
            .filterTo(LinkedHashSet()) { it in libraryNames }
    return TripLibraryDayChanges(create, rewrite, rename, delete)
}

/** The trip name, or "Name (2)", "Name (3)"… when a folder beside it already has that name. */
internal fun uniqueTripFolderName(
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
 * The name of a new trip POI file: the trip name, or "Name (2)", "Name (3)"… Each candidate is compared as
 * the finished file name, after the clean-up [phoneMapPoiFileName] applies, so a trip called "Alps.poi" or
 * "ALPS" never lands on the user's Alps.poi. [fallback] names a trip whose name leaves nothing usable.
 */
internal fun tripPoiFileName(
    tripName: String,
    existingFileNames: Collection<String>,
    fallback: String,
): String {
    val taken = existingFileNames.mapTo(HashSet()) { it.lowercase() }
    val base =
        tripName
            .replace('/', '-')
            .replace('\\', '-')
            .withoutPoiExtension()
            .ifBlank { fallback }
    return generateSequence(1) { it + 1 }
        .map { number -> tripPoiCandidate(base, number) ?: checkNotNull(tripPoiCandidate(fallback, number)) }
        .first { it.lowercase() !in taken }
}

private fun tripPoiCandidate(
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

/** Whether [name] is one the trip gave from [base], so a renamed trip may rename the folder too. */
internal fun String.isTripFolderNameFor(base: String): Boolean {
    val wanted = base.trim()
    val stem = Regex(" \\(\\d+\\)$").find(this)?.let { removeSuffix(it.value) } ?: this
    return equals(wanted, ignoreCase = true) || stem.equals(wanted, ignoreCase = true)
}

/**
 * Keeps a trip's top-level folder of [category]: creates it on first use, follows a trip rename while the
 * folder still has the name the trip gave it, and gives up once the user deleted it.
 */
internal fun PhoneLibraryOrganization.withTripFolder(
    link: TripFolderLink,
    tripName: String,
    category: PhoneLibraryFilter,
    newId: () -> String,
): Pair<PhoneLibraryOrganization, TripFolderLink> {
    val folder = link.id?.let(::folder)
    val siblings =
        folders
            .filter { it.parentId == null && it.category == category && it.preset == null && it.id != link.id }
            .map { it.name }
    val wantedName = uniqueTripFolderName(tripName, siblings)
    return when {
        link.removed -> this to link
        link.id != null && folder == null -> this to TripFolderLink(null, link.name, removed = true)
        folder == null -> {
            val id = newId()
            createFolder(id, wantedName, null, category) to TripFolderLink(id, wantedName, removed = false)
        }
        folder.name == link.name && !folder.name.isTripFolderNameFor(tripName) ->
            renameFolder(folder.id, wantedName) to link.copy(name = wantedName)
        else -> this to link
    }
}

private const val MAX_LIBRARY_FOLDER_NAME_LENGTH = 80
private const val POI_EXTENSION = ".poi"
