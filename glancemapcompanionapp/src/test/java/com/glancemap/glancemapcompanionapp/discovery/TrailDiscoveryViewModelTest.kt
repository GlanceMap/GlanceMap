package com.glancemap.glancemapcompanionapp.discovery

import com.glancemap.glancemapcompanionapp.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
    private var libraryRouteIds = emptySet<String>()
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
    fun aTrailDeletedFromTheLibraryCanBeSavedAgain() {
        offlineRecords = listOf(OfflinePublishedTrail(trail, libraryRouteId = "route-1", downloadedAtMillis = 1L))
        libraryRouteIds = setOf("route-1")
        val viewModel = viewModel()
        assertEquals(setOf("wmt-42"), viewModel.saveState.value.savedTrailIds)

        libraryRouteIds = emptySet()
        viewModel.refreshOffline()
        assertEquals(emptySet<String>(), viewModel.saveState.value.savedTrailIds)
        viewModel.saveTrail(trail)

        assertEquals(listOf("wmt-42"), downloads.map { it.id })
    }

    @Test
    fun onlyATrailThatIsTooLongIsReportedSo() {
        fun openAfter(failure: IOException): OnlineTrailDetailState {
            val viewModel = viewModel(detailFailure = failure)
            viewModel.openTrail(trail)
            return runBlocking { viewModel.onlineDetail.first { !it.loading } }
        }

        assertTrue(openAfter(TrailDiscoveryException(TrailDiscoveryFailure.RESPONSE_TOO_LARGE)).tooLong)
        val timedOut = openAfter(TrailDiscoveryException(TrailDiscoveryFailure.TIMED_OUT))
        assertTrue(timedOut.failed)
        assertFalse(timedOut.tooLong)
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

    private fun failingDetails(failure: Exception) =
        object : PublishedTrailProvider {
            override val provider = TrailProvider.WAYMARKED_TRAILS

            override suspend fun discover(query: TrailDiscoveryQuery) = emptyList<PublishedTrail>()

            override suspend fun detail(trail: PublishedTrail): PublishedTrail = throw failure
        }

    private fun viewModel(
        downloadFailure: Exception? = null,
        detailFailure: Exception? = null,
    ) = TrailDiscoveryViewModel(
        TrailDiscoveryDependencies(
            sourceSettings =
                TrailDiscoverySourceSettings(
                    load = { storedSettings },
                    save = { next -> next.also { storedSettings = it } },
                ),
            repositoryFor = { settings ->
                builtFor += settings
                TrailDiscoveryRepository(listOfNotNull(detailFailure?.let(::failingDetails)))
            },
            offline =
                TrailDiscoveryOfflineLibrary(
                    load = { offlineFailure?.let { throw it } ?: offlineRecords },
                    libraryRouteIds = { libraryRouteIds },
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
