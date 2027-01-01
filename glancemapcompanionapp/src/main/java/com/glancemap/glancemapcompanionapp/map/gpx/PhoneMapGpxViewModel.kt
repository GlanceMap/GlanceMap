package com.glancemap.glancemapcompanionapp.map.gpx

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.diagnostics.PhonePerformanceTelemetry
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryOrganization
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryOrganizationStore
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryRouteSortFacts
import com.glancemap.glancemapcompanionapp.library.routeActivity
import com.glancemap.glancemapcompanionapp.routes.CompanionGpxRouteParser
import com.glancemap.glancemapcompanionapp.routes.ParsedCompanionRoute
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class PhoneMapGpxUiState(
    val items: List<PhoneMapGpxItem> = emptyList(),
    val isLoading: Boolean = false,
    val hasLoaded: Boolean = false,
    val savedEnabledIds: Set<String>? = null,
) {
    /**
     * Before the first load a track follows its saved choice, so a track turned off in an earlier session
     * never flashes on. Afterwards a track missing from the list stays visible.
     */
    fun isTrackEnabled(id: String?): Boolean =
        items.firstOrNull { it.id == id }?.enabled
            ?: if (hasLoaded) true else savedEnabledIds?.contains(id) == true
}

internal enum class PhoneMapGpxLoadDiagnosticEvent(
    val value: String,
) {
    COMPLETED("gpx_load_completed"),
    STALE_RESULT_REJECTED("gpx_load_stale_result_rejected"),
    CANCELLED("gpx_load_cancelled"),
    FAILED("gpx_load_failed"),
}

internal data class PhoneMapGpxLoadCounts(
    val routeTracks: Int = 0,
    val folderTracks: Int = 0,
    val skippedSources: Int = 0,
    val points: Int = 0,
    /** Each skipped source as `kind<index>:<reason>`, without its name or path. */
    val skipped: List<String> = emptyList(),
    /** Sources taken from the previous load because neither they nor their file changed. */
    val reusedSources: Int = 0,
)

private data class PhoneMapGpxLoadResult(
    val items: List<PhoneMapGpxItem>,
    val counts: PhoneMapGpxLoadCounts,
)

/** Keeps the load line short when many files fail together. */
private const val MAX_LOGGED_SKIPS = 8

internal fun phoneMapGpxLoadDiagnosticLine(
    event: PhoneMapGpxLoadDiagnosticEvent,
    generation: Long,
    durationMillis: Long,
    counts: PhoneMapGpxLoadCounts,
    stale: Boolean? = null,
): String {
    val totalTracks = counts.routeTracks + counts.folderTracks
    val outcome =
        when (event) {
            PhoneMapGpxLoadDiagnosticEvent.FAILED -> "failed"
            PhoneMapGpxLoadDiagnosticEvent.CANCELLED -> "cancelled"
            PhoneMapGpxLoadDiagnosticEvent.STALE_RESULT_REJECTED -> "stale"
            PhoneMapGpxLoadDiagnosticEvent.COMPLETED ->
                when {
                    counts.skippedSources > 0 && totalTracks > 0 -> "partial"
                    counts.skippedSources > 0 -> "unavailable"
                    totalTracks == 0 -> "empty"
                    else -> "loaded"
                }
        }
    return buildString {
        append("event=${event.value} generation=$generation duration_ms=${durationMillis.coerceAtLeast(0L)} ")
        append("outcome=$outcome route_tracks=${counts.routeTracks} folder_tracks=${counts.folderTracks} ")
        append("skipped_sources=${counts.skippedSources} points=${counts.points}")
        if (counts.skipped.isNotEmpty()) {
            append(" skipped=${counts.skipped.take(MAX_LOGGED_SKIPS).joinToString(",")}")
        }
        if (counts.reusedSources > 0) append(" reused_sources=${counts.reusedSources}")
        stale?.let { append(" stale=$it") }
    }
}

/** Loads Route Library and direct SAF-folder GPXs into one independently visible map list. */
@Suppress("TooManyFunctions") // Loading, visibility and reset share the same GPX state.
internal class PhoneMapGpxViewModel(
    deps: PhoneMapGpxDependencies,
    /** The Library's Hike | Bike choices, now and after each change. */
    organizationChanges: Flow<PhoneLibraryOrganization> = emptyFlow(),
) : ViewModel() {
    private val routeMapBytes = deps.routeMapBytes
    private val openFolderFile = deps.openFolderFile
    private val folderRevision = deps.folderRevision
    private val contentCache = PhoneGpxContentCache(store = deps.parsedStore)
    private val sourceLoads = PhoneMapGpxSourceLoads()
    private val enabledPreferences = deps.enabledPreferences
    private val io = deps.io
    private var enabledState = enabledPreferences.load()
    private val _uiState = MutableStateFlow(PhoneMapGpxUiState(savedEnabledIds = enabledState.enabledIds))
    val uiState: StateFlow<PhoneMapGpxUiState> = _uiState.asStateFlow()
    private var routeSources: List<PhoneMapGpxSource> = emptyList()
    private var folderSources: List<PhoneGpxFolderFile> = emptyList()
    private var loadJob: Job? = null
    private var loadGeneration = 0L
    private var currentSelectionId: String? = null
    private var organization = PhoneLibraryOrganization()

    init {
        viewModelScope.launch {
            organizationChanges.collect { next ->
                organization = next
                _uiState.value = _uiState.value.run { copy(items = items.withRouteActivities()) }
            }
        }
    }

    /** Each track with the Hike | Bike its Library row shows. */
    private fun List<PhoneMapGpxItem>.withRouteActivities() = map { it.copy(activity = it.routeActivity(organization)) }

    val loadedSources: Pair<List<PhoneMapGpxSource>, List<PhoneGpxFolderFile>>?
        get() = if (_uiState.value.isLoading) null else routeSources to folderSources

    fun synchronize(
        nextRouteSources: List<PhoneMapGpxSource>,
        nextFolderSources: List<PhoneGpxFolderFile>,
        initiallyEnabledId: String?,
    ) {
        currentSelectionId = initiallyEnabledId
        if (nextRouteSources == routeSources && nextFolderSources == folderSources) return
        routeSources = nextRouteSources
        folderSources = nextFolderSources
        val generation = ++loadGeneration
        loadJob?.cancel()
        if (nextRouteSources.isEmpty() && nextFolderSources.isEmpty()) {
            _uiState.value = PhoneMapGpxUiState(hasLoaded = true, savedEnabledIds = enabledState.enabledIds)
            PhoneDebugCapture.log(
                TAG,
                phoneMapGpxLoadDiagnosticLine(
                    PhoneMapGpxLoadDiagnosticEvent.COMPLETED,
                    generation,
                    0L,
                    PhoneMapGpxLoadCounts(),
                ),
            )
            return
        }
        _uiState.value = _uiState.value.copy(isLoading = true)
        loadSources(generation, nextRouteSources, nextFolderSources, initiallyEnabledId)
    }

    private fun loadSources(
        generation: Long,
        routeSources: List<PhoneMapGpxSource>,
        folderSources: List<PhoneGpxFolderFile>,
        initiallyEnabledId: String?,
    ) {
        val startedAtNanos = System.nanoTime()
        PhoneDebugCapture.log(
            TAG,
            "event=gpx_load_started generation=$generation route_sources=${routeSources.size} " +
                "folder_sources=${folderSources.size}",
        )
        loadJob =
            viewModelScope.launch {
                runLoad(generation, routeSources, folderSources, initiallyEnabledId, startedAtNanos)
            }
    }

    private suspend fun runLoad(
        generation: Long,
        routeSources: List<PhoneMapGpxSource>,
        folderSources: List<PhoneGpxFolderFile>,
        initiallyEnabledId: String?,
        startedAtNanos: Long,
    ) {
        val loaded =
            runCatching { loadGpxItems(routeSources, folderSources) }
                .getOrElse { failure ->
                    if (failure is CancellationException) {
                        val durationMillis = (System.nanoTime() - startedAtNanos) / NANOS_PER_MILLISECOND
                        PhoneDebugCapture.log(
                            TAG,
                            phoneMapGpxLoadDiagnosticLine(
                                PhoneMapGpxLoadDiagnosticEvent.CANCELLED,
                                generation,
                                durationMillis,
                                PhoneMapGpxLoadCounts(),
                                stale = generation != loadGeneration,
                            ),
                        )
                        throw failure
                    }
                    // The tracks and saved visibility already on the map stay; the next refresh tries again.
                    recordLoadFailure(generation, startedAtNanos)
                    if (generation == loadGeneration) _uiState.value = _uiState.value.copy(isLoading = false)
                    return
                }
        val durationMillis = (System.nanoTime() - startedAtNanos) / NANOS_PER_MILLISECOND
        if (!isCurrentLoad(generation, routeSources, folderSources)) {
            recordLoad(
                generation,
                durationMillis,
                loaded.counts,
                PhoneMapGpxLoadDiagnosticEvent.STALE_RESULT_REJECTED,
            )
            return
        }
        val items =
            mergePhoneMapGpxItems(
                previous = _uiState.value.items,
                loaded = loaded.items,
                initiallyEnabledId = enabledState.newSelection(initiallyEnabledId),
                savedEnabledIds = enabledState.enabledIds,
            ).withRouteActivities()
        enabledState =
            enabledState
                .withItems(items, appliedSelectionId = initiallyEnabledId)
                .also(enabledPreferences::save)
        _uiState.value =
            PhoneMapGpxUiState(items = items, hasLoaded = true, savedEnabledIds = enabledState.enabledIds)
        recordLoad(generation, durationMillis, loaded.counts, PhoneMapGpxLoadDiagnosticEvent.COMPLETED)
    }

    private suspend fun loadGpxItems(
        routeSources: List<PhoneMapGpxSource>,
        folderSources: List<PhoneGpxFolderFile>,
    ): PhoneMapGpxLoadResult =
        withContext(io) {
            var routeCount = 0
            var folderCount = 0
            val skipped = mutableListOf<String>()
            // An unchanged source keeps its parsed track; only new, changed or unreadable ones are read again.
            val pass = sourceLoads.Pass()
            val items =
                buildList {
                    routeSources.forEachIndexed { index, source ->
                        // Stop a superseded load between files so it does not compete with its replacement.
                        ensureActive()
                        val load = pass.load(source, source.revision?.toString()) { routeLibraryGpxLoad(source) }
                        if (load.item == null) {
                            skipped += "route$index:${load.skipReason}"
                        } else {
                            routeCount += 1
                            add(load.item)
                        }
                    }
                    folderSources.forEachIndexed { index, source ->
                        ensureActive()
                        val load = pass.load(source, folderRevision(source)) { folderGpxItem(source) }
                        if (load.item == null) {
                            skipped += "folder$index:${load.skipReason}"
                        } else {
                            folderCount += 1
                            add(load.item)
                        }
                    }
                }
            pass.finish()
            PhoneMapGpxLoadResult(
                items = items,
                counts =
                    PhoneMapGpxLoadCounts(
                        routeTracks = routeCount,
                        folderTracks = folderCount,
                        skippedSources = skipped.size,
                        points = items.sumOf { item -> item.track.points.size },
                        skipped = skipped,
                        reusedSources = pass.reusedSources,
                    ),
            )
        }

    private fun isCurrentLoad(
        generation: Long,
        routeSources: List<PhoneMapGpxSource>,
        folderSources: List<PhoneGpxFolderFile>,
    ): Boolean =
        generation == loadGeneration &&
            this.routeSources == routeSources &&
            this.folderSources == folderSources

    private fun recordLoad(
        generation: Long,
        durationMillis: Long,
        counts: PhoneMapGpxLoadCounts,
        event: PhoneMapGpxLoadDiagnosticEvent,
    ) {
        PhoneDebugCapture.log(TAG, phoneMapGpxLoadDiagnosticLine(event, generation, durationMillis, counts))
    }

    private fun recordLoadFailure(
        generation: Long,
        startedAtNanos: Long,
    ) {
        PhoneDebugCapture.log(
            TAG,
            phoneMapGpxLoadDiagnosticLine(
                PhoneMapGpxLoadDiagnosticEvent.FAILED,
                generation,
                (System.nanoTime() - startedAtNanos) / NANOS_PER_MILLISECOND,
                PhoneMapGpxLoadCounts(),
            ) + " category=load_error",
        )
    }

    fun resetVisibility() {
        val wasLoading = _uiState.value.isLoading
        loadJob?.cancel()
        val generation = ++loadGeneration
        enabledState = enabledState.resetVisibility(currentSelectionId).also(enabledPreferences::save)
        _uiState.value =
            _uiState.value.copy(
                items = _uiState.value.items.map { it.copy(enabled = false) },
                savedEnabledIds = emptySet(),
            )
        if (wasLoading) loadSources(generation, routeSources, folderSources, currentSelectionId)
    }

    fun toggle(id: String) {
        val items = _uiState.value.items.toggleEnabled(id)
        if (_uiState.value.hasLoaded) {
            enabledState = enabledState.withItems(items).also(enabledPreferences::save)
        }
        _uiState.value = _uiState.value.copy(items = items, savedEnabledIds = enabledState.enabledIds)
    }

    /** Also works for a route just saved: its choice is kept until the list loads it. */
    fun setVisible(
        ids: Set<String>,
        visible: Boolean,
    ) {
        if (ids.isEmpty()) return
        PhonePerformanceTelemetry.markToggle(if (visible) "gpx_show" else "gpx_hide")
        enabledState = enabledState.withVisibility(ids, visible).also(enabledPreferences::save)
        _uiState.value =
            _uiState.value.copy(
                items = _uiState.value.items.map { if (it.id in ids) it.copy(enabled = visible) else it },
                savedEnabledIds = enabledState.enabledIds,
            )
    }

    private suspend fun routeLibraryGpxLoad(source: PhoneMapGpxSource): PhoneGpxFolderTrackLoad =
        phoneGpxTrackLoad(contentCache, readBytes = { routeMapBytes(source.id) }) { parsed ->
            PhoneMapGpxItem(
                id = source.id,
                displayName = phoneGpxDisplayNameFromFileName(source.displayName),
                track = PhoneMapGpxTrack(source.id, parsed.points),
                enabled = false,
                isRecording = source.isRecording,
                libraryKey = source.libraryKey,
                sortFacts = source.sortFacts,
            )
        }

    private fun folderGpxItem(source: PhoneGpxFolderFile): PhoneGpxFolderTrackLoad {
        val cache = contentCache
        return phoneGpxFolderTrackLoad(source, cache, openFolderFile)
    }

    companion object {
        private const val TAG = "PhoneMapGpx"
        private const val NANOS_PER_MILLISECOND = 1_000_000L

        val Factory =
            viewModelFactory {
                initializer {
                    val application = checkNotNull(this[APPLICATION_KEY])
                    PhoneMapGpxViewModel(
                        phoneMapGpxDependencies(application),
                        PhoneLibraryOrganizationStore(application).changes,
                    )
                }
            }
    }
}

/** What [PhoneMapGpxViewModel] reads outside itself; tests pass in-memory sources and a test dispatcher. */
internal class PhoneMapGpxDependencies(
    /** The map copy of a Route Library GPX, or null when the route is gone. */
    val routeMapBytes: suspend (routeId: String) -> ByteArray?,
    val openFolderFile: (PhoneGpxFolderFile) -> java.io.InputStream?,
    /** A folder file's modification time and size, or null when unknown, so it is read again on every load. */
    val folderRevision: (PhoneGpxFolderFile) -> String? = { null },
    val enabledPreferences: PhoneMapGpxEnabledPreferences,
    val io: CoroutineDispatcher = Dispatchers.IO,
    /** Parsed GPX files kept from earlier starts of the app. */
    val parsedStore: PhoneGpxParsedStore? = null,
)

internal fun phoneMapGpxDependencies(application: Application): PhoneMapGpxDependencies {
    val repository = RouteLibraryRepository(application)
    val folderSource = PhoneGpxFolderSource(application)
    return PhoneMapGpxDependencies(
        routeMapBytes = repository::routeMapBytes,
        openFolderFile = folderSource::openInputStream,
        folderRevision = { file -> phoneGpxFolderFileRevision(application, file) },
        enabledPreferences = PhoneMapGpxEnabledPreferences(application),
        parsedStore = PhoneGpxParsedStore.of(application),
    )
}

/** A malformed or unavailable folder document is omitted without interrupting other GPX sources. */
internal fun phoneGpxFolderTrackItem(
    source: PhoneGpxFolderFile,
    cache: PhoneGpxContentCache? = null,
    openInputStream: (PhoneGpxFolderFile) -> java.io.InputStream?,
): PhoneMapGpxItem? = phoneGpxFolderTrackLoad(source, cache, openInputStream).item

/** Why a GPX source was left off the map, for diagnostics that never name the user's file. */
internal enum class PhoneGpxSkipReason(
    val value: String,
) {
    UNAVAILABLE("unavailable"),
    READ_ERROR("read_error"),
    TOO_LARGE("too_large"),

    /** Valid GPX without a track or route of two points, such as a file of waypoints only. */
    NO_TRACK("no_track"),
    PARSE_ERROR("parse_error"),
}

/** A GPX on the map, or why it was skipped: a reason and the exception's class, never its message. */
internal data class PhoneGpxFolderTrackLoad(
    val item: PhoneMapGpxItem?,
    val skipReason: String? = null,
)

/** Like [phoneGpxFolderTrackItem], also saying why a file was skipped. */
internal fun phoneGpxFolderTrackLoad(
    source: PhoneGpxFolderFile,
    cache: PhoneGpxContentCache? = null,
    openInputStream: (PhoneGpxFolderFile) -> java.io.InputStream?,
): PhoneGpxFolderTrackLoad =
    phoneGpxTrackLoad(
        cache = cache,
        readBytes = { openInputStream(source)?.use(CompanionGpxRouteParser::readBoundedGpx) },
    ) { parsed ->
        PhoneMapGpxItem(
            id = source.id,
            displayName = phoneGpxDisplayNameFromFileName(source.displayName),
            track = PhoneMapGpxTrack(source.id, parsed.points),
            enabled = false,
            isEditable = source.isWritable,
            isRecording = parsed.activityStatistics != null,
            activityStatistics = parsed.activityStatistics,
            // Not as a recording here: a file of the user's own folder stays where it is in the Library.
            sortFacts =
                PhoneLibraryRouteSortFacts(
                    isRecording = false,
                    activityProfile = parsed.activityStatistics?.activityProfile,
                ),
        )
    }

/**
 * Loads one GPX for the map from the Library or a folder. A file that cannot be read or drawn gives a skip reason
 * instead of failing, so one bad file never keeps the others, or the app, from opening.
 */
private inline fun phoneGpxTrackLoad(
    cache: PhoneGpxContentCache?,
    readBytes: () -> ByteArray?,
    item: (ParsedCompanionRoute) -> PhoneMapGpxItem,
): PhoneGpxFolderTrackLoad {
    var bytesRead = false
    val result =
        runCatching {
            readBytes()?.let { bytes ->
                bytesRead = true
                // A GPX of waypoints only, or an empty file, is skipped without failing: it has nothing to draw.
                if (bytes.all { byte -> byte.toInt().toChar().isWhitespace() }) return@let null
                cache?.parseContents(bytes) ?: CompanionGpxRouteParser.parseContents(bytes.inputStream())
            }
        }
    val failure = result.exceptionOrNull()
    if (failure is CancellationException) throw failure
    val parsed = result.getOrNull()
    return when {
        failure != null ->
            PhoneGpxFolderTrackLoad(
                item = null,
                skipReason = "${phoneGpxSkipReason(failure, bytesRead).value}:${failure.javaClass.simpleName}",
            )
        !bytesRead -> PhoneGpxFolderTrackLoad(null, PhoneGpxSkipReason.UNAVAILABLE.value)
        parsed == null || !parsed.hasRoute() -> PhoneGpxFolderTrackLoad(null, PhoneGpxSkipReason.NO_TRACK.value)
        else -> PhoneGpxFolderTrackLoad(item(parsed))
    }
}

private fun phoneGpxSkipReason(
    failure: Throwable,
    bytesRead: Boolean,
): PhoneGpxSkipReason =
    when {
        failure is java.io.IOException || failure is SecurityException -> PhoneGpxSkipReason.READ_ERROR
        bytesRead -> PhoneGpxSkipReason.PARSE_ERROR
        // The size check runs while reading; a file without a track is no longer an exception.
        failure is IllegalArgumentException -> PhoneGpxSkipReason.TOO_LARGE
        // Nothing was read, such as when the Library index is damaged, so the file itself may be fine.
        else -> PhoneGpxSkipReason.READ_ERROR
    }
