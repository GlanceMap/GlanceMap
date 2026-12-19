package com.glancemap.glancemapcompanionapp.map.offline.bundle

import com.glancemap.glancemapcompanionapp.map.PhoneMapDataRequest
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.trailcore.oam.OamDownloadCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class PhoneOfflineBundleViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val alps = PhoneInstalledBundle("alps", "Alps", "alps.map", "alps.poi", installedAtMillis = 1L)
    private val jura = PhoneInstalledBundle("jura", "Jura", "jura.map", "jura.poi", installedAtMillis = 2L)
    private val downloadState = MutableStateFlow<PhoneOfflineBundleDownloadState>(PhoneOfflineBundleDownloadState.Idle)
    private val downloads = FakeDownloads()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun startingResumesASavedDownloadAndListsTheCompleteBundles() {
        val viewModel = viewModel()

        val state = viewModel.uiState.value
        assertEquals(1, downloads.resumeIfNeededCalls)
        assertEquals(listOf("alps", "jura"), state.installedBundles.map { it.areaId })
        assertEquals(setOf("alps"), state.installedAreaIds)
        assertEquals(PhoneOfflineBundleStatus.PARTIAL, state.statusByAreaId.getValue("jura").status)
    }

    @Test
    fun mapDataIsNotStartedWithoutDataOrWhileAnotherDownloadIsSaved() {
        val viewModel = viewModel()
        val map = PhoneOfflineMap(File("alps.map"), contentRevision = "1")

        assertFalse(viewModel.startForMap(map, PhoneMapDataRequest(false, false), PhoneOfflineDemSource.DEFAULT))
        downloads.savedOperation = true
        assertFalse(viewModel.startForMap(map, PhoneMapDataRequest(true, false), PhoneOfflineDemSource.DEFAULT))
        assertTrue(downloads.started.isEmpty())
    }

    @Test
    fun aPausedDownloadShowsItsSavedSelection() {
        val viewModel = viewModel()
        val selection = PhoneOfflineBundleSelection(OamDownloadCatalog.areas.first())
        downloads.paused = selection

        downloadState.value =
            PhoneOfflineBundleDownloadState.Paused(
                selection.area.id,
                PhoneOfflineBundleProgress(PhoneOfflineBundlePhase.DOWNLOADING_MAP),
            )

        assertEquals(selection, viewModel.uiState.value.pausedSelection)
    }

    @Test
    fun anUpdateCheckSelectsBundlesThatNeedARefreshOrCouldNotBeChecked() {
        val viewModel =
            viewModel { bundle ->
                if (bundle.areaId == "jura") throw IOException("offline")
                PhoneOfflineBundleUpdateCheck(bundle, PhoneOfflineBundleUpdateStatus.UPDATE_AVAILABLE, 1)
            }

        viewModel.checkForUpdates()

        val state = viewModel.uiState.value
        assertFalse(state.isCheckingUpdates)
        assertEquals(
            listOf(PhoneOfflineBundleUpdateStatus.UPDATE_AVAILABLE, PhoneOfflineBundleUpdateStatus.UNKNOWN),
            state.updateChecks.map { it.status },
        )
        assertEquals(setOf("alps", "jura"), state.selectedRefreshAreaIds)
    }

    private fun viewModel(
        checkUpdates: suspend (PhoneInstalledBundle) -> PhoneOfflineBundleUpdateCheck = { bundle ->
            PhoneOfflineBundleUpdateCheck(bundle, PhoneOfflineBundleUpdateStatus.UP_TO_DATE, 1)
        },
    ) = PhoneOfflineBundleViewModel(
        PhoneOfflineBundleDependencies(
            installed =
                PhoneOfflineBundleInstalled(
                    list = { listOf(alps, jura) },
                    recoveries = { emptyList() },
                    health = { bundle ->
                        val status =
                            if (bundle == alps) PhoneOfflineBundleStatus.COMPLETE else PhoneOfflineBundleStatus.PARTIAL
                        PhoneOfflineBundleHealth(status)
                    },
                ),
            downloads = downloads,
            checkUpdates = checkUpdates,
            downloadState = downloadState,
            io = dispatcher,
        ),
    )

    private class FakeDownloads : PhoneOfflineBundleDownloads {
        var resumeIfNeededCalls = 0
        var savedOperation = false
        var paused: PhoneOfflineBundleSelection? = null
        val started = mutableListOf<List<PhoneOfflineBundleSelection>>()

        override fun start(selection: PhoneOfflineBundleSelection) {
            started += listOf(selection)
        }

        override fun start(
            selections: List<PhoneOfflineBundleSelection>,
            refreshForces: List<PhoneOfflineBundleRefreshForces>,
        ) {
            started += selections
        }

        override fun pausedSelection(): PhoneOfflineBundleSelection? = paused

        override fun updatePausedSelection(selection: PhoneOfflineBundleSelection): PhoneOfflineBundleSelection? = null

        override fun hasSavedOperation(): Boolean = savedOperation

        override fun pause() = Unit

        override fun stop() = Unit

        override fun cancel() = Unit

        override fun resume() = Unit

        override fun resumeIfNeeded() {
            resumeIfNeededCalls += 1
        }
    }
}
