package com.glancemap.glancemapcompanionapp.map.poi

import com.glancemap.glancemapcompanionapp.testing.InMemorySharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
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
        private val fileNames: List<String>,
    ) : PhoneMapPoiFiles {
        var lastDisabled: Set<String>? = null
        val queriedSources = mutableListOf<Set<String>?>()

        override suspend fun queryViewport(
            viewport: PhoneMapViewport,
            limit: Int,
            enabledSourceFileNames: Set<String>?,
            disabledCategoryIds: Map<String, Set<Int>>,
            oneByOne: PhoneMapPoiOneByOne,
        ): PhoneMapPoiQueryResult {
            queriedSources += enabledSourceFileNames
            return PhoneMapPoiQueryResult(queriedSources = enabledSourceFileNames.orEmpty().size)
        }

        override suspend fun sources(
            disabledSourceFileNames: Set<String>,
            disabledCategoryIds: Map<String, Set<Int>>,
            oneByOne: PhoneMapPoiOneByOne,
        ): List<PhoneMapPoiSource> {
            lastDisabled = disabledSourceFileNames
            return fileNames.map { name ->
                PhoneMapPoiSource(name, isReadable = true, isEnabled = name !in disabledSourceFileNames)
            }
        }

        override suspend fun source(
            fileName: String,
            disabledSourceFileNames: Set<String>,
            disabledCategoryIds: Map<String, Set<Int>>,
            oneByOne: PhoneMapPoiOneByOne,
        ): PhoneMapPoiSource? = sources(disabledSourceFileNames, disabledCategoryIds, oneByOne).firstOrNull()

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

        override suspend fun deleteSource(fileName: String) = Unit
    }
}
