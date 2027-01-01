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
    private val waterGroup = PoiCategory(id = -100, name = "Water", parentId = null, depth = 0, hasChildren = true)
    private val springs = PoiCategory(id = 3, name = "Springs", parentId = -100, depth = 1, hasChildren = false)
    private val fountains = PoiCategory(id = 4, name = "Fountains", parentId = -100, depth = 1, hasChildren = false)
    private lateinit var repository: InMemoryPoiRepository
    private lateinit var viewModel: PoiViewModel
    private lateinit var alpsPath: String
    private lateinit var valleyPath: String
    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val alps = folder.newFile("alps.poi")
        alpsPath = alps.absolutePath
        val valley = folder.newFile("valley.poi")
        valleyPath = valley.absolutePath
        repository =
            InMemoryPoiRepository(
                listOf(
                    FakePoiFile(alps, mapOf(water to 12, huts to 3)),
                    FakePoiFile(valley, mapOf(waterGroup to 0, springs to 4, fountains to 6)),
                ),
            )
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

    private fun valley(): PoiFileUiState? = viewModel.poiFiles.value.firstOrNull { it.path == valleyPath }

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
    fun switchingOneFolderOfAGroupOnShowsOnlyThatFolder() =
        runTest {
            fun ticked() = checkNotNull(valley()).categories.filter { it.enabled }.map { it.id }
            awaitCondition { valley()?.totalPoiCount == 10 }
            viewModel.setAllCategories(valleyPath, enabled = false)
            awaitCondition { valley()?.enabledPoiCount == 0 }

            viewModel.setCategoryEnabled(valleyPath, springs.id, enabled = true)
            awaitCondition { valley()?.enabledPoiCount == 4 }
            assertEquals(listOf(waterGroup.id, springs.id), ticked())
            viewModel.loadCategoryCount(valleyPath, waterGroup.id)
            val key = PoiCategoryPreviewKey(valleyPath, waterGroup.id)
            awaitCondition { viewModel.categoryCounts.value[key]?.isLoaded == true }
            assertEquals(4, viewModel.categoryCounts.value[key]?.enabledPoiCount)
            assertEquals(10, viewModel.categoryCounts.value[key]?.totalPoiCount)

            viewModel.setCategoryEnabled(valleyPath, springs.id, enabled = false)
            awaitCondition { valley()?.enabledPoiCount == 0 }
            assertEquals(emptyList<Int>(), ticked())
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
