package com.glancemap.glancemapcompanionapp.routes

import android.content.Context
import android.util.Log
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryFilter
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryOrganizationStore
import com.glancemap.glancemapcompanionapp.library.deleteFolder
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiRepository
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorage
import com.glancemap.glancemapcompanionapp.refuges.PoiSqliteCodec
import com.glancemap.glancemapcompanionapp.refuges.PoiSqlitePoint
import com.glancemap.glancemapcompanionapp.refuges.PoiSqliteWriteOptions
import kotlinx.coroutines.CancellationException
import java.io.File
import java.util.UUID

/**
 * Writes each mission's Library files: a route folder with one GPX per hiking day, and a POI folder with the
 * nights. Mission edits flow here only; the files are outputs and never feed back into the plan. Callers run it
 * off the main thread, one call at a time.
 */
internal class MissionLibrarySync(
    context: Context,
) : MissionLibraryUpdater {
    private val app = context.applicationContext
    private val routes = RouteLibraryRepository(app)
    private val organizations = PhoneLibraryOrganizationStore(app)
    private val links = MissionLibraryLinkStore(app)
    private val poiFiles = MissionPoiFiles { PhoneOfflineStorage(app).poiDirectory() }
    private val names =
        MissionLibraryNames(
            day = { app.getString(R.string.mission_library_day, it) },
            namedDay = { number, name -> app.getString(R.string.mission_library_day_named, number, name) },
            night = { app.getString(R.string.mission_library_night, it) },
            nightsCategory = app.getString(R.string.mission_library_nights_category),
        )
    private val details = mutableMapOf<String, RouteLibraryRouteDetails?>()

    /** Brings every mission that has a routed day up to date and returns what the map should change. */
    override suspend fun sync(
        adventures: List<MissionAdventure>,
        days: List<MissionPlanDay>,
    ): MissionLibraryMapChanges {
        details.clear()
        val all = links.load().toMutableMap()
        var changes = MissionLibraryMapChanges()
        adventures.forEach { adventure ->
            val adventureDays = days.filter { it.adventureId == adventure.id }
            val saved = all[adventure.id]
            // A mission gets folders with its first routed day; once linked, it keeps following its days, so
            // removing the last routed day still takes that day's files off the map.
            if (saved == null && adventureDays.none { !it.isRestDay && it.routeId != null }) return@forEach
            val others = all.filterKeys { it != adventure.id }.values
            val progress =
                MissionAdventureSync(saved ?: MissionLibraryLink()) { link ->
                    if (all[adventure.id] != link) {
                        all[adventure.id] = link
                        links.save(all)
                    }
                }
            runCatching { syncAdventure(adventure, adventureDays, others, progress) }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    // The mission stays saved, and so does each step that finished; the next mission change
                    // retries the rest, reusing the files already written instead of writing them again.
                    Log.w(TAG, "Could not update the Library files of a mission", error)
                }
            changes += progress.changes
        }
        if (changes.routesChanged) RouteLibraryUpdates.notifyChanged()
        return changes
    }

    /** Drops the links of deleted missions, deleting the folders [choices] ask for, and their linked files. */
    override suspend fun release(
        adventureIds: Set<String>,
        choices: Map<String, MissionLibraryDeletion>,
    ): MissionLibraryMapChanges {
        val all = links.load()
        val released = all.filterKeys { it in adventureIds }
        if (released.isEmpty()) return MissionLibraryMapChanges()
        val organization = organizations.load()
        val removals =
            released.map { (id, link) ->
                missionLibraryRemoval(link, choices[id] ?: MissionLibraryDeletion(), organization)
            }
        val present = routes.load().routes.mapTo(HashSet(), RouteLibraryRoute::id)
        removals.flatMap(MissionLibraryRemoval::routeIds).filter { it in present }.forEach { routes.deleteRoute(it) }
        removals.mapNotNull(MissionLibraryRemoval::poiFileName).forEach { poiFiles.delete(it) }
        val folderIds = removals.flatMap(MissionLibraryRemoval::folderIds)
        organizations.update { current ->
            folderIds.fold(current) { next, id -> if (next.folder(id) == null) next else next.deleteFolder(id) }
        }
        val remaining = all - released.keys
        links.save(remaining)
        if (removals.any { it.routeIds.isNotEmpty() }) RouteLibraryUpdates.notifyChanged()
        val show = missionSourcesToShow(released.values.flatMap(MissionLibraryLink::sourceRouteIds), remaining.values)
        return MissionLibraryMapChanges(show = show, routesChanged = true, poiChanged = true)
    }

    /** The folders each linked mission still has, for its delete popup. */
    override fun folders(): Map<String, MissionLibraryFolders> {
        val organization = organizations.load()
        return links.load().mapValues { (_, link) -> link.folders(organization) }
    }

    /** Each step saves the link as soon as its files are on disk, so a later failure never loses track of them. */
    private suspend fun syncAdventure(
        adventure: MissionAdventure,
        days: List<MissionPlanDay>,
        others: Collection<MissionLibraryLink>,
        progress: MissionAdventureSync,
    ) {
        progress.record(withFolders(adventure, progress.link))
        syncDays(days, progress)
        // The full GPX files the days are cut from: hidden while the mission uses them, shown again after.
        val link = progress.link
        val wantedSources =
            if (link.routeFolderId == null) {
                link.sourceRouteIds
            } else {
                days.filter { !it.isRestDay }.mapNotNullTo(LinkedHashSet(), MissionPlanDay::routeId)
            }
        val dropped = link.sourceRouteIds - wantedSources
        progress.record(
            link.copy(savedSourceRouteIds = wantedSources),
            MissionLibraryMapChanges(
                show = missionSourcesToShow(dropped, others),
                hide = wantedSources - link.sourceRouteIds,
            ),
        )
        syncNights(adventure, days, progress)
    }

    private suspend fun withFolders(
        adventure: MissionAdventure,
        link: MissionLibraryLink,
    ): MissionLibraryLink {
        var next = link
        val name = adventure.name
        organizations.update { organization ->
            val (withRoutes, routeFolder) =
                organization.withMissionFolder(link.routeFolder, name, PhoneLibraryFilter.GPX, ::newMissionLibraryId)
            val (withPois, poiFolder) =
                withRoutes.withMissionFolder(link.poiFolder, name, PhoneLibraryFilter.POIS, ::newMissionLibraryId)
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
        days: List<MissionPlanDay>,
        progress: MissionAdventureSync,
    ) {
        val link = progress.link
        val folderId = link.routeFolderId ?: return
        val wanted = missionLibraryWantedDays(days, names)
        val libraryNames = routes.load().routes.associate { it.id to it.displayName }
        val changes = missionLibraryDayChanges(wanted, link.days, libraryNames)
        val written = link.days.filterKeys { id -> wanted.any { it.day.id == id } }.toMutableMap()
        changes.delete.forEach { routes.deleteRoute(it) }
        changes.rename.forEach { (id, name) -> routes.renameRoute(id, name) }
        val reserved = changes.create.map { want -> want to newMissionLibraryId() }
        reserved.forEach { (want, id) -> written[want.day.id] = MissionLibraryDayFile(id, UNFILED_DAY_CONTENT_KEY) }
        progress.record(link.copy(savedDays = written.toMap()))
        changes.rewrite.forEach { (want, id) ->
            if (writeDay(want, id)) written[want.day.id] = MissionLibraryDayFile(id, want.contentKey)
        }
        // A day reserved by an earlier sync that stopped is filed now that its rewrite went through.
        val refiled =
            changes.rewrite
                .filter { (want, _) ->
                    link.days[want.day.id]?.isUnfiled == true && written[want.day.id]?.contentKey == want.contentKey
                }.map { it.second }
        val created = reserved.filter { (want, id) -> writeDay(want, id) }
        reserved.forEach { (want, _) -> written.remove(want.day.id) }
        created.forEach { (want, id) -> written[want.day.id] = MissionLibraryDayFile(id, want.contentKey) }
        val filed = created.mapTo(LinkedHashSet()) { it.second } + refiled
        if (filed.isNotEmpty()) {
            organizations.update { it.withMissionEntries(filed.map(::missionRouteKey), folderId) }
        }
        val changed =
            filed.isNotEmpty() ||
                changes.rewrite.isNotEmpty() ||
                changes.rename.isNotEmpty() ||
                changes.delete.isNotEmpty()
        progress.record(
            link.copy(savedDays = written.toMap()),
            MissionLibraryMapChanges(show = filed, routesChanged = changed),
        )
    }

    /** Cuts the day out of its source GPX; a source that is gone leaves the day without a file for now. */
    private suspend fun writeDay(
        want: MissionLibraryWantedDay,
        routeId: String,
    ): Boolean {
        val sourceId = want.day.routeId
        val source = sourceId?.let { routeDetails(it) }
        val bytes = sourceId?.let { routes.routeMapBytes(it) }
        if (source == null || bytes == null) return false
        val parsed = CompanionGpxRouteParser.parse(bytes.inputStream())
        val gpx = MissionPlanGpxExporter.export(want.day, source.route.displayName, parsed, source.profile)
        routes.saveGpxRoute(want.name, gpx.toByteArray(), replace = RouteLibraryReplacement(routeId))
        return true
    }

    /** Only the file the link names is ever rewritten; a new one gets a name no POI file has yet. */
    private suspend fun syncNights(
        adventure: MissionAdventure,
        days: List<MissionPlanDay>,
        progress: MissionAdventureSync,
    ) {
        val link = progress.link
        val folderId = link.poiFolderId
        val points = if (folderId == null) emptyList() else nightPoints(days)
        val existing = link.poiFileName?.takeIf(poiFiles::exists)
        val key = points.missionPoiContentKey()
        when {
            folderId == null || (existing != null && key == link.poiContentKey) -> Unit
            // No night left to show: the mission's POI file goes, its folder stays.
            points.isEmpty() -> {
                existing?.let { poiFiles.delete(it) }
                progress.record(
                    link.copy(poiFileName = null, poiContentKey = null),
                    MissionLibraryMapChanges(poiChanged = existing != null),
                )
            }
            else -> {
                val fileName = existing ?: poiFiles.newFileName(adventure.name, names.nightsCategory)
                // Claim the name before writing, so a sync stopped after the write rewrites this file next time.
                progress.record(link.copy(poiFileName = fileName, poiContentKey = null))
                poiFiles.write(fileName, points)
                organizations.update { it.withMissionEntries(listOf(missionPoiKey(fileName)), folderId) }
                progress.record(
                    link.copy(poiFileName = fileName, poiContentKey = key),
                    MissionLibraryMapChanges(poiChanged = true),
                )
            }
        }
    }

    private suspend fun nightPoints(days: List<MissionPlanDay>): List<PoiSqlitePoint> =
        missionLibraryNightDays(days).mapNotNull { day ->
            val finish = day.routeId?.let { routeDetails(it) }?.missionDayFinish(day)
            finish?.let { missionNightPoint(day, it, names) }
        }

    private suspend fun routeDetails(routeId: String): RouteLibraryRouteDetails? {
        val cached = details.getOrPut(routeId) { routes.routeDetails(routeId) }
        return cached
    }

    private companion object {
        const val TAG = "MissionLibrarySync"
    }
}

/** One mission's sync so far: the link as last saved, and the map changes its finished steps ask for. */
private class MissionAdventureSync(
    var link: MissionLibraryLink,
    private val save: (MissionLibraryLink) -> Unit,
) {
    var changes = MissionLibraryMapChanges()
        private set

    fun record(
        next: MissionLibraryLink,
        change: MissionLibraryMapChanges = MissionLibraryMapChanges(),
    ) {
        save(next)
        link = next
        changes += change
    }
}

/** The mission POI files, in the same SQLite format and folder as the user's other POI files. */
private class MissionPoiFiles(
    private val directory: () -> File,
) {
    fun exists(fileName: String): Boolean = File(directory(), fileName).isFile

    suspend fun delete(fileName: String) {
        PhoneMapPoiRepository(directory).deleteSource(fileName)
    }

    /** Named after the mission, with " (2)" and so on when a POI file of that name exists. */
    fun newFileName(
        missionName: String,
        fallback: String,
    ): String = missionPoiFileName(missionName, directory().list().orEmpty().toList(), fallback)

    // Write a complete replacement first, then move it into place, so a failed write leaves the old file intact.
    fun write(
        fileName: String,
        points: List<PoiSqlitePoint>,
    ) {
        val folder = directory()
        check(folder.exists() || folder.mkdirs()) { "Unable to create the POI directory." }
        val temporary = File(folder, ".$fileName.part")
        try {
            PoiSqliteCodec.write(
                file = temporary,
                points = points,
                options = PoiSqliteWriteOptions(comment = "Mission nights", writer = "glancemap-phone"),
            )
            check(temporary.renameTo(File(folder, fileName))) { "Could not replace the mission POI file." }
        } finally {
            temporary.delete()
        }
    }
}

private val MissionLibraryLink.routeFolder: MissionFolderLink
    get() = MissionFolderLink(routeFolderId, routeFolderName, routeFolderRemoved == true)

private val MissionLibraryLink.poiFolder: MissionFolderLink
    get() = MissionFolderLink(poiFolderId, poiFolderName, poiFolderRemoved == true)

/** A folder the user deleted also drops the files the mission kept there, so it stops managing them. */
private fun MissionLibraryLink.withFolders(
    routes: MissionFolderLink,
    pois: MissionFolderLink,
): MissionLibraryLink =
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

private fun newMissionLibraryId(): String = UUID.randomUUID().toString()
