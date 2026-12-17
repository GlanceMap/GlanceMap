package com.glancemap.glancemapcompanionapp.routes

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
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
class TripLibraryViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    /** Clears the models after each test, so none keeps following the trip plan. */
    private val viewModels = ViewModelStore()
    private val updater = FakeUpdater()
    private val alps = Trip("alps", "Alps")
    private val jura = Trip("jura", "Jura")
    private val day = TripPlanDay(id = "d1", dayNumber = 1, routeId = "r1")

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
    }

    private fun model(): TripLibraryViewModel {
        val factory =
            viewModelFactory {
                initializer { TripLibraryViewModel(updater, dispatcher) }
            }
        return ViewModelProvider.create(viewModels, factory)[TripLibraryViewModel::class]
    }

    private fun trips(vararg trips: Trip): TripPlanUiState {
        val loaded = TripPlanUiState(isLoading = false, libraryDays = listOf(day))
        return loaded.copy(trips = trips.toList())
    }

    @Test
    fun aLoadingPlanIsNotSynced() =
        runTest(dispatcher) {
            val model = model()
            model.onTripState(TripPlanUiState(isLoading = true, trips = listOf(alps)))
            advanceUntilIdle()

            assertTrue(updater.synced.isEmpty())
        }

    @Test
    fun loadedPlanIsSyncedAndItsMapChangesAndFoldersPublished() =
        runTest(dispatcher) {
            updater.syncChanges = TripLibraryMapChanges(show = setOf("day1.gpx"), hide = setOf("full.gpx"))
            val model = model()
            model.onTripState(trips(alps, jura))
            advanceUntilIdle()

            assertEquals(listOf(listOf("alps", "jura") to listOf("d1")), updater.synced)
            assertEquals(updater.syncChanges, model.mapChanges.first())
            assertEquals(updater.folders, model.folders.value)
        }

    @Test
    fun mapChangesCombineTheTripPoiFilesToReRead() {
        val first = TripLibraryMapChanges(poiFileNames = setOf("alps-nights.poi"))
        val second = TripLibraryMapChanges(routesChanged = true, poiFileNames = setOf("jura-nights.poi"))

        val both = first + second

        assertEquals(setOf("alps-nights.poi", "jura-nights.poi"), both.poiFileNames)
        assertTrue(both.routesChanged)
        assertTrue(TripLibraryMapChanges().poiFileNames.isEmpty())
    }

    @Test
    fun aDeletedTripIsReleasedWithItsChosenChoiceOthersWithTheDefault() =
        runTest(dispatcher) {
            val model = model()
            model.onTripState(trips(alps, jura, Trip("gr20", "GR20")))
            advanceUntilIdle()

            val keepFolders = TripLibraryDeletion(routeFolder = true, poiFolder = true)
            model.chooseDeletion(setOf("alps"), keepFolders)
            model.onTripState(trips())
            advanceUntilIdle()

            assertEquals(
                mapOf("alps" to keepFolders, "jura" to TripLibraryDeletion(), "gr20" to TripLibraryDeletion()),
                updater.released.single(),
            )
        }

    @Test
    fun theFirstPlanReleasesNothing() =
        runTest(dispatcher) {
            val model = model()
            model.onTripState(trips(alps))
            advanceUntilIdle()

            assertTrue(updater.released.isEmpty())
        }

    private class FakeUpdater : TripLibraryUpdater {
        val synced = mutableListOf<Pair<List<String>, List<String>>>()
        val released = mutableListOf<Map<String, TripLibraryDeletion>>()
        var syncChanges = TripLibraryMapChanges()
        val folders = mapOf("alps" to TripLibraryFolders(routeFolderName = "Alps", routeFileCount = 1))

        override suspend fun sync(
            trips: List<Trip>,
            days: List<TripPlanDay>,
        ): TripLibraryMapChanges {
            synced += trips.map(Trip::id) to days.map(TripPlanDay::id)
            return syncChanges
        }

        override suspend fun release(
            tripIds: Set<String>,
            choices: Map<String, TripLibraryDeletion>,
        ): TripLibraryMapChanges {
            released += choices
            return TripLibraryMapChanges()
        }

        override fun folders(): Map<String, TripLibraryFolders> = folders
    }
}
