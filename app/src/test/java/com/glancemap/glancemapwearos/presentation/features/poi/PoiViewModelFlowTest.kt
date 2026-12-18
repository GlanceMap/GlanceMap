package com.glancemap.glancemapwearos.presentation.features.poi

import androidx.lifecycle.viewModelScope
import com.glancemap.glancemapwearos.data.repository.PoiCategory
import com.glancemap.glancemapwearos.data.repository.USER_POI_SOURCE_PATH
import com.glancemap.glancemapwearos.data.repository.UserPoiRepository
import com.glancemap.glancemapwearos.presentation.SyncManager
import com.glancemap.glancemapwearos.testing.FakePoiFile
import com.glancemap.glancemapwearos.testing.FakeSettingsRepository
import com.glancemap.glancemapwearos.testing.InMemoryPoiRepository
import com.glancemap.glancemapwearos.testing.TestAndroidContext
import com.glancemap.glancemapwearos.testing.TestIdResources
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Drives [PoiViewModel] over an in-memory POI repository: load, switch a file or category off, delete. */
class PoiViewModelFlowTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val water = PoiCategory(id = 1, name = "Water", parentId = null, depth = 0, hasChildren = false)
    private val huts = PoiCategory(id = 2, name = "Huts", parentId = null, depth = 0, hasChildren = false)
    private lateinit var repository: InMemoryPoiRepository
    private lateinit var viewModel: PoiViewModel
    private lateinit var alpsPath: String
    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val alps = folder.newFile("alps.poi")
        alpsPath = alps.absolutePath
        repository = InMemoryPoiRepository(listOf(FakePoiFile(alps, mapOf(water to 12, huts to 3))))
        val context = TestAndroidContext(folder.newFolder("watch"))
        viewModel =
            PoiViewModel(
                resources = TestIdResources(),
                poiRepository = repository,
                userPoiRepository = UserPoiRepository(context),
                settingsRepository =
                    FakeSettingsRepository(
                        mapOf("selectedMapPath" to null, "poiTapToCenterEnabled" to true),
                    ).repository,
                syncManager = SyncManager(syncScope),
            )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private suspend fun shutdown() {
        viewModel.viewModelScope.coroutineContext.job
            .cancelAndJoin()
        syncScope.cancel()
    }

    private fun alps(): PoiFileUiState? = viewModel.poiFiles.value.firstOrNull { it.path == alpsPath }

    private suspend fun awaitCondition(condition: () -> Boolean) =
        withContext(Dispatchers.Default) {
            withTimeout(5_000L) {
                while (!condition()) delay(10L)
            }
        }

    @Test
    fun loadsFilesWithCategoriesAndCounts() =
        runTest {
            awaitCondition { alps()?.totalPoiCount == 15 }
            val alps = checkNotNull(alps())
            assertTrue(alps.isEnabled)
            assertEquals(listOf("Huts", "Water"), alps.categories.map { it.name }.sorted())
            assertEquals(15, alps.enabledPoiCount)
            assertTrue(viewModel.poiFiles.value.any { it.path == USER_POI_SOURCE_PATH })
            shutdown()
        }

    @Test
    fun switchingAFileOffDisablesEveryCategoryAndIsSaved() =
        runTest {
            awaitCondition { alps()?.totalPoiCount == 15 }

            viewModel.setFileEnabled(alpsPath, enabled = false)
            awaitCondition { alps()?.isEnabled == false && alps()?.enabledPoiCount == 0 }
            assertTrue(checkNotNull(alps()).categories.none { it.enabled })
            assertFalse(repository.isFileEnabled(alpsPath))
            assertEquals(emptySet<Int>(), repository.getEnabledCategories(alpsPath, setOf(1, 2)))
            shutdown()
        }

    @Test
    fun switchingACategoryOffLowersTheEnabledCount() =
        runTest {
            awaitCondition { alps()?.totalPoiCount == 15 }

            viewModel.setCategoryEnabled(alpsPath, water.id, enabled = false)
            awaitCondition { alps()?.enabledPoiCount == 3 }
            assertEquals(setOf(huts.id), repository.getEnabledCategories(alpsPath, setOf(1, 2)))
            shutdown()
        }

    @Test
    fun deletingAFileRemovesItFromTheList() =
        runTest {
            awaitCondition { alps() != null }

            viewModel.deletePoiFile(alpsPath)
            awaitCondition { alps() == null }
            assertEquals(listOf(alpsPath), repository.deletedPaths)
            shutdown()
        }
}
