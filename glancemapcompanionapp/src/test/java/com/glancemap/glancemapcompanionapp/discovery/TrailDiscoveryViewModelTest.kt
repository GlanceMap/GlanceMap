package com.glancemap.glancemapcompanionapp.discovery

import com.glancemap.glancemapcompanionapp.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class TrailDiscoveryViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val source = TrailSource(TrailProvider.WAYMARKED_TRAILS, "42", "https://example.test/42", "OSM", "ODbL")
    private val trail = PublishedTrail(id = "wmt-42", title = "Ridge walk", sources = listOf(source))
    private var offlineRecords = emptyList<OfflinePublishedTrail>()
    private var offlineFailure: Exception? = null
    private val downloads = mutableListOf<PublishedTrail>()
    private val builtFor = mutableListOf<RouteSourceSettings>()
    private var storedSettings = RouteSourceSettings()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun offlineTrailsLoadAtStartAndCountAsSaved() {
        offlineRecords = listOf(OfflinePublishedTrail(trail, libraryRouteId = null, downloadedAtMillis = 1L))

        val viewModel = viewModel()

        assertEquals(
            listOf("wmt-42"),
            viewModel.offlineState.value.records
                .map { it.trail.id },
        )
        assertFalse(viewModel.offlineState.value.loading)
        assertEquals(setOf("wmt-42"), viewModel.saveState.value.savedTrailIds)
    }

    @Test
    fun aFailedOfflineReadShowsTheRetryMessage() {
        offlineFailure = IOException("disk")

        val state = viewModel().offlineState.value

        assertEquals("text:${R.string.discovery_offline_failed}", state.message)
        assertFalse(state.loading)
    }

    @Test
    fun savingATrailDownloadsItOnceAndKeepsTheRevisionWithoutGeometry() {
        val viewModel = viewModel()

        viewModel.saveTrail(trail)
        viewModel.saveTrail(trail)

        assertEquals(listOf("wmt-42"), downloads.map { it.id })
        assertEquals(setOf("wmt-42"), viewModel.saveState.value.savedTrailIds)
        assertEquals(0L, viewModel.saveState.value.revision)
        assertFalse(viewModel.saveState.value.saving)
    }

    @Test
    fun aFailedDownloadShowsItsMessage() {
        val viewModel = viewModel(downloadFailure = IOException("offline"))

        viewModel.saveTrail(trail)

        assertEquals("text:${R.string.discovery_download_failed}", viewModel.saveState.value.message)
        assertFalse(viewModel.saveState.value.saving)
    }

    @Test
    fun onlyAChangedOverpassUrlOrRegistryRebuildsTheSearch() {
        val viewModel = viewModel()

        val bothProviders = setOf(TrailProvider.WAYMARKED_TRAILS, TrailProvider.OPEN_STREET_MAP)
        viewModel.saveSettings(storedSettings.copy(enabled = bothProviders))
        viewModel.saveSettings(viewModel.settings.value.copy(overpassUrl = "https://overpass.example.test/api"))

        assertEquals(
            listOf("https://overpass-api.de/api/interpreter", "https://overpass.example.test/api"),
            builtFor.map { it.overpassUrl },
        )
    }

    private fun viewModel(downloadFailure: Exception? = null) =
        TrailDiscoveryViewModel(
            TrailDiscoveryDependencies(
                sourceSettings =
                    TrailDiscoverySourceSettings(
                        load = { storedSettings },
                        save = { next -> next.also { storedSettings = it } },
                    ),
                repositoryFor = { settings ->
                    builtFor += settings
                    TrailDiscoveryRepository(emptyList())
                },
                offline =
                    TrailDiscoveryOfflineLibrary(
                        load = { offlineFailure?.let { throw it } ?: offlineRecords },
                        routePoints = { null },
                        download = { saved ->
                            downloadFailure?.let { throw it }
                            downloads += saved
                            listOf(OfflinePublishedTrail(saved, libraryRouteId = null, downloadedAtMillis = 2L))
                        },
                    ),
                text = { id -> "text:$id" },
                io = dispatcher,
            ),
        )
}
