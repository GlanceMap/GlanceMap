package com.glancemap.glancemapcompanionapp.routes

import android.content.Context
import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryFilter
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryOrganizationStore
import com.glancemap.glancemapcompanionapp.library.deleteFolder
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiRepository
import com.glancemap.glancemapcompanionapp.map.poi.phoneMapPoiFileNameLock
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorage
import com.glancemap.glancemapcompanionapp.refuges.PoiSqliteCodec
import com.glancemap.glancemapcompanionapp.refuges.PoiSqlitePoint
import com.glancemap.glancemapcompanionapp.refuges.PoiSqliteWriteOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.UUID

/**
 * Writes each trip's Library files: a route folder with one GPX per hiking day, and a POI folder with the
 * nights. Trip edits flow here only; the files are outputs and never feed back into the plan. Callers run it
 * off the main thread, one call at a time.
 */
internal class TripLibrarySync(
    context: Context,
) : TripLibraryUpdater {
    private val app = context.applicationContext
    private val routes = RouteLibraryRepository(app)
    private val organizations = PhoneLibraryOrganizationStore(app)
    private val links = TripLibraryLinkStore(app)
    private val poiFiles = TripPoiFiles { PhoneOfflineStorage(app).poiDirectory() }
    private val names =
        TripLibraryNames(
            day = { app.getString(R.string.trip_library_day, it) },
            namedDay = { number, name -> app.getString(R.string.trip_library_day_named, number, name) },
            night = { app.getString(R.string.trip_library_night, it) },
            nightsCategory = app.getString(R.string.trip_library_nights_category),
        )
    private val details = mutableMapOf<String, RouteLibraryRouteDetails?>()

    /** Brings every trip that has a routed day up to date and returns what the map should change. */
    override suspend fun sync(
        trips: List<Trip>,
        days: List<TripPlanDay>,
    ): TripLibraryMapChanges {
        details.clear()
        val all = links.load().toMutableMap()
        var changes = TripLibraryMapChanges()
        trips.forEach { trip ->
            val tripDays = days.filter { it.tripId == trip.id }
            val saved = all[trip.id]
            // A trip gets folders with its first routed day; once linked, it keeps following its days, so
            // removing the last routed day still takes that day's files off the map.
            if (saved == null && tripDays.none { !it.isRestDay && it.routeId != null }) return@forEach
            val others = all.filterKeys { it != trip.id }.values
            val progress =
                TripSync(saved ?: TripLibraryLink()) { link ->
                    if (all[trip.id] != link) {
                        all[trip.id] = link
                        links.save(all)
                    }
                }
            runCatching { syncTrip(trip, tripDays, others, progress) }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    // The trip stays saved, and so does each step that finished; the next trip change
                    // retries the rest, reusing the files already written instead of writing them again.
                    Log.w(TAG, "Could not update the Library files of a trip", error)
                }
            changes += progress.changes
        }
        if (changes.routesChanged) RouteLibraryUpdates.notifyChanged()
        return changes
    }

    /** Drops the links of deleted trips, deleting the folders [choices] ask for, and their linked files. */
    override suspend fun release(
        tripIds: Set<String>,
        choices: Map<String, TripLibraryDeletion>,
    ): TripLibraryMapChanges {
        val all = links.load()
        val released = all.filterKeys { it in tripIds }
        if (released.isEmpty()) return TripLibraryMapChanges()
        val organization = organizations.load()
        // The ownership check and the delete must see the same file under that name.
        val removals =
            phoneMapPoiFileNameLock.withLock {
                val found =
                    released.map { (id, link) ->
                        // A file that only took over the trip's old POI file name is the user's, so it stays.
                        val owned = link.copy(poiFileName = poiFiles.ownedFileName(id, link))
                        tripLibraryRemoval(owned, choices[id] ?: TripLibraryDeletion(), organization)
                    }
                val present = routes.load().routes.mapTo(HashSet(), RouteLibraryRoute::id)
                found.flatMap(TripLibraryRemoval::routeIds).filter { it in present }.forEach { routes.deleteRoute(it) }
                found.mapNotNull(TripLibraryRemoval::poiFileName).forEach { poiFiles.delete(it) }
                found
            }
        val folderIds = removals.flatMap(TripLibraryRemoval::folderIds)
        organizations.update { current ->
            folderIds.fold(current) { next, id -> if (next.folder(id) == null) next else next.deleteFolder(id) }
        }
        val remaining = all - released.keys
        links.save(remaining)
        if (removals.any { it.routeIds.isNotEmpty() }) RouteLibraryUpdates.notifyChanged()
        val show = tripSourcesToShow(released.values.flatMap(TripLibraryLink::sourceRouteIds), remaining.values)
        val poiFileNames = removals.mapNotNullTo(HashSet(), TripLibraryRemoval::poiFileName)
        return TripLibraryMapChanges(show = show, routesChanged = true, poiFileNames = poiFileNames)
    }

    /** The folders each linked trip still has, for its delete popup. */
    override fun folders(): Map<String, TripLibraryFolders> {
        val organization = organizations.load()
        return links.load().mapValues { (_, link) -> link.folders(organization) }
    }

    /** Each step saves the link as soon as its files are on disk, so a later failure never loses track of them. */
    private suspend fun syncTrip(
        trip: Trip,
        days: List<TripPlanDay>,
        others: Collection<TripLibraryLink>,
        progress: TripSync,
    ) {
        progress.record(withFolders(trip, progress.link))
        syncDays(days, progress)
        // The full GPX files the days are cut from: hidden while the trip uses them, shown again after.
        val link = progress.link
        val wantedSources =
            if (link.routeFolderId == null) {
                link.sourceRouteIds
            } else {
                days.filter { !it.isRestDay }.mapNotNullTo(LinkedHashSet(), TripPlanDay::routeId)
            }
        val dropped = link.sourceRouteIds - wantedSources
        progress.record(
            link.copy(savedSourceRouteIds = wantedSources),
            TripLibraryMapChanges(
                show = tripSourcesToShow(dropped, others),
                hide = wantedSources - link.sourceRouteIds,
            ),
        )
        // The ownership check and the write or delete must see the same file under that name.
        phoneMapPoiFileNameLock.withLock { syncNights(trip, days, progress) }
    }

    private suspend fun withFolders(
        trip: Trip,
        link: TripLibraryLink,
    ): TripLibraryLink {
        var next = link
        val name = trip.name
        organizations.update { organization ->
            val (withRoutes, routeFolder) =
                organization.withTripFolder(link.routeFolder, name, PhoneLibraryFilter.GPX, ::newTripLibraryId)
            val (withPois, poiFolder) =
                withRoutes.withTripFolder(link.poiFolder, name, PhoneLibraryFilter.POIS, ::newTripLibraryId)
            next = link.withFolders(routeFolder, poiFolder)
            withPois
        }
        return next
    }

    /**
     * New day files get their route id saved before they are written, marked unfinished. If the sync stops before
     * they are filed, the next one rewrites and files them under that id instead of writing a second copy.
     */
    private suspend fun syncDays(
        days: List<TripPlanDay>,
        progress: TripSync,
    ) {
        val link = progress.link
        val folderId = link.routeFolderId ?: return
        val wanted = tripLibraryWantedDays(days, names)
        val library = routes.load().routes.associateBy(RouteLibraryRoute::id)
        val libraryNames = library.mapValues { (_, route) -> route.displayName }
        val changes = tripLibraryDayChanges(wanted, link.days, libraryNames)
        val written = link.days.filterKeys { id -> wanted.any { it.day.id == id } }.toMutableMap()
        changes.delete.forEach { routes.deleteRoute(it) }
        changes.rename.forEach { (id, name) -> routes.renameRoute(id, name) }
        val reserved = changes.create.map { want -> want to newTripLibraryId() }
        reserved.forEach { (want, id) -> written[want.day.id] = TripLibraryDayFile(id, UNFILED_DAY_CONTENT_KEY) }
        progress.record(link.copy(savedDays = written.toMap()))
        changes.rewrite.forEach { (want, id) ->
            if (writeDay(want, id)) written[want.day.id] = TripLibraryDayFile(id, want.contentKey)
        }
        // A day reserved by an earlier sync that stopped is filed now that its rewrite went through.
        val refiled =
            changes.rewrite
                .filter { (want, _) ->
                    link.days[want.day.id]?.isUnfiled == true && written[want.day.id]?.contentKey == want.contentKey
                }.map { it.second }
        val created = reserved.filter { (want, id) -> writeDay(want, id) }
        reserved.forEach { (want, _) -> written.remove(want.day.id) }
        created.forEach { (want, id) -> written[want.day.id] = TripLibraryDayFile(id, want.contentKey) }
        val filed = created.mapTo(LinkedHashSet()) { it.second } + refiled
        if (filed.isNotEmpty()) {
            val sources = created.associate { (want, id) -> tripRouteKey(id) to library[want.day.routeId] }
            organizations.update { it.withTripEntries(filed.map(::tripRouteKey), folderId, it.activitiesOf(sources)) }
        }
        val changed =
            filed.isNotEmpty() ||
                changes.rewrite.isNotEmpty() ||
                changes.rename.isNotEmpty() ||
                changes.delete.isNotEmpty()
        progress.record(
            link.copy(savedDays = written.toMap()),
            TripLibraryMapChanges(show = filed, routesChanged = changed),
        )
    }

    /** Cuts the day out of its source GPX; a source that is gone leaves the day without a file for now. */
    private suspend fun writeDay(
        want: TripLibraryWantedDay,
        routeId: String,
    ): Boolean {
        val sourceId = want.day.routeId
        val source = sourceId?.let { routeDetails(it) }
        val bytes = sourceId?.let { routes.routeMapBytes(it) }
        if (source == null || bytes == null) return false
        val parsed = CompanionGpxRouteParser.parse(bytes.inputStream())
        val gpx = TripPlanGpxExporter.export(want.day, source.route.displayName, parsed, source.profile)
        routes.saveGpxRoute(want.name, gpx.toByteArray(), replace = RouteLibraryReplacement(routeId))
        return true
    }

    /**
     * Only the trip's own file is ever rewritten or deleted. When the linked name is free or now belongs to another
     * file, the nights go to a name no POI file has yet.
     */
    private suspend fun syncNights(
        trip: Trip,
        days: List<TripPlanDay>,
        progress: TripSync,
    ) {
        val link = progress.link
        val folderId = link.poiFolderId
        val points = if (folderId == null) emptyList() else nightPoints(days)
        val existing = poiFiles.ownedFileName(trip.id, link)
        val key = points.tripPoiContentKey()
        when {
            folderId == null || (existing != null && key == link.poiContentKey) -> Unit
            // No night left to show: the trip's POI file goes, its folder stays.
            points.isEmpty() -> {
                existing?.let { poiFiles.delete(it) }
                progress.record(
                    link.copy(poiFileName = null, poiContentKey = null),
                    TripLibraryMapChanges(poiFileNames = setOfNotNull(existing)),
                )
            }
            else -> {
                val fileName = existing ?: poiFiles.newFileName(trip.name, names.nightsCategory)
                // Claim the name before writing, so a sync stopped after the write rewrites this file next time.
                progress.record(link.copy(poiFileName = fileName, poiContentKey = null))
                poiFiles.write(fileName, trip.id, points)
                organizations.update { it.withTripEntries(listOf(tripPoiKey(fileName)), folderId) }
                progress.record(
                    link.copy(poiFileName = fileName, poiContentKey = key),
                    TripLibraryMapChanges(poiFileNames = setOf(fileName)),
                )
            }
        }
    }

    private suspend fun nightPoints(days: List<TripPlanDay>): List<PoiSqlitePoint> =
        tripLibraryNightDays(days).mapNotNull { day ->
            val finish = day.routeId?.let { routeDetails(it) }?.tripDayFinish(day)
            finish?.let { tripNightPoint(day, it, names) }
        }

    private suspend fun routeDetails(routeId: String): RouteLibraryRouteDetails? {
        val cached = details.getOrPut(routeId) { routes.routeDetails(routeId) }
        return cached
    }

    private companion object {
        const val TAG = "TripLibrarySync"
    }
}

/** One trip's sync so far: the link as last saved, and the map changes its finished steps ask for. */
private class TripSync(
    var link: TripLibraryLink,
    private val save: (TripLibraryLink) -> Unit,
) {
    var changes = TripLibraryMapChanges()
        private set

    fun record(
        next: TripLibraryLink,
        change: TripLibraryMapChanges = TripLibraryMapChanges(),
    ) {
        save(next)
        link = next
        changes += change
    }
}

/** The trip POI files, in the same SQLite format and folder as the user's other POI files. */
private class TripPoiFiles(
    private val directory: () -> File,
) {
    /** The linked file while it is still the one the trip wrote, not another file that took its name. */
    fun ownedFileName(
        tripId: String,
        link: TripLibraryLink,
    ): String? =
        link.poiFileName?.takeIf { fileName ->
            val file = File(directory(), fileName)
            isTripPoiFile(tripId, link.poiContentKey, readMetadata(file)) {
                runCatching { PoiSqliteCodec.read(file).tripPoiContentKey() }.getOrNull()
            }
        }

    /** Empty for a file that is missing or is no POI database, which is therefore not the trip's. */
    private fun readMetadata(file: File): Map<String, String> {
        if (!file.isFile) return emptyMap()
        // Android's default handler deletes a file it cannot read as a database; this one may be the user's.
        val keepFile = DatabaseErrorHandler { }
        return runCatching {
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY, keepFile).use { database ->
                database.rawQuery("SELECT name, value FROM metadata", null).use { cursor ->
                    buildMap {
                        while (cursor.moveToNext()) put(cursor.getString(0).orEmpty(), cursor.getString(1).orEmpty())
                    }
                }
            }
        }.getOrDefault(emptyMap())
    }

    /** Called under [phoneMapPoiFileNameLock], which the Library's own delete also takes. */
    fun delete(fileName: String) {
        PhoneMapPoiRepository(directory).deleteSourceFile(fileName)
    }

    /** Named after the trip, with " (2)" and so on when a POI file of that name exists. */
    fun newFileName(
        tripName: String,
        fallback: String,
    ): String = tripPoiFileName(tripName, directory().list().orEmpty().toList(), fallback)

    // Write a complete replacement first, then move it into place, so a failed write leaves the old file intact.
    fun write(
        fileName: String,
        tripId: String,
        points: List<PoiSqlitePoint>,
    ) {
        val folder = directory()
        check(folder.exists() || folder.mkdirs()) { "Unable to create the POI directory." }
        val temporary = File(folder, ".$fileName.part")
        try {
            PoiSqliteCodec.write(
                file = temporary,
                points = points,
                options =
                    PoiSqliteWriteOptions(
                        comment = TRIP_POI_COMMENT,
                        writer = TRIP_POI_WRITER,
                        extraMetadata = mapOf(TRIP_POI_OWNER_KEY to tripId),
                    ),
            )
            check(temporary.renameTo(File(folder, fileName))) { "Could not replace the trip POI file." }
        } finally {
            temporary.delete()
        }
    }
}

private val TripLibraryLink.routeFolder: TripFolderLink
    get() = TripFolderLink(routeFolderId, routeFolderName, routeFolderRemoved == true)

private val TripLibraryLink.poiFolder: TripFolderLink
    get() = TripFolderLink(poiFolderId, poiFolderName, poiFolderRemoved == true)

/** A folder the user deleted also drops the files the trip kept there, so it stops managing them. */
private fun TripLibraryLink.withFolders(
    routes: TripFolderLink,
    pois: TripFolderLink,
): TripLibraryLink =
    copy(
        routeFolderId = routes.id,
        routeFolderName = routes.name,
        routeFolderRemoved = routes.removed.takeIf { it },
        savedDays = if (routes.id == null) emptyMap() else savedDays,
        poiFolderId = pois.id,
        poiFolderName = pois.name,
        poiFolderRemoved = pois.removed.takeIf { it },
        poiFileName = if (pois.id == null) null else poiFileName,
    )

private fun newTripLibraryId(): String = UUID.randomUUID().toString()
