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
class MissionLibraryViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    /** Clears the models after each test, so none keeps following the mission plan. */
    private val viewModels = ViewModelStore()
    private val updater = FakeUpdater()
    private val alps = MissionAdventure("alps", "Alps")
    private val jura = MissionAdventure("jura", "Jura")
    private val day = MissionPlanDay(id = "d1", dayNumber = 1, routeId = "r1")

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
    }

    private fun model(): MissionLibraryViewModel {
        val factory =
            viewModelFactory {
                initializer { MissionLibraryViewModel(updater, dispatcher) }
            }
        return ViewModelProvider.create(viewModels, factory)[MissionLibraryViewModel::class]
    }

    private fun missions(vararg adventures: MissionAdventure): MissionPlanUiState {
        val loaded = MissionPlanUiState(isLoading = false, libraryDays = listOf(day))
        return loaded.copy(adventures = adventures.toList())
    }

    @Test
    fun aLoadingPlanIsNotSynced() =
        runTest(dispatcher) {
            val model = model()
            model.onMissionState(MissionPlanUiState(isLoading = true, adventures = listOf(alps)))
            advanceUntilIdle()

            assertTrue(updater.synced.isEmpty())
        }

    @Test
    fun loadedPlanIsSyncedAndItsMapChangesAndFoldersPublished() =
        runTest(dispatcher) {
            updater.syncChanges = MissionLibraryMapChanges(show = setOf("day1.gpx"), hide = setOf("full.gpx"))
            val model = model()
            model.onMissionState(missions(alps, jura))
            advanceUntilIdle()

            assertEquals(listOf(listOf("alps", "jura") to listOf("d1")), updater.synced)
            assertEquals(updater.syncChanges, model.mapChanges.first())
            assertEquals(updater.folders, model.folders.value)
        }

    @Test
    fun aDeletedMissionIsReleasedWithItsChosenChoiceOthersWithTheDefault() =
        runTest(dispatcher) {
            val model = model()
            model.onMissionState(missions(alps, jura, MissionAdventure("gr20", "GR20")))
            advanceUntilIdle()

            val keepFolders = MissionLibraryDeletion(routeFolder = true, poiFolder = true)
            model.chooseDeletion(setOf("alps"), keepFolders)
            model.onMissionState(missions())
            advanceUntilIdle()

            assertEquals(
                mapOf("alps" to keepFolders, "jura" to MissionLibraryDeletion(), "gr20" to MissionLibraryDeletion()),
                updater.released.single(),
            )
        }

    @Test
    fun theFirstPlanReleasesNothing() =
        runTest(dispatcher) {
            val model = model()
            model.onMissionState(missions(alps))
            advanceUntilIdle()

            assertTrue(updater.released.isEmpty())
        }

    private class FakeUpdater : MissionLibraryUpdater {
        val synced = mutableListOf<Pair<List<String>, List<String>>>()
        val released = mutableListOf<Map<String, MissionLibraryDeletion>>()
        var syncChanges = MissionLibraryMapChanges()
        val folders = mapOf("alps" to MissionLibraryFolders(routeFolderName = "Alps", routeFileCount = 1))

        override suspend fun sync(
            adventures: List<MissionAdventure>,
            days: List<MissionPlanDay>,
        ): MissionLibraryMapChanges {
            synced += adventures.map(MissionAdventure::id) to days.map(MissionPlanDay::id)
            return syncChanges
        }

        override suspend fun release(
            adventureIds: Set<String>,
            choices: Map<String, MissionLibraryDeletion>,
        ): MissionLibraryMapChanges {
            released += choices
            return MissionLibraryMapChanges()
        }

        override fun folders(): Map<String, MissionLibraryFolders> = folders
    }
}
