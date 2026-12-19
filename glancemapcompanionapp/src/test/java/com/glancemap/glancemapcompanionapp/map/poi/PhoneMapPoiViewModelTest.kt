package com.glancemap.glancemapcompanionapp.map.poi

import com.glancemap.glancemapcompanionapp.refuges.PoiSqliteCategory
import com.glancemap.glancemapcompanionapp.testing.InMemorySharedPreferences
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.poi.PoiType
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PhoneMapPoiViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val visibility = PhoneMapPoiSourceVisibilityPreferences(InMemorySharedPreferences())
    private val files = FakePoiFiles(listOf("alps.poi", "jura.poi"))
    private val viewport = PhoneMapViewport(45.0, 46.0, 6.0, 7.0, zoom = 14.0)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun startsWithTheSourcesAndTheirSavedVisibility() =
        runTest(dispatcher) {
            visibility.setEnabled("jura.poi", false)

            val viewModel = viewModel()
            advanceUntilIdle()

            assertEquals(setOf("jura.poi"), files.lastDisabled)
            assertEquals(
                listOf(true, false),
                viewModel.uiState.value.sources
                    .map { it.isEnabled },
            )
        }

    @Test
    fun hidingASourceIsSavedAndLaterQueriesSkipIt() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            advanceUntilIdle()

            viewModel.setSourceVisible("alps.poi", false)
            viewModel.onViewportChanged(viewport)
            advanceUntilIdle()

            assertEquals(setOf("alps.poi"), visibility.disabledFileNames())
            assertEquals(listOf(setOf("jura.poi")), files.queriedSources)
        }

    @Test
    fun aViewportQueryWaitsForTheDebounceAndRunsOnce() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            advanceUntilIdle()

            viewModel.onViewportChanged(viewport)
            viewModel.onViewportChanged(viewport.copy(zoom = 15.0))
            advanceUntilIdle()

            assertEquals(1, files.queriedSources.size)
            assertEquals(setOf("alps.poi", "jura.poi"), files.queriedSources.single())
        }

    @Test
    fun hidingPoisClearsTheMarkersWithoutQuerying() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            advanceUntilIdle()

            viewModel.setPoiVisible(false)
            viewModel.onViewportChanged(viewport)
            advanceUntilIdle()

            assertTrue(
                viewModel.uiState.value.pois
                    .isEmpty(),
            )
            assertTrue(files.queriedSources.isEmpty())
        }

    @Test
    fun aCreatedPlaceRereadsOnlyItsOwnFileAndKeepsTheSourceOrder() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            advanceUntilIdle()

            files.fileNames += PhoneMapUserPoiStore.USER_POI_FILE_NAME
            viewModel.refresh(PhoneMapUserPoiStore.USER_POI_FILE_NAME)
            advanceUntilIdle()

            assertEquals(1, files.sourcesReads)
            assertEquals(
                listOf("alps.poi", "jura.poi", PhoneMapUserPoiStore.USER_POI_FILE_NAME),
                viewModel.uiState.value.sources
                    .map { it.fileName },
            )
        }

    @Test
    fun aRereadSourceIsReplacedOrRemovedInPlace() {
        val alps = PhoneMapPoiSource("alps.poi", isReadable = true, isEnabled = true)
        val jura = PhoneMapPoiSource("jura.poi", isReadable = true, isEnabled = true)

        assertEquals(
            listOf(alps, jura.copy(isEnabled = false)),
            listOf(alps, jura).withSource("jura.poi", jura.copy(isEnabled = false)),
        )
        assertEquals(listOf(jura), listOf(alps, jura).withSource("alps.poi", null))
        assertEquals(listOf(alps, jura), listOf(jura).withSource("alps.poi", alps))
    }

    @Test
    fun deletingAFileDropsOnlyItAndDoesNotReReadTheOthers() =
        runTest(dispatcher) {
            visibility.setEnabled("jura.poi", false)
            val viewModel = viewModel()
            advanceUntilIdle()
            val readsBefore = files.sourcesReads

            viewModel.deleteSource("alps.poi")
            advanceUntilIdle()

            assertEquals(readsBefore, files.sourcesReads)
            assertEquals(
                listOf("jura.poi"),
                viewModel.uiState.value.sources
                    .map { it.fileName },
            )
            assertEquals(
                false,
                viewModel.uiState.value.sources
                    .single()
                    .isEnabled,
            )
        }

    @Test
    fun aTripPoiFileWriteReReadsOnlyThatFile() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            advanceUntilIdle()
            val readsBefore = files.sourcesReads

            files.fileNames += "trip.poi"
            viewModel.refreshFiles(setOf("trip.poi", "jura.poi"))
            advanceUntilIdle()

            assertEquals(readsBefore, files.sourcesReads)
            assertEquals(
                listOf("alps.poi", "jura.poi", "trip.poi"),
                viewModel.uiState.value.sources
                    .map { it.fileName },
            )
        }

    @Test
    fun aResetHidesEveryFileButMyPlacesWithoutReadingThem() =
        runTest(dispatcher) {
            val myPlaces = PhoneMapUserPoiStore.USER_POI_FILE_NAME
            files.fileNames += myPlaces
            visibility.setEnabled(myPlaces, false)
            visibility.setCategoriesEnabled("alps.poi", setOf(7), false)
            visibility.setPoisEnabled("alps.poi", setOf(20L), false)
            visibility.setPoisShown("alps.poi", setOf(21L), true)
            val viewModel = viewModel()
            viewModel.onViewportChanged(viewport)
            advanceUntilIdle()
            val before = viewModel.uiState.value.sources
            assertEquals(setOf(7), before.first().disabledCategoryIds)
            assertEquals(setOf(20L), before.first().hiddenPois.keys)
            assertEquals(setOf(21L), before.first().shownPois.keys)
            files.queriedSources.clear()

            viewModel.resetVisibility()
            advanceUntilIdle()

            assertEquals(1, files.sourcesReads)
            assertEquals(0, files.sourceReads)
            assertEquals(setOf("alps.poi", "jura.poi"), visibility.disabledFileNames())
            assertEquals(
                before.map {
                    it.copy(
                        isEnabled = it.fileName == myPlaces,
                        disabledCategoryIds = emptySet(),
                        hiddenPois = emptyMap(),
                        shownPois = emptyMap(),
                    )
                },
                viewModel.uiState.value.sources,
            )
            assertEquals(listOf(setOf(myPlaces)), files.queriedSources)
        }

    @Test
    fun aResetClearsTheHiddenFilesMarkersAtOnce() =
        runTest(dispatcher) {
            files.markers =
                listOf(
                    PhoneMapPoi(
                        id = "alps.poi#1",
                        sourceId = "alps.poi",
                        location = GeoPoint(45.5, 6.5),
                        type = PoiType.WATER,
                        label = null,
                        details = null,
                    ),
                )
            val viewModel = viewModel()
            viewModel.onViewportChanged(viewport)
            advanceUntilIdle()
            assertEquals(files.markers, viewModel.uiState.value.pois)

            viewModel.resetVisibility()

            assertEquals(emptyList<PhoneMapPoi>(), viewModel.uiState.value.pois)
        }

    @Test
    fun aResetDuringTheFirstReadDoesNotWaitAndTheReadTakesTheNewVisibility() =
        runTest(dispatcher) {
            visibility.setCategoriesEnabled("alps.poi", setOf(7), false)
            visibility.setPoisEnabled("alps.poi", setOf(20L), false)
            val read = CompletableDeferred<Unit>().also { files.sourcesGate = it }
            val viewModel = viewModel()
            runCurrent()

            // Returns while the read is still held; it would deadlock here if it waited for it.
            viewModel.resetVisibility()
            assertEquals(setOf("alps.poi", "jura.poi"), visibility.disabledFileNames())
            assertEquals(emptyList<PhoneMapPoiSource>(), viewModel.uiState.value.sources)

            read.complete(Unit)
            advanceUntilIdle()

            assertEquals(1, files.sourcesReads)
            assertEquals(
                listOf("alps.poi", "jura.poi").map { PhoneMapPoiSource(it, isReadable = true, isEnabled = false) },
                viewModel.uiState.value.sources,
            )
        }

    @Test
    fun hutAndSummitCategoriesAreFarByDefaultAndTheSwitchIsSavedAndQueried() =
        runTest(dispatcher) {
            files.categories =
                listOf(
                    PoiSqliteCategory(1, "Alpine Huts", null, 4),
                    PoiSqliteCategory(2, "Water", null, 9),
                    PoiSqliteCategory(3, "Peaks", null, 2),
                )
            val viewModel = viewModel()
            advanceUntilIdle()
            assertEquals(
                setOf(1, 3),
                viewModel.uiState.value.sources
                    .first()
                    .farCategoryIds,
            )

            viewModel.onViewportChanged(viewport.copy(zoom = 8.0))
            viewModel.farCategories.setCategoriesFar("alps.poi", setOf(2), true)
            viewModel.farCategories.setCategoriesFar("alps.poi", setOf(3), false)
            advanceUntilIdle()

            assertEquals(
                setOf(1, 2),
                viewModel.uiState.value.sources
                    .first()
                    .farCategoryIds,
            )
            assertEquals(
                mapOf("alps.poi" to setOf(1, 2), "jura.poi" to setOf(1, 3)),
                files.queriedFilters.last().farCategoryIds,
            )
            assertEquals(setOf(2), visibility.farCategories.choices().on["alps.poi"])
            assertEquals(setOf(3), visibility.farCategories.choices().off["alps.poi"])
        }

    @Test
    fun theQueryDiagnosticSaysWhetherItRanAtFarZoom() {
        val line =
            phoneMapPoiQueryDiagnosticLine(
                PhoneMapPoiQueryDiagnosticOutcome.COMPLETED,
                requestId = 4,
                resultCount = 12,
                durationMillis = 30,
                sourceCounts = PhoneMapPoiQueryResult(queriedSources = 3, far = true),
            )

        assertEquals(
            "event=poi_query_completed request=4 results=12 duration_ms=30 queried_sources=3 failed_sources=0 far=true",
            line,
        )
    }

    private fun viewModel() =
        PhoneMapPoiViewModel(
            PhoneMapPoiDependencies(
                files = files,
                sourceVisibility = visibility,
                userPois = PhoneMapUserPoiEdits(rename = { _, _ -> }, delete = {}),
                io = dispatcher,
            ),
        )

    private class FakePoiFiles(
        initialFileNames: List<String>,
    ) : PhoneMapPoiFiles {
        val fileNames = initialFileNames.toMutableList()
        var lastDisabled: Set<String>? = null
        var sourcesReads = 0
        var sourceReads = 0
        var sourcesGate: CompletableDeferred<Unit>? = null
        var markers = emptyList<PhoneMapPoi>()
        val queriedSources = mutableListOf<Set<String>?>()
        val queriedFilters = mutableListOf<PhoneMapPoiViewportFilter>()
        var categories = emptyList<PoiSqliteCategory>()

        override suspend fun queryViewport(
            viewport: PhoneMapViewport,
            limit: Int,
            filter: PhoneMapPoiViewportFilter,
        ): PhoneMapPoiQueryResult {
            queriedSources += filter.enabledSourceFileNames
            queriedFilters += filter
            return PhoneMapPoiQueryResult(markers, queriedSources = filter.enabledSourceFileNames.orEmpty().size)
        }

        override suspend fun sourceFileNames(): List<String> = fileNames.toList()

        override suspend fun sources(
            disabledSourceFileNames: Set<String>,
            disabledCategoryIds: Map<String, Set<Int>>,
            oneByOne: PhoneMapPoiOneByOne,
        ): List<PhoneMapPoiSource> {
            lastDisabled = disabledSourceFileNames
            sourcesReads += 1
            sourcesGate?.await()
            return fileNames.map { name ->
                PhoneMapPoiSource(
                    name,
                    isReadable = true,
                    isEnabled = name !in disabledSourceFileNames,
                    disabledCategoryIds = disabledCategoryIds[name].orEmpty(),
                    hiddenPois = oneByOne.hidden[name].orEmpty().associateWith { emptySet() },
                    shownPois = oneByOne.shown[name].orEmpty().associateWith { emptySet() },
                    categories = categories,
                )
            }
        }

        override suspend fun source(
            fileName: String,
            disabledSourceFileNames: Set<String>,
            disabledCategoryIds: Map<String, Set<Int>>,
            oneByOne: PhoneMapPoiOneByOne,
        ): PhoneMapPoiSource? {
            sourceReads += 1
            return fileName.takeIf { it in fileNames }?.let { name ->
                PhoneMapPoiSource(name, isReadable = true, isEnabled = name !in disabledSourceFileNames)
            }
        }

        override suspend fun poiCategoryIds(
            fileName: String,
            poiId: Long,
        ): Set<Int> = emptySet()

        override suspend fun categoryPois(
            fileName: String,
            categoryIds: Set<Int>,
            limit: Int,
        ): List<PhoneMapPoi> = emptyList()

        override suspend fun renameSource(
            fileName: String,
            newName: String,
        ): String = newName

        override suspend fun deleteSource(fileName: String) {
            fileNames -= fileName
        }
    }
}
