package com.glancemap.glancemapcompanionapp.map.gpx

import com.glancemap.glancemapcompanionapp.testing.InMemorySharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PhoneMapGpxViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val preferences = InMemorySharedPreferences()
    private val routes = mutableMapOf("lake" to gpx(45.0))
    private val routeSource = PhoneMapGpxSource(id = "lake", displayName = "lake.gpx")
    private val folderFile =
        PhoneGpxFolderFile(id = "folder-1", displayName = "ridge.gpx", documentUri = "content://ridge")

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun loadsLibraryAndFolderTracksAndShowsTheSelectedRoute() {
        val viewModel = viewModel()

        viewModel.synchronize(listOf(routeSource), listOf(folderFile), initiallyEnabledId = "lake")

        val state = viewModel.uiState.value
        assertTrue(state.hasLoaded)
        assertEquals(listOf("lake", "folder-1"), state.items.map { it.id })
        assertEquals(listOf(true, false), state.items.map { it.enabled })
        assertEquals(setOf("lake"), PhoneMapGpxEnabledPreferences(preferences).load().enabledIds)
    }

    @Test
    fun aRouteWhoseFileIsGoneIsLeftOut() {
        routes.clear()
        val viewModel = viewModel()

        viewModel.synchronize(listOf(routeSource), listOf(folderFile), initiallyEnabledId = null)

        assertEquals(
            listOf("folder-1"),
            viewModel.uiState.value.items
                .map { it.id },
        )
    }

    @Test
    fun aToggledTrackIsSavedAndResetHidesEveryTrack() {
        val viewModel = viewModel()
        viewModel.synchronize(listOf(routeSource), listOf(folderFile), initiallyEnabledId = "lake")

        viewModel.toggle("folder-1")

        assertEquals(setOf("lake", "folder-1"), PhoneMapGpxEnabledPreferences(preferences).load().enabledIds)
        viewModel.resetVisibility()
        assertFalse(
            viewModel.uiState.value.items
                .any { it.enabled },
        )
        assertEquals(emptySet<String>(), viewModel.uiState.value.savedEnabledIds)
    }

    private fun viewModel() =
        PhoneMapGpxViewModel(
            PhoneMapGpxDependencies(
                routeMapBytes = { id -> routes[id] },
                openFolderFile = { gpx(46.0).inputStream() },
                enabledPreferences = PhoneMapGpxEnabledPreferences(preferences),
                io = dispatcher,
            ),
        )

    private fun gpx(latitude: Double): ByteArray =
        (
            "<gpx><trk><trkseg>" +
                "<trkpt lat=\"$latitude\" lon=\"6.0\"/><trkpt lat=\"${latitude + 0.01}\" lon=\"6.01\"/>" +
                "</trkseg></trk></gpx>"
        ).toByteArray()
}
