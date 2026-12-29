package com.glancemap.glancemapcompanionapp.map.poi

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.diagnostics.PhonePerformanceTelemetry
import com.glancemap.glancemapcompanionapp.map.gpx.resetVisibility
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

internal data class PhoneMapPoiUiState(
    val pois: List<PhoneMapPoi> = emptyList(),
    val sources: List<PhoneMapPoiSource> = emptyList(),
)

internal enum class PhoneMapPoiQueryDiagnosticOutcome(
    val value: String,
) {
    COMPLETED("completed"),
    PARTIAL("partial"),
    STALE_RESULT_REJECTED("stale_result_rejected"),
    CANCELLED("cancelled"),
    FAILED("failed"),
}

internal fun phoneMapPoiQueryOutcome(
    result: PhoneMapPoiQueryResult,
    isCurrent: Boolean,
): PhoneMapPoiQueryDiagnosticOutcome =
    when {
        !isCurrent -> PhoneMapPoiQueryDiagnosticOutcome.STALE_RESULT_REJECTED
        result.failedSources == 0 -> PhoneMapPoiQueryDiagnosticOutcome.COMPLETED
        result.failedSources == result.queriedSources -> PhoneMapPoiQueryDiagnosticOutcome.FAILED
        else -> PhoneMapPoiQueryDiagnosticOutcome.PARTIAL
    }

internal fun phoneMapPoiQueryDiagnosticLine(
    outcome: PhoneMapPoiQueryDiagnosticOutcome,
    requestId: Long,
    resultCount: Int,
    durationMillis: Long,
    sourceCounts: PhoneMapPoiQueryResult = PhoneMapPoiQueryResult(),
): String =
    "event=poi_query_${outcome.value} request=$requestId results=${resultCount.coerceAtLeast(0)} " +
        "duration_ms=${durationMillis.coerceAtLeast(0L)} " +
        "queried_sources=${sourceCounts.queriedSources.coerceAtLeast(0)} " +
        "failed_sources=${sourceCounts.failedSources.coerceAtLeast(0)} far=${sourceCounts.far}"

private fun recordPhoneMapPoiQuery(
    outcome: PhoneMapPoiQueryDiagnosticOutcome,
    requestId: Long,
    result: PhoneMapPoiQueryResult,
    startedAtNanos: Long,
    category: String? = null,
) {
    val line =
        phoneMapPoiQueryDiagnosticLine(
            outcome,
            requestId,
            result.pois.size,
            (System.nanoTime() - startedAtNanos) / 1_000_000L,
            result,
        )
    PhoneDebugCapture.log("PhoneMapPoi", category?.let { "$line category=$it" } ?: line)
}

/**
 * Replaces, removes or adds the re-read source [fileName]. A new file, such as the first saved place, is
 * added in the same name order the repository lists sources in.
 */
internal fun List<PhoneMapPoiSource>.withSource(
    fileName: String,
    source: PhoneMapPoiSource?,
): List<PhoneMapPoiSource> =
    when {
        source == null -> filterNot { it.fileName == fileName }
        any { it.fileName == fileName } -> map { if (it.fileName == fileName) source else it }
        else -> (this + source).sortedBy { it.fileName.lowercase(Locale.ROOT) }
    }

/** Owns cancellable, debounced phone POI viewport queries outside the MapLibre composable. */
@Suppress("TooManyFunctions") // One entry point per Library/map POI action, sharing the source state.
internal class PhoneMapPoiViewModel(
    deps: PhoneMapPoiDependencies,
) : ViewModel() {
    private val repository = deps.files
    private val sourceVisibility = deps.sourceVisibility
    private val userPoiStore = deps.userPois
    private val io = deps.io
    private val _uiState = MutableStateFlow(PhoneMapPoiUiState())
    val uiState: StateFlow<PhoneMapPoiUiState> = _uiState.asStateFlow()

    private var currentViewport: PhoneMapViewport? = null
    private var poiVisible = true
    private var showFromFar = true
    private var requestId = 0L
    private var sourceRefreshGeneration = 0L
    private val viewportRefresher =
        PhoneMapPoiViewportRefresher(viewModelScope) { viewport ->
            requestId += 1L
            executeQuery(viewport, viewportFilter(), requestId)
        }

    init {
        viewModelScope.launch { deps.showFromFar.collect(::setShowFromFar) }
        refreshSources()
    }

    fun onViewportChanged(viewport: PhoneMapViewport) {
        if (currentViewport == viewport) return
        currentViewport = viewport
        if (poiVisible &&
            _uiState.value.sources
                .enabledFileNames()
                .isNotEmpty()
        ) {
            viewportRefresher.moveTo(viewport)
        }
    }

    fun setPoiVisible(visible: Boolean) {
        if (poiVisible == visible) return
        poiVisible = visible
        PhonePerformanceTelemetry.markToggle(if (visible) "poi_show" else "poi_hide")
        if (!visible) {
            viewportRefresher.cancel()
            _uiState.value = _uiState.value.copy(pois = emptyList())
        } else {
            currentViewport?.let(::query)
        }
    }

    /** POI settings' switch for huts, shelters and peaks on a zoomed-out map. */
    private fun setShowFromFar(show: Boolean) {
        if (showFromFar == show) return
        showFromFar = show
        if (poiVisible) currentViewport?.let(::query)
    }

    /**
     * Re-reads the POI files after they changed on disk. Given [changedFileName], only that file is re-read and
     * the other markers stay on screen, so a newly created place shows at once; otherwise every file is rescanned.
     */
    fun refresh(changedFileName: String? = null) {
        if (changedFileName == null) {
            refreshSources()
        } else {
            viewModelScope.launch { refreshSourceNow(changedFileName) }
        }
    }

    /**
     * Re-reads only [fileNames], one after the other, as a trip's Library sync writes or deletes its POI file;
     * re-reading every POI file took seconds after each trip change.
     */
    fun refreshFiles(fileNames: Set<String>) {
        if (fileNames.isEmpty()) return
        viewModelScope.launch { fileNames.forEach { refreshSourceNow(it) } }
    }

    /** The file's switch. Switching on a file with every folder off also shows its folders, or it would stay empty. */
    fun setSourceVisible(
        fileName: String,
        visible: Boolean,
    ) {
        sourceVisibility.setEnabled(fileName, visible)
        updateSource(fileName, clearPois = true) { source ->
            val foldersToShow =
                if (visible && source.hasEveryFolderOff) source.disabledCategoryIds else emptySet()
            if (foldersToShow.isNotEmpty()) sourceVisibility.setCategoriesEnabled(fileName, foldersToShow, true)
            source.copy(isEnabled = visible, disabledCategoryIds = source.disabledCategoryIds - foldersToShow)
        }
        if (poiVisible) currentViewport?.let(::query)
    }

    /** Hides or shows categories of one POI file, including their sub-categories; see [withCategoriesVisible]. */
    fun setCategoriesVisible(
        fileName: String,
        categoryIds: Set<Int>,
        visible: Boolean,
    ) {
        sourceVisibility.setCategoriesEnabled(fileName, categoryIds, visible)
        updateSource(fileName, clearPois = true) { source ->
            source.withCategoriesVisible(categoryIds, visible).also { changed ->
                val hiddenInside = source.hiddenPois.keys - changed.hiddenPois.keys
                val shownInside = source.shownPois.keys - changed.shownPois.keys
                if (hiddenInside.isNotEmpty()) sourceVisibility.setPoisEnabled(fileName, hiddenInside, true)
                if (shownInside.isNotEmpty()) sourceVisibility.setPoisShown(fileName, shownInside, false)
            }
        }
        if (poiVisible) currentViewport?.let(::query)
    }

    /**
     * Shows or hides one POI on the map, leaving its category as it is: inside a shown category it is
     * hidden on its own, inside a hidden one it is shown on its own. Showing one POI of a hidden file
     * turns the file on with all its categories off, so only that POI appears.
     */
    suspend fun setSinglePoiVisible(
        poi: PhoneMapPoi,
        visible: Boolean,
    ) {
        val id = poi.storedId() ?: return
        val fileName = poi.sourceId
        val source = _uiState.value.sources.firstOrNull { it.fileName == fileName } ?: return
        val categories = source.categories.listedIdsOf(repository.poiCategoryIds(fileName, id))
        val revealFile = visible && !source.isEnabled
        val disabled =
            if (revealFile) {
                source.categories.mapTo(mutableSetOf()) { it.id }.also {
                    sourceVisibility.setCategoriesEnabled(fileName, it, false)
                    sourceVisibility.setEnabled(fileName, true)
                }
            } else {
                source.disabledCategoryIds
            }
        val categoryShown = source.copy(disabledCategoryIds = disabled).showsAnyOf(categories)
        val hideOnItsOwn = !visible && categoryShown
        val showOnItsOwn = visible && !categoryShown
        sourceVisibility.setPoisEnabled(fileName, setOf(id), !hideOnItsOwn)
        sourceVisibility.setPoisShown(fileName, setOf(id), showOnItsOwn)
        updateSource(fileName, clearPois = false) {
            it.copy(
                isEnabled = it.isEnabled || revealFile,
                disabledCategoryIds = disabled,
                hiddenPois = if (hideOnItsOwn) it.hiddenPois + (id to categories) else it.hiddenPois - id,
                shownPois = if (showOnItsOwn) it.shownPois + (id to categories) else it.shownPois - id,
            )
        }
        if (!visible) _uiState.value = _uiState.value.copy(pois = _uiState.value.pois.filterNot { it.id == poi.id })
        if (visible && poiVisible) currentViewport?.let(::query)
    }

    private fun updateSource(
        fileName: String,
        clearPois: Boolean,
        update: (PhoneMapPoiSource) -> PhoneMapPoiSource,
    ) {
        val state = _uiState.value
        _uiState.value =
            state.copy(
                pois = if (clearPois) emptyList() else state.pois,
                sources = state.sources.map { if (it.fileName == fileName) update(it) else it },
            )
    }

    suspend fun categoryPois(
        fileName: String,
        categoryIds: Set<Int>,
    ): List<PhoneMapPoi> {
        val source = _uiState.value.sources.firstOrNull { it.fileName == fileName } ?: return emptyList()
        return repository
            .categoryPois(fileName, source.fileCategoryIds(categoryIds), MAXIMUM_CATEGORY_POIS)
            .map { poi -> poi.copy(categoryIds = source.categories.listedIdsOf(poi.categoryIds.orEmpty())) }
    }

    suspend fun renameUserPoi(
        poi: PhoneMapPoi,
        name: String,
    ) {
        val id = poi.storedId() ?: return
        withContext(io) { userPoiStore.rename(id, name) }
        refreshSourceNow(poi.sourceId)
    }

    /**
     * Takes a saved place off the map at once and deletes it in the view model's scope, so closing the
     * Library row does not cancel it. Only its own file is re-read afterwards; rescanning every region
     * file and clearing all markers made each delete feel slow. [onFailed] runs once the place is back.
     */
    fun deleteUserPoi(
        poi: PhoneMapPoi,
        onFailed: () -> Unit,
    ) {
        val id = poi.storedId() ?: return
        viewModelScope.launch {
            val startedAtNanos = System.nanoTime()
            val deleted =
                deletePoiOptimistically(
                    hide = {
                        val state = _uiState.value
                        _uiState.value = state.copy(pois = state.pois.filterNot { it.id == poi.id })
                    },
                    delete = { withContext(io) { userPoiStore.delete(id) } },
                    restore = { refreshSourcesNow() },
                )
            val storedAtNanos = System.nanoTime()
            if (deleted) refreshSourceNow(poi.sourceId) else onFailed()
            PhoneDebugCapture.log(
                "PhoneMapPoi",
                "event=user_poi_delete deleted=$deleted store_ms=${(storedAtNanos - startedAtNanos) / 1_000_000L} " +
                    "refresh_ms=${(System.nanoTime() - storedAtNanos) / 1_000_000L}",
            )
        }
    }

    suspend fun renameSource(
        fileName: String,
        newName: String,
    ): String {
        val renamedFileName = repository.renameSource(fileName, newName)
        sourceVisibility.rename(fileName, renamedFileName)
        refreshSourcesNow()
        return renamedFileName
    }

    /**
     * Deletes a POI file and takes only it out of the list and off the map. Re-reading every other POI file
     * afterwards, mostly their categories, made a Library folder delete take several seconds.
     */
    suspend fun deleteSource(fileName: String) {
        val startedAtNanos = System.nanoTime()
        repository.deleteSource(fileName)
        val deletedAtNanos = System.nanoTime()
        sourceVisibility.remove(fileName)
        val forgottenAtNanos = System.nanoTime()
        val state = _uiState.value
        _uiState.value = state.copy(pois = state.pois.filterNot { it.sourceId == fileName })
        refreshSourceNow(fileName)
        PhoneDebugCapture.log(
            "PhoneMapPoi",
            "event=source_delete_done delete_ms=${phoneMapPoiElapsedMs(startedAtNanos, deletedAtNanos)} " +
                "visibility_ms=${phoneMapPoiElapsedMs(deletedAtNanos, forgottenAtNanos)} " +
                "refresh_ms=${phoneMapPoiElapsedMs(forgottenAtNanos)}",
        )
    }

    private fun refreshSources() {
        viewModelScope.launch {
            refreshSourcesNow()
        }
    }

    /**
     * Hides every POI file but the user's own places and forgets the category and one-by-one choices. Only the
     * saved choices change, so no POI file is read: reading them all held a settings reset for seconds. A read
     * still running keeps its generation, as its list is still needed, and takes the new choices as it lands.
     */
    suspend fun resetVisibility() {
        val fileNames =
            phoneMapPoiFilesHiddenByReset(repository.sourceFileNames() + sourceVisibility.disabledFileNames())
        viewportRefresher.cancel()
        requestId += 1
        sourceVisibility.resetVisibility(fileNames)
        val state = _uiState.value
        _uiState.value = state.copy(pois = emptyList(), sources = state.sources.withSavedVisibility())
        if (poiVisible) currentViewport?.let(::query)
    }

    /** The choices saved now, which may have changed since these sources were read, such as by a settings reset. */
    private fun List<PhoneMapPoiSource>.withSavedVisibility(): List<PhoneMapPoiSource> {
        val disabledFileNames = sourceVisibility.disabledFileNames()
        val disabledCategoryIds = sourceVisibility.disabledCategoryIds()
        val hidden = sourceVisibility.hiddenPoiIds()
        val shown = sourceVisibility.shownPoiIds()
        return map { source ->
            source.copy(
                isEnabled = source.fileName !in disabledFileNames,
                disabledCategoryIds = disabledCategoryIds[source.fileName].orEmpty(),
                hiddenPois = source.hiddenPois.filterKeys { it in hidden[source.fileName].orEmpty() },
                shownPois = source.shownPois.filterKeys { it in shown[source.fileName].orEmpty() },
                farCategoryIds = phoneMapPoiFarCategoryIds(source.categories),
            )
        }
    }

    private suspend fun refreshSourcesNow() {
        val generation = ++sourceRefreshGeneration
        viewportRefresher.cancel()
        requestId += 1L
        val sources =
            repository.sources(
                sourceVisibility.disabledFileNames(),
                sourceVisibility.disabledCategoryIds(),
                PhoneMapPoiOneByOne(sourceVisibility.hiddenPoiIds(), sourceVisibility.shownPoiIds()),
            )
        if (generation != sourceRefreshGeneration) return
        sourceVisibility.carryOverToSharedFolders(sources)
        _uiState.value = _uiState.value.copy(pois = emptyList(), sources = sources.withSavedVisibility())
        if (poiVisible) currentViewport?.let(::query)
    }

    /** Re-reads one edited POI file and keeps the other sources and the markers on screen as they are. */
    private suspend fun refreshSourceNow(fileName: String) {
        val generation = ++sourceRefreshGeneration
        viewportRefresher.cancel()
        requestId += 1L
        val source =
            repository.source(
                fileName,
                sourceVisibility.disabledFileNames(),
                sourceVisibility.disabledCategoryIds(),
                PhoneMapPoiOneByOne(sourceVisibility.hiddenPoiIds(), sourceVisibility.shownPoiIds()),
            )
        if (generation != sourceRefreshGeneration) return
        sourceVisibility.carryOverToSharedFolders(listOfNotNull(source))
        val state = _uiState.value
        _uiState.value = state.copy(sources = state.sources.withSource(fileName, source).withSavedVisibility())
        if (poiVisible) currentViewport?.let(::query)
    }

    /** Reads the POIs of [viewport] again now, dropping any read of older choices. */
    private fun query(viewport: PhoneMapViewport) {
        if (_uiState.value.sources
                .enabledFileNames()
                .isEmpty()
        ) {
            viewportRefresher.cancel()
            _uiState.value = _uiState.value.copy(pois = emptyList())
        } else {
            viewportRefresher.restart(viewport)
        }
    }

    /** The choices a viewport query starts with; every change of them starts a new query. */
    private fun viewportFilter(): PhoneMapPoiViewportFilter {
        val sources = _uiState.value.sources
        return PhoneMapPoiViewportFilter(
            enabledSourceFileNames = sources.enabledFileNames(),
            disabledCategoryIds =
                sources.associate { it.fileName to it.hiddenFileCategoryIds }.filterValues { it.isNotEmpty() },
            oneByOne =
                PhoneMapPoiOneByOne(
                    hidden =
                        sources.filter { it.hiddenPois.isNotEmpty() }.associate { it.fileName to it.hiddenPois.keys },
                    shown =
                        sources.filter { it.shownPois.isNotEmpty() }.associate { it.fileName to it.shownPois.keys },
                ),
            farCategoryIds =
                sources
                    .filter { showFromFar }
                    .associate { it.fileName to it.fileCategoryIds(it.farCategoryIds) }
                    .filterValues { it.isNotEmpty() },
        )
    }

    private suspend fun executeQuery(
        viewport: PhoneMapViewport,
        filter: PhoneMapPoiViewportFilter,
        expectedRequestId: Long,
    ) {
        val startedAtNanos = System.nanoTime()
        val queryResult =
            runCatching {
                repository.queryViewport(viewport = viewport, limit = MAXIMUM_POI_RESULTS, filter = filter)
            }
        val result =
            queryResult.getOrElse { failure ->
                val stale = !poiVisible || expectedRequestId != requestId
                val outcome =
                    if (failure is CancellationException && stale) {
                        PhoneMapPoiQueryDiagnosticOutcome.STALE_RESULT_REJECTED
                    } else if (failure is CancellationException) {
                        PhoneMapPoiQueryDiagnosticOutcome.CANCELLED
                    } else {
                        PhoneMapPoiQueryDiagnosticOutcome.FAILED
                    }
                recordPhoneMapPoiQuery(
                    outcome,
                    expectedRequestId,
                    PhoneMapPoiQueryResult(far = phoneMapPoiZoomBand(viewport.zoom) == PhoneMapPoiZoomBand.FAR),
                    startedAtNanos,
                    category = if (outcome == PhoneMapPoiQueryDiagnosticOutcome.FAILED) "query_error" else null,
                )
                throw failure
            }
        val isCurrent = poiVisible && expectedRequestId == requestId
        if (isCurrent) _uiState.value = _uiState.value.copy(pois = result.pois)
        recordPhoneMapPoiQuery(
            phoneMapPoiQueryOutcome(result, isCurrent),
            expectedRequestId,
            result,
            startedAtNanos,
            category = "source_read_error".takeIf { result.failedSources > 0 },
        )
    }

    companion object {
        private const val MAXIMUM_POI_RESULTS = 180
        private const val MAXIMUM_CATEGORY_POIS = 300

        val Factory =
            viewModelFactory {
                initializer { PhoneMapPoiViewModel(phoneMapPoiDependencies(checkNotNull(this[APPLICATION_KEY]))) }
            }
    }
}

/** What [PhoneMapPoiViewModel] reads or changes outside itself; tests pass in-memory stand-ins. */
internal class PhoneMapPoiDependencies(
    val files: PhoneMapPoiFiles,
    val sourceVisibility: PhoneMapPoiSourceVisibilityPreferences,
    val userPois: PhoneMapUserPoiEdits,
    /** [PhoneMapPoiSettings.showFromFar] and its changes. */
    val showFromFar: Flow<Boolean>,
    val io: CoroutineDispatcher = Dispatchers.IO,
)

/** Renames and deletes in the file of places the user saved. */
internal class PhoneMapUserPoiEdits(
    val rename: (sourceId: Long, name: String) -> Unit,
    val delete: (sourceId: Long) -> Unit,
)

internal fun phoneMapPoiDependencies(application: Application): PhoneMapPoiDependencies {
    val userPoiStore = PhoneMapUserPoiStore(application)
    return PhoneMapPoiDependencies(
        files = PhoneMapPoiRepository(application),
        sourceVisibility = PhoneMapPoiSourceVisibilityPreferences(application),
        userPois = PhoneMapUserPoiEdits(rename = userPoiStore::rename, delete = userPoiStore::delete),
        showFromFar = PhoneMapPoiSettingsPreferences(application).showFromFar(),
    )
}
