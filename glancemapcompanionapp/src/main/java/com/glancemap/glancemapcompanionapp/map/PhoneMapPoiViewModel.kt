package com.glancemap.glancemapcompanionapp.map

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
        "failed_sources=${sourceCounts.failedSources.coerceAtLeast(0)}"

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

private data class PhoneMapPoiQueryFilter(
    val enabledSourceFileNames: Set<String>,
    val disabledCategoryIds: Map<String, Set<Int>>,
    val hiddenPoiIds: Map<String, Set<Long>>,
)

/** Owns cancellable, debounced phone POI viewport queries outside the MapLibre composable. */
@Suppress("TooManyFunctions") // One entry point per Library/map POI action, sharing the source state.
internal class PhoneMapPoiViewModel(
    application: Application,
) : AndroidViewModel(application) {
    private val repository = PhoneMapPoiRepository(application)
    private val sourceVisibility = PhoneMapPoiSourceVisibilityPreferences(application)
    private val userPoiStore = PhoneMapUserPoiStore(application)
    private val _uiState = MutableStateFlow(PhoneMapPoiUiState())
    val uiState: StateFlow<PhoneMapPoiUiState> = _uiState.asStateFlow()

    private var currentViewport: PhoneMapViewport? = null
    private var poiVisible = true
    private var requestId = 0L
    private var queryJob: Job? = null

    init {
        refreshSources()
    }

    fun onViewportChanged(viewport: PhoneMapViewport) {
        if (currentViewport == viewport) return
        currentViewport = viewport
        if (poiVisible) query(viewport)
    }

    fun setPoiVisible(visible: Boolean) {
        if (poiVisible == visible) return
        poiVisible = visible
        if (!visible) {
            queryJob?.cancel()
            _uiState.value = _uiState.value.copy(pois = emptyList())
        } else {
            currentViewport?.let(::query)
        }
    }

    fun refresh() {
        refreshSources()
    }

    fun setSourceVisible(
        fileName: String,
        visible: Boolean,
    ) {
        sourceVisibility.setEnabled(fileName, visible)
        _uiState.value =
            _uiState.value.copy(
                pois = emptyList(),
                sources =
                    _uiState.value.sources.map { source ->
                        if (source.fileName == fileName) source.copy(isEnabled = visible) else source
                    },
            )
        if (poiVisible) currentViewport?.let(::query)
    }

    /** Hides or shows categories of one POI file, including their sub-categories. */
    fun setCategoriesVisible(
        fileName: String,
        categoryIds: Set<Int>,
        visible: Boolean,
    ) {
        sourceVisibility.setCategoriesEnabled(fileName, categoryIds, visible)
        // Showing a category again also brings back the POIs hidden one by one inside it.
        val restored =
            if (visible) {
                _uiState.value.sources
                    .firstOrNull { it.fileName == fileName }
                    ?.hiddenPois
                    ?.filterValues { filed -> filed.any { it in categoryIds } }
                    ?.keys
                    .orEmpty()
            } else {
                emptySet()
            }
        if (restored.isNotEmpty()) sourceVisibility.setPoisEnabled(fileName, restored, true)
        _uiState.value =
            _uiState.value.copy(
                pois = emptyList(),
                sources =
                    _uiState.value.sources.map { source ->
                        if (source.fileName != fileName) {
                            source
                        } else if (visible) {
                            source.copy(
                                disabledCategoryIds = source.disabledCategoryIds - categoryIds,
                                hiddenPois = source.hiddenPois - restored,
                            )
                        } else {
                            source.copy(disabledCategoryIds = source.disabledCategoryIds + categoryIds)
                        }
                    },
            )
        if (poiVisible) currentViewport?.let(::query)
    }

    /** Hides or shows one POI on the map, leaving its category as it is. */
    suspend fun setSinglePoiVisible(
        poi: PhoneMapPoi,
        visible: Boolean,
    ) {
        val id = poi.storedId() ?: return
        val fileName = poi.sourceId
        val categories = if (visible) emptySet() else repository.poiCategoryIds(fileName, id)
        sourceVisibility.setPoisEnabled(fileName, setOf(id), visible)
        _uiState.value =
            _uiState.value.copy(
                pois = _uiState.value.pois.filterNot { !visible && it.id == poi.id },
                sources =
                    _uiState.value.sources.map { source ->
                        when {
                            source.fileName != fileName -> source
                            visible -> source.copy(hiddenPois = source.hiddenPois - id)
                            else -> source.copy(hiddenPois = source.hiddenPois + (id to categories))
                        }
                    },
            )
        if (visible && poiVisible) currentViewport?.let(::query)
    }

    suspend fun categoryPois(
        fileName: String,
        categoryIds: Set<Int>,
    ): List<PhoneMapPoi> = repository.categoryPois(fileName, categoryIds, MAXIMUM_CATEGORY_POIS)

    suspend fun renameUserPoi(
        poi: PhoneMapPoi,
        name: String,
    ) {
        val id = poi.storedId() ?: return
        withContext(Dispatchers.IO) { userPoiStore.rename(id, name) }
        refreshSourcesNow()
    }

    suspend fun deleteUserPoi(poi: PhoneMapPoi) {
        val id = poi.storedId() ?: return
        withContext(Dispatchers.IO) { userPoiStore.delete(id) }
        refreshSourcesNow()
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

    suspend fun deleteSource(fileName: String) {
        repository.deleteSource(fileName)
        sourceVisibility.remove(fileName)
        refreshSourcesNow()
    }

    private fun refreshSources() {
        viewModelScope.launch {
            refreshSourcesNow()
        }
    }

    private suspend fun refreshSourcesNow() {
        queryJob?.cancel()
        requestId += 1L
        _uiState.value =
            _uiState.value.copy(
                pois = emptyList(),
                sources =
                    repository.sources(
                        sourceVisibility.disabledFileNames(),
                        sourceVisibility.disabledCategoryIds(),
                        sourceVisibility.hiddenPoiIds(),
                    ),
            )
        if (poiVisible) currentViewport?.let(::query)
    }

    private fun query(viewport: PhoneMapViewport) {
        queryJob?.cancel()
        val expectedRequestId = ++requestId
        val enabledSourceFileNames = _uiState.value.sources.enabledFileNames()
        val disabledCategoryIds =
            _uiState.value.sources
                .filter { it.disabledCategoryIds.isNotEmpty() }
                .associate { it.fileName to it.disabledCategoryIds }
        val hiddenPoiIds =
            _uiState.value.sources
                .filter { it.hiddenPois.isNotEmpty() }
                .associate { it.fileName to it.hiddenPois.keys }
        if (enabledSourceFileNames.isEmpty()) {
            _uiState.value = _uiState.value.copy(pois = emptyList())
            return
        }
        queryJob =
            viewModelScope.launch {
                executeQuery(
                    viewport,
                    PhoneMapPoiQueryFilter(enabledSourceFileNames, disabledCategoryIds, hiddenPoiIds),
                    expectedRequestId,
                )
            }
    }

    private suspend fun executeQuery(
        viewport: PhoneMapViewport,
        filter: PhoneMapPoiQueryFilter,
        expectedRequestId: Long,
    ) {
        delay(QUERY_DEBOUNCE_MILLIS)
        val startedAtNanos = System.nanoTime()
        val queryResult =
            runCatching {
                repository.queryViewport(
                    viewport = viewport,
                    limit = MAXIMUM_POI_RESULTS,
                    enabledSourceFileNames = filter.enabledSourceFileNames,
                    disabledCategoryIds = filter.disabledCategoryIds,
                    hiddenPoiIds = filter.hiddenPoiIds,
                )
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
                    PhoneMapPoiQueryResult(),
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

    private companion object {
        private const val MAXIMUM_POI_RESULTS = 180
        private const val MAXIMUM_CATEGORY_POIS = 300
        private const val QUERY_DEBOUNCE_MILLIS = 200L
    }
}
