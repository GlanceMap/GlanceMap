package com.glancemap.glancemapcompanionapp.routes

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.AtomicFile
import androidx.core.content.FileProvider
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.diagnostics.CompanionJourneyDiagnostics
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettingsPreferences
import com.glancemap.glancemapcompanionapp.map.gpx.phoneGpxDisplayNameFromFileName
import com.glancemap.glancemapcompanionapp.map.gpx.toTrailPacingConfig
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettingsPreferences
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorage
import com.glancemap.trailcore.geo.haversineDistanceMeters
import com.glancemap.trailcore.profile.TrailPacingConfig
import com.glancemap.trailcore.profile.TrailPoint
import com.glancemap.trailcore.profile.TrailRouteProfile
import com.glancemap.trailcore.profile.buildTrailRouteProfile
import com.glancemap.trailcore.profile.windowFromDistance
import com.glancemap.trailcore.routing.BRouterRouteOutput
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.UUID

/**
 * A managed GPX keeps its user-facing filename identity separate from the physical file and GPX
 * XML metadata. Older indexes used `title`; the alternate name keeps those records readable.
 */
data class RouteLibraryRoute(
    @field:SerializedName(value = "id", alternate = ["a"])
    val id: String,
    @field:SerializedName(value = "displayName", alternate = ["title", "b"])
    val displayName: String,
    @field:SerializedName(value = "storedFileName", alternate = ["c"])
    val storedFileName: String,
    @field:SerializedName(value = "importedAtMillis", alternate = ["d"])
    val importedAtMillis: Long,
    @field:SerializedName(value = "summary", alternate = ["e"])
    val summary: RouteLibrarySummary,
    @field:SerializedName(value = "metadataTitle", alternate = ["f"])
    val metadataTitle: String? = null,
    @field:SerializedName("recording")
    val isRecording: Boolean = false,
    @field:SerializedName("sourceExportId")
    val sourceExportId: String? = null,
    @field:SerializedName("publishedTrailId")
    val publishedTrailId: String? = null,
    // Recorded `gmap:activityProfile`; blank once checked and absent, null when not yet read.
    @field:SerializedName("activityProfile")
    val activityProfile: String? = null,
    // Drawn or generated in the app, so the Library files it under My creation; null when not yet checked.
    @field:SerializedName("createdInApp")
    val createdInApp: Boolean? = null,
)

/** A Library route saved under a fixed id, as trip day files are; [select] also makes it the selection. */
internal data class RouteLibraryReplacement(
    val routeId: String,
    val select: Boolean = false,
)

data class RouteLibrarySummary(
    @field:SerializedName(value = "distanceMeters", alternate = ["a"])
    val distanceMeters: Double,
    @field:SerializedName(value = "elevationGainMeters", alternate = ["b"])
    val elevationGainMeters: Double,
    @field:SerializedName(value = "elevationLossMeters", alternate = ["c"])
    val elevationLossMeters: Double,
    @field:SerializedName(value = "estimatedDurationSeconds", alternate = ["d"])
    val estimatedDurationSeconds: Double,
    @field:SerializedName(value = "waypointCount", alternate = ["e"])
    val waypointCount: Int,
    @field:SerializedName(value = "firstThirtyMinutesDistanceMeters", alternate = ["f"])
    val firstThirtyMinutesDistanceMeters: Double,
    @field:SerializedName(value = "firstThirtyMinutesAscentMeters", alternate = ["g"])
    val firstThirtyMinutesAscentMeters: Double,
    // A recording's active time from its GPX metadata; 0 once checked and absent, null when not yet read.
    @field:SerializedName("recordedDurationSeconds")
    val recordedDurationSeconds: Double? = null,
)

data class RouteLibraryRouteDetails(
    val route: RouteLibraryRoute,
    val profile: TrailRouteProfile,
    val waypoints: List<RouteLibraryWaypoint>,
    val pacing: TrailPacingConfig = TrailPacingConfig(),
)

data class RouteLibraryWaypoint(
    val title: String,
    val description: String?,
    val distanceFromStartMeters: Double,
)

data class RouteLibraryUiState(
    val routes: List<RouteLibraryRoute> = emptyList(),
    val selectedRouteId: String? = null,
    val isLoading: Boolean = true,
    val isImporting: Boolean = false,
    val message: String? = null,
) {
    val selectedRoute: RouteLibraryRoute?
        get() = routes.firstOrNull { it.id == selectedRouteId }
}

@Suppress("TooManyFunctions")
class RouteLibraryRepository(
    context: Context,
) : RouteLibrarySource {
    private val appContext = context.applicationContext
    private val gson = Gson()

    // REC and the library UI use different repository instances over the same files.
    private val mutex = libraryMutex
    private val storage = PhoneOfflineStorage(appContext)
    private val routesDirectory: File
        get() = storage.routesDirectory()
    private val indexFile: File
        get() = File(routesDirectory, INDEX_FILE_NAME)
    private val gpxSettingsPreferences = PhoneMapGpxSettingsPreferences(appContext)
    private val generalSettingsPreferences = PhoneGeneralSettingsPreferences(appContext)

    override suspend fun load(): RouteLibraryUiState =
        mutex.withLock {
            val index = readIndexWithRecordingMetadata()
            val routes = index.routes.filter { route -> File(routesDirectory, route.storedFileName).isFile }
            val selectedRouteId = index.selectedRouteId?.takeIf { id -> routes.any { it.id == id } }
            RouteLibraryUiState(
                routes = routes.sortedByDescending(RouteLibraryRoute::importedAtMillis),
                selectedRouteId = selectedRouteId,
                isLoading = false,
            )
        }

    override suspend fun importRoute(
        uri: Uri,
        isRecording: Boolean,
        sourceExportId: String?,
    ): RouteLibraryUiState =
        importRoute(uri, displayNameFor(uri), isRecording, sourceExportId).also { imported ->
            // A source export is a file received from the watch that was kept for a manual import.
            if (isRecording && sourceExportId != null) {
                StoredRecordingUpdates.notifyStored(imported.routes.first().id, fromWatch = true)
            }
        }

    /**
     * Adds a GPX opened from another app or picked for a trip; [select] false keeps the selection, so the track
     * stays hidden and the Activity does not take it as Today's hike.
     */
    internal suspend fun importOpenedRoute(
        uri: Uri,
        displayName: String = displayNameFor(uri),
        select: Boolean,
        sourceExportId: String? = null,
    ): RouteLibraryRoute {
        val imported = importRoute(uri, displayName, sourceExportId = sourceExportId, select = select)
        return imported.routes.first()
    }

    /** The stored route with exactly this file content, so opening the same GPX again is recognised. */
    internal suspend fun findRouteByContent(bytes: ByteArray): RouteLibraryRoute? =
        mutex.withLock {
            readIndex().routes.firstOrNull { route ->
                val file = File(routesDirectory, route.storedFileName)
                file.isFile && file.length() == bytes.size.toLong() && file.readBytes().contentEquals(bytes)
            }
        }

    @Suppress("LongMethod") // Import, parse, profile, and index updates are one atomic repository operation.
    private suspend fun importRoute(
        uri: Uri,
        displayName: String,
        isRecording: Boolean = false,
        sourceExportId: String? = null,
        select: Boolean = true,
    ): RouteLibraryUiState =
        mutex.withLock {
            routesDirectory.mkdirs()
            val id = UUID.randomUUID().toString()
            val storedFileName = "$id.gpx"
            val destination = File(routesDirectory, storedFileName)
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                destination.outputStream().use { output -> input.copyTo(output) }
            } ?: error(appContext.getString(R.string.route_library_cannot_read_the_selected_gpx_file))

            val parsed =
                runCatching {
                    destination.inputStream().use(CompanionGpxRouteParser::parse)
                }.getOrElse { error ->
                    destination.delete()
                    throw IllegalArgumentException(
                        error.message ?: appContext.getString(R.string.route_library_could_not_read_the_gpx_route),
                        error,
                    )
                }
            saveParsedRouteLocked(
                destination = destination,
                parsed = parsed,
                displayName = displayName,
                isRecording = isRecording,
                sourceExportId = sourceExportId,
                select = select,
            )
        }

    /**
     * Watch files carry their checksum, so a re-sent recording or route is never stored twice.
     * [displayName] names the route when the received file's name had to be adjusted for storage.
     */
    internal suspend fun importWatchRoute(
        file: File,
        sha256: String,
        displayName: String = file.name,
    ): WatchRouteImport =
        mutex
            .withLock {
                val stored = readIndex().routes.filter { File(routesDirectory, it.storedFileName).isFile }
                stored.findWatchRoute(sha256)?.let { return@withLock WatchRouteImport.AlreadyInLibrary(it) }
                routesDirectory.mkdirs()
                val destination = File(routesDirectory, "${UUID.randomUUID()}.gpx")
                file.copyTo(destination)
                val parsed =
                    runCatching {
                        destination.inputStream().use(CompanionGpxRouteParser::parse)
                    }.getOrElse { error ->
                        destination.delete()
                        val message =
                            error.message ?: appContext.getString(R.string.route_library_could_not_read_the_gpx_route)
                        throw IllegalArgumentException(message, error)
                    }
                val state =
                    saveParsedRouteLocked(
                        destination = destination,
                        parsed = parsed,
                        displayName = displayName,
                        isRecording = parsed.activityStatistics != null,
                        sourceExportId = watchRouteExportId(sha256),
                    )
                WatchRouteImport.Added(state.routes.first { it.id == destination.nameWithoutExtension })
            }.also { imported ->
                RouteLibraryUpdates.notifyChanged()
                if (imported is WatchRouteImport.Added && imported.route.isRecording) {
                    StoredRecordingUpdates.notifyStored(imported.route.id, fromWatch = true)
                }
            }

    suspend fun saveGeneratedRoute(
        output: BRouterRouteOutput,
    ): RouteLibraryUiState = saveGpxRoute(output.title, output.gpxBytes, createdInApp = true)

    /**
     * Shared GPX import/index flow for generated and discovered routes. [replace] saves under a fixed id: a new
     * route, or an existing one rewritten in place so its map visibility and Library placement survive. Its bytes
     * are read before anything is written, so a broken GPX never replaces a good file.
     */
    internal suspend fun saveGpxRoute(
        displayName: String,
        gpxBytes: ByteArray,
        publishedTrailId: String? = null,
        createdInApp: Boolean = false,
        replace: RouteLibraryReplacement? = null,
    ): RouteLibraryUiState =
        mutex.withLock {
            val index = readIndex()
            val existing =
                index.routes.firstOrNull {
                    publishedTrailId != null &&
                        it.publishedTrailId == publishedTrailId &&
                        File(routesDirectory, it.storedFileName).isFile
                }
            if (existing != null) {
                writeIndex(index.copy(selectedRouteId = existing.id))
                return@withLock RouteLibraryUiState(index.routes, existing.id, isLoading = false)
            }
            routesDirectory.mkdirs()
            val id = replace?.routeId ?: UUID.randomUUID().toString()
            val destination = File(routesDirectory, "$id.gpx")
            replace?.let { CompanionGpxRouteParser.parse(gpxBytes.inputStream()) }
            // Written beside the route and moved into place once complete, so a failed write never leaves a
            // half-written GPX, nor destroys the one a replacement was meant to update.
            val temporary = File(routesDirectory, ".$id.gpx.part")
            val parsed =
                try {
                    temporary.writeBytes(gpxBytes)
                    val parsed =
                        runCatching {
                            temporary.inputStream().use(CompanionGpxRouteParser::parse)
                        }.getOrElse { error ->
                            throw IllegalArgumentException(
                                error.message
                                    ?: appContext.getString(
                                        R.string.route_library_could_not_read_the_generated_gpx_route,
                                    ),
                                error,
                            )
                        }
                    check(temporary.renameTo(destination)) { "Could not save the GPX route." }
                    parsed
                } finally {
                    temporary.delete()
                }
            val saved =
                saveParsedRouteLocked(
                    destination = destination,
                    parsed = parsed,
                    displayName = displayName,
                    publishedTrailId = publishedTrailId,
                    select = replace?.select ?: true,
                )
            markCreationOriginLocked(id, createdInApp, saved)
        }

    /** Records where a new route came from; if this write is lost, the next load reads it from the GPX header. */
    private fun markCreationOriginLocked(
        id: String,
        createdInApp: Boolean,
        saved: RouteLibraryUiState,
    ): RouteLibraryUiState {
        val index = readIndex()
        val updated =
            index.copy(routes = index.routes.map { if (it.id == id) it.copy(createdInApp = createdInApp) else it })
        writeIndex(updated)
        return saved.copy(routes = saved.routes.map { if (it.id == id) it.copy(createdInApp = createdInApp) else it })
    }

    /** Writes a completed phone recording into the managed Library as one retryable operation. */
    @Suppress("TooGenericExceptionCaught") // Delete the unindexed file after any retryable save failure.
    suspend fun saveRecordedGpx(
        displayName: String,
        gpxBytes: ByteArray,
        recordingId: String = UUID.randomUUID().toString(),
    ): RouteLibraryUiState =
        mutex.withLock {
            require(gpxBytes.isNotEmpty()) { appContext.getString(R.string.route_library_could_not_read_the_gpx_route) }
            routesDirectory.mkdirs()
            val id = UUID.fromString(recordingId).toString()
            val temporary = File(routesDirectory, ".$id.${UUID.randomUUID()}.tmp")
            val destination = File(routesDirectory, "$id.gpx")
            val alreadyFinalized = destination.isFile
            try {
                if (!alreadyFinalized) {
                    temporary.outputStream().use { output ->
                        output.write(gpxBytes)
                        output.fd.sync()
                    }
                }
                val parsedFrom = if (alreadyFinalized) destination else temporary
                val parsed = parsedFrom.inputStream().use(CompanionGpxRouteParser::parse)
                check(parsed.points.size >= 2) {
                    appContext.getString(R.string.route_library_could_not_read_the_gpx_route)
                }
                if (!alreadyFinalized) {
                    check(temporary.renameTo(destination)) { "Could not finalize the recording file" }
                }
                try {
                    saveParsedRouteLocked(
                        destination = destination,
                        parsed = parsed,
                        displayName = displayName,
                        isRecording = true,
                    ).also {
                        // Stored and indexed. The listener only notes the id, and cannot fail this save.
                        StoredRecordingUpdates.notifyStored(id, fromWatch = false)
                    }
                } catch (error: Exception) {
                    if (!alreadyFinalized) destination.delete()
                    throw error
                }
            } finally {
                temporary.delete()
            }
        }

    override suspend fun selectRoute(routeId: String): RouteLibraryUiState =
        mutex.withLock {
            val index = readIndex()
            val selectedRouteId = routeId.takeIf { id -> index.routes.any { it.id == id } }
            val next = index.copy(selectedRouteId = selectedRouteId)
            writeIndex(next)
            RouteLibraryUiState(
                routes = next.routes.sortedByDescending(RouteLibraryRoute::importedAtMillis),
                selectedRouteId = selectedRouteId,
                isLoading = false,
            )
        }

    override suspend fun renameRoute(
        routeId: String,
        newTitle: String,
    ): RouteLibraryUiState =
        mutex.withLock {
            val index = readIndex()
            require(
                newTitle.trim().isNotBlank(),
            ) { appContext.getString(R.string.route_library_enter_a_gpx_name_first) }
            val normalizedDisplayName = phoneGpxDisplayNameFromFileName(newTitle)
            require(
                index.routes.any { route ->
                    route.id == routeId
                },
            ) { appContext.getString(R.string.route_library_the_gpx_route_could_not_be_found) }
            val next =
                index.copy(
                    routes =
                        index.routes.map { route ->
                            if (route.id == routeId) route.copy(displayName = normalizedDisplayName) else route
                        },
                )
            writeIndex(next)
            RouteLibraryUiState(
                routes = next.routes.sortedByDescending(RouteLibraryRoute::importedAtMillis),
                selectedRouteId = next.selectedRouteId,
                isLoading = false,
            )
        }

    override suspend fun deleteRoute(routeId: String): RouteLibraryUiState =
        mutex.withLock {
            val index = readIndex()
            val route =
                index.routes.firstOrNull { item -> item.id == routeId }
                    ?: error(appContext.getString(R.string.route_library_the_gpx_route_could_not_be_found))
            val file = File(routesDirectory, route.storedFileName)
            require(!file.exists() || file.delete()) {
                appContext.getString(R.string.route_library_the_gpx_route_could_not_be_deleted)
            }
            val next =
                index.copy(
                    routes = index.routes.filterNot { item -> item.id == routeId },
                    selectedRouteId = index.selectedRouteId.takeUnless { it == routeId },
                )
            writeIndex(next)
            RouteLibraryUiState(
                routes = next.routes.sortedByDescending(RouteLibraryRoute::importedAtMillis),
                selectedRouteId = next.selectedRouteId,
                isLoading = false,
            )
        }

    override fun contentUriFor(routeId: String): Uri? {
        val route = readIndex().routes.firstOrNull { it.id == routeId } ?: return null
        val file = File(routesDirectory, route.storedFileName)
        return file.takeIf(File::isFile)?.let(::contentUriForFile)
    }

    /** Returns the source GPX for a full day, or a disposable GPX export for a route segment. */
    override suspend fun contentUriFor(day: TripPlanDay): Uri? =
        mutex.withLock {
            if (day.isRestDay || day.routeId == null) return@withLock null
            val route = readIndex().routes.firstOrNull { it.id == day.routeId } ?: return@withLock null
            val sourceFile = File(routesDirectory, route.storedFileName)
            if (!sourceFile.isFile) return@withLock null
            val parsedRoute = sourceFile.inputStream().use(CompanionGpxRouteParser::parse)
            val profile =
                buildTrailRouteProfile(
                    parsedRoute.points,
                    gpxSettingsPreferences.load().toTrailPacingConfig(
                        parsedRoute.points,
                        generalSettingsPreferences.load(),
                    ),
                )
            if (day.isWholeRoute(profile.totalDistanceMeters)) {
                return@withLock contentUriForFile(sourceFile)
            }
            val exportDirectory =
                File(appContext.cacheDir, TRIP_PLAN_EXPORT_DIRECTORY).apply(File::mkdirs)
            val exportFile = File(exportDirectory, "trip-day-${day.id}.gpx")
            exportFile.writeText(
                TripPlanGpxExporter.export(
                    day = day,
                    routeTitle = route.displayName,
                    parsedRoute = parsedRoute,
                    profile = profile,
                ),
            )
            contentUriForFile(exportFile)
        }

    /** Loads only the points needed for map display, without building a route profile. */
    internal suspend fun routeMapPoints(routeId: String): List<TrailPoint>? =
        mutex.withLock {
            val route = readIndex().routes.firstOrNull { it.id == routeId } ?: return@withLock null
            val file = File(routesDirectory, route.storedFileName)
            if (!file.isFile) return@withLock null
            file.inputStream().use(CompanionGpxRouteParser::parse).points
        }

    internal suspend fun routeMapBytes(routeId: String): ByteArray? =
        mutex.withLock {
            val route = readIndex().routes.firstOrNull { it.id == routeId } ?: return@withLock null
            val file = File(routesDirectory, route.storedFileName)
            if (!file.isFile) return@withLock null
            file.inputStream().use(CompanionGpxRouteParser::readBoundedGpx)
        }

    override suspend fun routeDetails(routeId: String): RouteLibraryRouteDetails? =
        mutex.withLock {
            val route = readIndex().routes.firstOrNull { it.id == routeId } ?: return@withLock null
            val file = File(routesDirectory, route.storedFileName)
            if (!file.isFile) return@withLock null
            val parsed = file.inputStream().use(CompanionGpxRouteParser::parse)
            val pacing =
                gpxSettingsPreferences.load().toTrailPacingConfig(
                    parsed.points,
                    generalSettingsPreferences.load(),
                )
            val profile = buildTrailRouteProfile(parsed.points, pacing)
            RouteLibraryRouteDetails(
                route = route,
                profile = profile,
                pacing = pacing,
                waypoints =
                    parsed.waypoints
                        .mapNotNull { waypoint ->
                            val title = waypoint.title ?: waypoint.description ?: return@mapNotNull null
                            RouteLibraryWaypoint(
                                title = title,
                                description = waypoint.description?.takeIf { it != title },
                                distanceFromStartMeters = profile.nearestPointDistanceFromStart(waypoint),
                            )
                        }.sortedBy(RouteLibraryWaypoint::distanceFromStartMeters),
            )
        }

    /**
     * Fills the activity profile and recorded time once for recordings indexed before they were stored, and
     * whether each route was made in the app, for routes indexed before that was stored.
     */
    private fun readIndexWithRecordingMetadata(): RouteLibraryIndex {
        val index = readIndexWithCreationOrigin()
        if (index.routes.none(RouteLibraryRoute::needsRecordingMetadata)) return index
        val updated =
            index.copy(
                routes =
                    index.routes.map { route ->
                        if (!route.needsRecordingMetadata()) return@map route
                        val file = File(routesDirectory, route.storedFileName)
                        if (!file.isFile) return@map route
                        val header = gpxHeaderText(file).orEmpty()
                        route.copy(
                            activityProfile = route.activityProfile ?: gpxHeaderActivityProfile(header).orEmpty(),
                            summary =
                                route.summary.copy(
                                    recordedDurationSeconds =
                                        route.summary.recordedDurationSeconds
                                            ?: gpxHeaderRecordedDurationSeconds(header) ?: 0.0,
                                ),
                        )
                    },
            )
        runCatching { writeIndex(updated) }
        return updated
    }

    private fun readIndexWithCreationOrigin(): RouteLibraryIndex {
        val index = readIndex()
        if (index.routes.none { it.createdInApp == null }) return index
        val updated =
            index.copy(
                routes =
                    index.routes.map { route ->
                        if (route.createdInApp != null) return@map route
                        val file = File(routesDirectory, route.storedFileName)
                        val header = file.takeIf(File::isFile)?.let(::gpxHeaderText)
                        route.copy(createdInApp = route.looksCreatedInApp(header.orEmpty()))
                    },
            )
        runCatching { writeIndex(updated) }
        return updated
    }

    private fun readIndex(): RouteLibraryIndex {
        val file = AtomicFile(indexFile)
        if (!indexFile.exists() && !File(indexFile.path + ".bak").exists()) return RouteLibraryIndex()
        return file.openRead().reader().use { reader ->
            requireNotNull(gson.fromJson(reader, RouteLibraryIndex::class.java)) { "Route library index is empty" }
        }
    }

    private fun writeIndex(index: RouteLibraryIndex) {
        routesDirectory.mkdirs()
        val file = AtomicFile(indexFile)
        val output = file.startWrite()
        try {
            val writer = output.writer(Charsets.UTF_8)
            gson.toJson(index, writer)
            writer.flush()
            file.finishWrite(output)
            val persisted = file.openRead().reader().use { gson.fromJson(it, RouteLibraryIndex::class.java) }
            check(persisted == index) { "Could not finalize the route library index" }
        } catch (failure: java.io.IOException) {
            file.failWrite(output)
            throw failure
        } catch (failure: com.google.gson.JsonIOException) {
            file.failWrite(output)
            throw failure
        }
    }

    @Suppress("LongParameterList") // Optional origin fields preserve existing import and recording callers.
    private fun saveParsedRouteLocked(
        destination: File,
        parsed: ParsedCompanionRoute,
        displayName: String,
        isRecording: Boolean = false,
        sourceExportId: String? = null,
        publishedTrailId: String? = null,
        select: Boolean = true,
    ): RouteLibraryUiState {
        val id = destination.nameWithoutExtension
        val profile =
            buildTrailRouteProfile(
                parsed.points,
                gpxSettingsPreferences.load().toTrailPacingConfig(
                    parsed.points,
                    generalSettingsPreferences.load(),
                ),
            )
        val firstThirtyMinutes =
            profile.windowFromDistance(
                startDistanceMeters = 0.0,
                maximumDurationSeconds = NEXT_WINDOW_SECONDS,
            )
        val route =
            RouteLibraryRoute(
                id = id,
                displayName = phoneGpxDisplayNameFromFileName(displayName),
                storedFileName = destination.name,
                importedAtMillis = System.currentTimeMillis(),
                summary =
                    RouteLibrarySummary(
                        distanceMeters = profile.totalDistanceMeters,
                        elevationGainMeters = profile.totalAscentMeters,
                        elevationLossMeters = profile.totalDescentMeters,
                        estimatedDurationSeconds = profile.estimatedDurationSeconds,
                        waypointCount = parsed.waypoints.size,
                        firstThirtyMinutesDistanceMeters = firstThirtyMinutes.distanceMeters,
                        firstThirtyMinutesAscentMeters = firstThirtyMinutes.ascentMeters,
                        recordedDurationSeconds = parsed.recordedDurationSeconds(isRecording),
                    ),
                metadataTitle = parsed.title,
                isRecording = isRecording,
                sourceExportId = sourceExportId,
                publishedTrailId = publishedTrailId,
                activityProfile = parsed.activityStatistics?.activityProfile.orEmpty(),
            )
        val previous = readIndex()
        val next =
            RouteLibraryIndex(
                routes = listOf(route) + previous.routes.filterNot { existing -> existing.id == route.id },
                selectedRouteId = if (select) route.id else previous.selectedRouteId,
            )
        writeIndex(next)
        CompanionJourneyDiagnostics.routeImportSucceeded(
            pointCount = parsed.points.size,
            waypointCount = parsed.waypoints.size,
            elevationCount = parsed.points.count { point -> point.elevationMeters != null },
        )
        return RouteLibraryUiState(
            routes = next.routes,
            selectedRouteId = next.selectedRouteId,
            isLoading = false,
        )
    }

    private fun displayNameFor(uri: Uri): String {
        val documentName =
            runCatching {
                appContext.contentResolver
                    .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { cursor ->
                        val nameColumn = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameColumn >= 0 && cursor.moveToFirst()) cursor.getString(nameColumn) else null
                    }
            }.getOrNull()?.takeIf(String::isNotBlank)
        val uriName = uri.lastPathSegment?.let(Uri::decode)
        val sourceName = documentName ?: uriName
        return when {
            documentName != null -> phoneGpxDisplayNameFromFileName(documentName)
            sourceName?.trim()?.endsWith(".gpx", ignoreCase = true) == true ->
                phoneGpxDisplayNameFromFileName(sourceName)
            else -> "Imported route"
        }
    }

    private fun TrailRouteProfile.nearestPointDistanceFromStart(waypoint: RouteWaypoint): Double {
        val nearestPointIndex =
            points.indices.minByOrNull { index ->
                haversineDistanceMeters(points[index].location, waypoint.location)
            } ?: return 0.0
        return cumulativeDistanceMeters[nearestPointIndex]
    }

    private fun contentUriForFile(file: File): Uri =
        phoneRouteShareUri(file, appContext.cacheDir) { shareableFile ->
            FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}.fileprovider",
                shareableFile,
            )
        }

    private data class RouteLibraryIndex(
        @field:SerializedName(value = "routes", alternate = ["a"])
        val routes: List<RouteLibraryRoute> = emptyList(),
        @field:SerializedName(value = "selectedRouteId", alternate = ["b"])
        val selectedRouteId: String? = null,
    )

    private companion object {
        val libraryMutex = Mutex()
        const val INDEX_FILE_NAME = "routes.json"
        const val TRIP_PLAN_EXPORT_DIRECTORY = "trip-plan-exports"
        const val NEXT_WINDOW_SECONDS = 30.0 * 60.0
    }
}

private const val GPX_HEADER_SCAN_CHARS = 16 * 1024
private val gpxActivityProfilePattern = Regex("""<(?:\w+:)?activityProfile>\s*([A-Za-z_]+)\s*</""")
private val gpxDurationPattern = Regex("""<(?:\w+:)?durationSeconds>\s*([0-9.]+)\s*</""")
private val gpxTotalDurationPattern = Regex("""<(?:\w+:)?totalDurationSeconds>\s*([0-9.]+)\s*</""")

/** Active time, falling back to total time; 0 marks a recording checked without one. */
private fun ParsedCompanionRoute.recordedDurationSeconds(isRecording: Boolean): Double? {
    val statistics = activityStatistics
    return when {
        !isRecording -> null
        statistics == null -> 0.0
        else -> statistics.durationSeconds ?: statistics.totalDurationSeconds ?: 0.0
    }
}

private fun RouteLibraryRoute.needsRecordingMetadata(): Boolean {
    val missingTime = summary.recordedDurationSeconds == null
    return isRecording && (activityProfile == null || missingTime)
}

/** Recording metadata is written before the track, so the header is enough to read it. */
internal fun gpxHeaderText(file: File): String? =
    runCatching {
        val buffer = CharArray(GPX_HEADER_SCAN_CHARS)
        var read = 0
        file.reader().use { reader ->
            while (read < buffer.size) {
                val count = reader.read(buffer, read, buffer.size - read)
                if (count < 0) break
                read += count
            }
        }
        String(buffer, 0, read)
    }.getOrNull()

internal fun gpxHeaderActivityProfile(file: File): String? = gpxHeaderText(file)?.let(::gpxHeaderActivityProfile)

internal fun gpxHeaderActivityProfile(header: String): String? {
    val match = gpxActivityProfilePattern.find(header) ?: return null
    return match.groupValues[1]
}

/** Active time, falling back to total time, as the recorder writes them in the GPX metadata. */
internal fun gpxHeaderRecordedDurationSeconds(header: String): Double? =
    (gpxDurationPattern.find(header) ?: gpxTotalDurationPattern.find(header))
        ?.groupValues
        ?.get(1)
        ?.toDoubleOrNull()
        ?.takeIf { it.isFinite() && it > 0.0 }

private val gpxAppCreatorPattern =
    Regex("""<gpx\b[^>]*\bcreator\s*=\s*["'](?:GlanceMap|BRouter)""", RegexOption.IGNORE_CASE)

/**
 * For routes indexed before their origin was stored: a plain route (not a recording, not from the watch or a
 * published trail) written by GlanceMap's route tools or BRouter was made in the app.
 */
internal fun RouteLibraryRoute.looksCreatedInApp(gpxHeader: String): Boolean =
    !isRecording &&
        sourceExportId == null &&
        publishedTrailId == null &&
        gpxAppCreatorPattern.containsMatchIn(gpxHeader)
