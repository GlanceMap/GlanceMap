package com.glancemap.glancemapcompanionapp.library

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.testing.InMemorySharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class PhoneLibraryViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    /** Clears the models after each test, so none keeps following the app-wide flows. */
    private val viewModels = ViewModelStore()
    private val preferences = InMemorySharedPreferences()
    private val store = PhoneLibraryOrganizationStore(preferences) { "preset $it" }
    private val items = FakeItemSource()
    private val importResult = PhoneLibraryOfflineImportResult(added = 2, reused = 1, invalid = 0, hasError = false)
    private var importCalls = 0

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
    }

    private fun model(): PhoneLibraryViewModel {
        val factory = viewModelFactory { initializer { newModel() } }
        return ViewModelProvider.create(viewModels, factory)[PhoneLibraryViewModel::class]
    }

    private fun newModel() =
        PhoneLibraryViewModel(
            PhoneLibraryDependencies(
                organizationStore = store,
                items = items,
                importOfflineFiles = { _, _ ->
                    importCalls += 1
                    importResult
                },
                text = { id -> "$id" },
                importResultText = { added, reused, invalid -> "$added:$reused:$invalid" },
                io = dispatcher,
            ),
        )

    @Test
    fun createdFolderIsSavedAndShown() =
        runTest(dispatcher) {
            val model = model()
            advanceUntilIdle()
            assertTrue(model.uiState.value.organizationReady)

            model.createFolder(parentId = null, name = " Alps ", category = PhoneLibraryFilter.GPX)
            advanceUntilIdle()

            assertTrue(
                model.uiState.value.organization.folders
                    .any { it.name == "Alps" },
            )
            assertTrue(store.load().folders.any { it.name == "Alps" })
            assertNull(model.uiState.value.message)
        }

    @Test
    fun invalidFolderNameShowsTheFolderError() =
        runTest(dispatcher) {
            val model = model()
            advanceUntilIdle()

            model.createFolder(parentId = null, name = "  ", category = PhoneLibraryFilter.GPX)
            advanceUntilIdle()

            assertEquals("${R.string.library_folder_invalid}", model.uiState.value.message)
        }

    @Test
    fun damagedOrganizationShowsTheLoadErrorAndBlocksChanges() =
        runTest(dispatcher) {
            preferences.edit().putString("organization", "{not json").commit()
            val model = model()
            advanceUntilIdle()

            assertFalse(model.uiState.value.organizationReady)
            assertEquals("${R.string.library_organization_load_error}", model.uiState.value.message)

            model.createFolder(parentId = null, name = "Alps", category = PhoneLibraryFilter.GPX)
            advanceUntilIdle()
            assertEquals("{not json", preferences.getString("organization", null))
        }

    @Test
    fun refreshListsItemsAndSavesChecks() =
        runTest(dispatcher) {
            val model = model()
            model.refresh()
            advanceUntilIdle()

            assertEquals(emptyList<PhoneLibraryItem>(), model.uiState.value.items)
            assertFalse(model.uiState.value.isLoading)
            assertEquals(1, items.loads)
            assertEquals(1, items.saves)
        }

    @Test
    fun failedScanStillSavesChecksAndShowsTheLoadError() =
        runTest(dispatcher) {
            items.failure = IOException("unreadable")
            val model = model()
            model.refresh()
            advanceUntilIdle()

            assertEquals(1, items.saves)
            assertFalse(model.uiState.value.isLoading)
            assertEquals("${R.string.library_load_error}", model.uiState.value.message)
        }

    @Test
    fun importWithoutFilesDoesNothing() =
        runTest(dispatcher) {
            val model = model()
            var changed = 0
            model.importOfflineFiles(emptyList(), PhoneLibraryOfflineSection.ELEVATION) { changed += 1 }
            advanceUntilIdle()

            // Android's Uri cannot be built in JVM tests, so imports with files are left to device checks.
            assertEquals(0, importCalls)
            assertEquals(0, changed)
            assertFalse(model.uiState.value.isImporting)
        }

    private class FakeItemSource : PhoneLibraryItemSource {
        var failure: IOException? = null
        var loads = 0
        var saves = 0

        override suspend fun load(
            previousItems: () -> List<PhoneLibraryItem>,
            scan: Job?,
        ): List<PhoneLibraryItem> {
            loads += 1
            failure?.let { throw it }
            return previousItems()
        }

        override fun saveChecks() {
            saves += 1
        }
    }
}
