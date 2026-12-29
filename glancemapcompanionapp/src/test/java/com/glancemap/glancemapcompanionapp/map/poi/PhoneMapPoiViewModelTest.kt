package com.glancemap.glancemapcompanionapp.map.poi

import com.glancemap.glancemapcompanionapp.refuges.PoiSqliteCategory
import com.glancemap.glancemapcompanionapp.testing.InMemorySharedPreferences
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.poi.PoiSubfolder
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
    private val poiSettings = PhoneMapPoiSettingsPreferences(InMemorySharedPreferences())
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
    fun hutAndSummitCategoriesAreQueriedFromFarAwayUnlessSwitchedOffInSettings() =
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
            advanceUntilIdle()
            val farAway = mapOf("alps.poi" to setOf(1, 3), "jura.poi" to setOf(1, 3))
            assertEquals(farAway, files.queriedFilters.last().farCategoryIds)

            poiSettings.save(PhoneMapPoiSettings(showFromFar = false))
            advanceUntilIdle()
            assertEquals(emptyMap<String, Set<Int>>(), files.queriedFilters.last().farCategoryIds)

            poiSettings.save(PhoneMapPoiSettings())
            advanceUntilIdle()
            assertEquals(farAway, files.queriedFilters.last().farCategoryIds)
        }

    @Test
    fun theFirstQueryAlreadyFollowsASavedSwitch() =
        runTest(dispatcher) {
            files.categories = listOf(PoiSqliteCategory(1, "Alpine Huts", null, 4))
            poiSettings.save(PhoneMapPoiSettings(showFromFar = false))
            val viewModel = viewModel()
            viewModel.onViewportChanged(viewport.copy(zoom = 8.0))
            advanceUntilIdle()

            val farCategories = files.queriedFilters.map { it.farCategoryIds }.distinct()
            assertEquals(listOf(emptyMap<String, Set<Int>>()), farCategories)
        }

    @Test
    fun sharedFoldersAreQueriedAsTheFilesOwnCategoriesAndOldChoicesCarryOver() =
        runTest(dispatcher) {
            val file = OamPoiFixture.FILE
            val water = PoiSubfolder.DRINKING_WATER.id
            files.fileNames.clear()
            files.fileNames += file
            files.contents = OamPoiFixture.contents
            // Saved by a version that listed the file's own folders.
            visibility.setCategoriesEnabled(
                file,
                setOf(OamPoiFixture.CYCLING_WATER, OamPoiFixture.HIKING_WATER, OamPoiFixture.HIKING_SPRINGS),
                false,
            )
            val viewModel = viewModel()
            viewModel.onViewportChanged(viewport)
            advanceUntilIdle()

            assertEquals(mapOf(file to setOf(water)), visibility.disabledCategoryIds())
            assertEquals(
                setOf(water),
                viewModel.uiState.value.sources
                    .single()
                    .disabledCategoryIds,
            )
            val filter = files.queriedFilters.last()
            assertEquals(
                setOf(OamPoiFixture.CYCLING_WATER, OamPoiFixture.HIKING_WATER, OamPoiFixture.NOTES),
                filter.disabledCategoryIds[file],
            )
            assertEquals(setOf(OamPoiFixture.HIKING_HUTS, OamPoiFixture.CAMPING_HUTS), filter.farCategoryIds[file])
        }

    @Test
    fun aPlaceInTwoFoldersIsSwitchedAgainstBothOfThem() =
        runTest(dispatcher) {
            val file = OamPoiFixture.FILE
            val water = PoiSubfolder.DRINKING_WATER.id
            val springs = PoiSubfolder.SPRINGS.id
            files.fileNames.clear()
            files.fileNames += file
            files.contents = OamPoiFixture.contents
            files.poiFiledUnder = setOf(OamPoiFixture.HIKING_WATER, OamPoiFixture.HIKING_SPRINGS)
            val tap = PhoneMapPoi("$file#7", file, GeoPoint(45.5, 6.5), PoiType.WATER, null, null)
            val viewModel = viewModel()
            advanceUntilIdle()

            // Its other folder still shows it, so taking it off the map hides it on its own.
            viewModel.setCategoriesVisible(file, setOf(water), false)
            viewModel.setSinglePoiVisible(tap, false)
            assertEquals(mapOf(file to setOf(7L)), visibility.hiddenPoiIds())

            // Hiding a folder it is in does not bring it back; hiding the last one leaves nothing to remember.
            viewModel.setCategoriesVisible(file, setOf(water), false)
            assertEquals(mapOf(file to setOf(7L)), visibility.hiddenPoiIds())
            viewModel.setCategoriesVisible(file, setOf(springs), false)
            assertEquals(emptyMap<String, Set<Long>>(), visibility.hiddenPoiIds())

            viewModel.setSinglePoiVisible(tap, true)
            assertEquals(mapOf(file to setOf(7L)), visibility.shownPoiIds())
            val listed = viewModel.categoryPois(file, setOf(water)).single()
            assertEquals(setOf(water, springs), listed.categoryIds)
            assertEquals(setOf(OamPoiFixture.CYCLING_WATER, OamPoiFixture.HIKING_WATER), files.listedCategoryIds)
        }

    @Test
    fun aFileWithEveryFolderOffIsNotReadAndShowsThemAllWhenSwitchedOnAgain() =
        runTest(dispatcher) {
            files.fileNames.clear()
            files.fileNames += "alps.poi"
            files.categories =
                listOf(PoiSqliteCategory(1, "Huts", null, 5), PoiSqliteCategory(2, "Water", null, 7))
            val viewModel = viewModel()
            advanceUntilIdle()
            viewModel.onViewportChanged(viewport)
            advanceUntilIdle()

            viewModel.setCategoriesVisible("alps.poi", setOf(1), false)
            advanceUntilIdle()
            val queries = files.queriedFilters.size
            viewModel.setCategoriesVisible("alps.poi", setOf(2), false)
            advanceUntilIdle()
            assertEquals(queries, files.queriedFilters.size)

            // The choices are saved as they are, so the same holds after a restart.
            assertEquals(emptySet<String>(), visibility.disabledFileNames())
            assertEquals(mapOf("alps.poi" to setOf(1, 2)), visibility.disabledCategoryIds())

            viewModel.setSourceVisible("alps.poi", true)
            advanceUntilIdle()
            assertEquals(emptyMap<String, Set<Int>>(), visibility.disabledCategoryIds())
            assertEquals(setOf("alps.poi"), files.queriedSources.last())

            // A file with some folders on keeps that choice when it is switched off and on.
            viewModel.setCategoriesVisible("alps.poi", setOf(1), false)
            viewModel.setSourceVisible("alps.poi", false)
            viewModel.setSourceVisible("alps.poi", true)
            assertEquals(mapOf("alps.poi" to setOf(1)), visibility.disabledCategoryIds())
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
                showFromFar = poiSettings.showFromFar(),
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
        var contents: PhoneMapPoiFileContents? = null
        var poiFiledUnder = emptySet<Int>()
        var listedCategoryIds = emptySet<Int>()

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
                    categories = contents?.categories ?: categories,
                    places = contents?.places ?: categories.directPlaces(),
                    leftOutCategoryIds = contents?.leftOutCategoryIds.orEmpty(),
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
        ): Set<Int> = poiFiledUnder

        override suspend fun categoryPois(
            fileName: String,
            categoryIds: Set<Int>,
            limit: Int,
        ): List<PhoneMapPoi> {
            listedCategoryIds = categoryIds
            val place = PhoneMapPoi("$fileName#7", fileName, GeoPoint(45.5, 6.5), PoiType.WATER, null, null)
            return listOf(place.copy(categoryIds = poiFiledUnder))
        }

        override suspend fun renameSource(
            fileName: String,
            newName: String,
        ): String = newName

        override suspend fun deleteSource(fileName: String) {
            fileNames -= fileName
        }
    }
}
