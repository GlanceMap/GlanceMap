package com.glancemap.glancemapcompanionapp.map.gpx

import com.glancemap.glancemapcompanionapp.library.PhoneLibraryActivity
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryEntryOrganization
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryOrganization
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.testing.InMemorySharedPreferences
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

@OptIn(ExperimentalCoroutinesApi::class)
class PhoneMapGpxViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val preferences = InMemorySharedPreferences()
    private val routes = mutableMapOf("lake" to gpx(45.0))
    private val routeSource = PhoneMapGpxSource(id = "lake", displayName = "lake.gpx")
    private val folderFile =
        PhoneGpxFolderFile(id = "folder-1", displayName = "ridge.gpx", documentUri = "content://ridge")
    private val organization = MutableStateFlow(PhoneLibraryOrganization())
    private val routeFailures = mutableMapOf<String, Exception>()
    private val routeReads = mutableListOf<String>()
    private val folderReads = mutableListOf<String>()
    private val folderRevisions = mutableMapOf<String, String>()
    private val folderContents = mutableMapOf<String, ByteArray?>()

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

    @Test
    fun aReloadReadsOnlyTheSourcesThatChanged() {
        routes["pass"] = gpx(47.0)
        val lake = routeSource.copy(revision = 1L)
        val pass = PhoneMapGpxSource(id = "pass", displayName = "pass.gpx", revision = 1L)
        val ridge = folderFile
        val valley = PhoneGpxFolderFile(id = "folder-2", displayName = "valley.gpx", documentUri = "content://valley")
        folderRevisions[ridge.documentUri] = "100:10"
        folderRevisions[valley.documentUri] = "100:10"
        val viewModel = viewModel()
        viewModel.synchronize(listOf(lake, pass), listOf(ridge, valley), initiallyEnabledId = null)
        val before = viewModel.uiState.value.items
        routeReads.clear()
        folderReads.clear()

        // A trip edit rewrites one day file in place under the same id and moves it to the top of the Library.
        routes["pass"] = gpx(48.0)
        viewModel.synchronize(listOf(pass.copy(revision = 2L), lake), listOf(ridge, valley), initiallyEnabledId = null)

        assertEquals(listOf("pass"), routeReads)
        assertEquals(emptyList<String>(), folderReads)
        val after = viewModel.uiState.value.items
        assertEquals(listOf("pass", "lake", "folder-1", "folder-2"), after.map { it.id })
        assertEquals(
            48.0,
            after
                .first { it.id == "pass" }
                .track.points
                .first()
                .location.latitude,
            0.0,
        )
        assertTrue(after.first { it.id == "lake" }.track === before.first { it.id == "lake" }.track)

        // A changed folder file is read again; a removed one is forgotten and read again if it comes back.
        folderRevisions[ridge.documentUri] = "200:12"
        viewModel.synchronize(listOf(pass.copy(revision = 2L), lake), listOf(ridge), initiallyEnabledId = null)
        assertEquals(listOf(ridge.documentUri), folderReads)
        assertEquals(
            listOf("pass", "lake", "folder-1"),
            viewModel.uiState.value.items
                .map { it.id },
        )
        folderReads.clear()
        viewModel.synchronize(listOf(pass.copy(revision = 2L), lake), listOf(ridge, valley), initiallyEnabledId = null)
        assertEquals(listOf(valley.documentUri), folderReads)
    }

    @Test
    fun aSourceWithoutAKnownRevisionIsReadOnEveryLoad() {
        val viewModel = viewModel()
        viewModel.synchronize(listOf(routeSource), listOf(folderFile), initiallyEnabledId = null)
        routeReads.clear()
        folderReads.clear()

        viewModel.synchronize(emptyList(), listOf(folderFile), initiallyEnabledId = null)
        viewModel.synchronize(listOf(routeSource), listOf(folderFile), initiallyEnabledId = null)

        assertEquals(listOf("lake"), routeReads)
        assertEquals(listOf(folderFile.documentUri, folderFile.documentUri), folderReads)
    }

    @Test
    fun anUnreadableFolderFileIsRetriedButAFileWithoutATrackIsNot() {
        val broken = PhoneGpxFolderFile(id = "folder-3", displayName = "broken.gpx", documentUri = "content://broken")
        val waypoints =
            PhoneGpxFolderFile(id = "folder-4", displayName = "waypoints.gpx", documentUri = "content://waypoints")
        folderRevisions[broken.documentUri] = "100:10"
        folderRevisions[waypoints.documentUri] = "100:10"
        folderContents[broken.documentUri] = null
        folderContents[waypoints.documentUri] = "<gpx><wpt lat=\"45.0\" lon=\"6.0\"/></gpx>".toByteArray()
        val viewModel = viewModel()
        viewModel.synchronize(emptyList(), listOf(broken, waypoints), initiallyEnabledId = null)
        folderReads.clear()

        viewModel.synchronize(listOf(routeSource), listOf(broken, waypoints), initiallyEnabledId = null)

        assertEquals(listOf(broken.documentUri), folderReads)
    }

    @Test
    fun aDamagedLibraryRouteIsLeftOutAndTheOtherTracksLoad() {
        val damaged =
            mapOf(
                "empty" to ByteArray(0),
                "malformed" to "<gpx><trk><trkseg>".toByteArray(),
                "not-gpx" to ByteArray(64),
                "waypoints" to "<gpx><wpt lat=\"45.0\" lon=\"6.0\"/></gpx>".toByteArray(),
            )
        routes += damaged
        val sources = damaged.keys.map { id -> PhoneMapGpxSource(id = id, displayName = "$id.gpx", revision = 1L) }
        val viewModel = viewModel()

        viewModel.synchronize(sources + routeSource, listOf(folderFile), initiallyEnabledId = "empty")

        val state = viewModel.uiState.value
        assertEquals(listOf("lake", "folder-1"), state.items.map { it.id })
        assertTrue(state.hasLoaded)
        assertFalse(state.isLoading)
    }

    @Test
    fun aLibraryRouteThatIsTooLargeOrWhoseIndexCannotBeReadIsLeftOut() {
        val failures =
            mapOf(
                "too-large" to IllegalArgumentException("GPX file is too large (maximum 32 MiB)."),
                "bad-index" to com.google.gson.JsonSyntaxException("index"),
                "no-access" to java.io.IOException("index"),
            )
        routeFailures += failures
        val sources = failures.keys.map { id -> PhoneMapGpxSource(id = id, displayName = "$id.gpx", revision = 1L) }
        val viewModel = viewModel()

        viewModel.synchronize(sources + routeSource, listOf(folderFile), initiallyEnabledId = null)

        val state = viewModel.uiState.value
        assertEquals(listOf("lake", "folder-1"), state.items.map { it.id })
        assertTrue(state.hasLoaded)

        // The index can be read again: its routes are retried, while the oversized file waits for a change.
        routeFailures.clear()
        failures.keys.forEach { id -> routes[id] = gpx(47.0) }
        routeReads.clear()
        viewModel.synchronize(sources, listOf(folderFile), initiallyEnabledId = null)
        assertEquals(listOf("bad-index", "no-access"), routeReads)
    }

    @Test
    fun eachTrackCarriesItsLibraryActivityAndFollowsAChange() {
        val viewModel = viewModel()
        organization.value = organization.value.withActivity(routeSource.libraryKey, PhoneLibraryActivity.BIKE)
        viewModel.synchronize(listOf(routeSource), listOf(folderFile), initiallyEnabledId = null)
        val activities = {
            viewModel.uiState.value.items
                .map { it.activity }
        }
        assertEquals(listOf(PhoneActivityProfile.BIKE, PhoneActivityProfile.HIKE), activities())

        organization.value = organization.value.withActivity("gpx/folder-1", PhoneLibraryActivity.BIKE)
        assertEquals(listOf(PhoneActivityProfile.BIKE, PhoneActivityProfile.BIKE), activities())
        organization.value = PhoneLibraryOrganization()
        assertEquals(listOf(PhoneActivityProfile.HIKE, PhoneActivityProfile.HIKE), activities())
    }

    private fun PhoneLibraryOrganization.withActivity(
        key: String,
        activity: PhoneLibraryActivity,
    ) = copy(entries = entries + (key to PhoneLibraryEntryOrganization(activity = activity)))

    private fun viewModel() =
        PhoneMapGpxViewModel(
            PhoneMapGpxDependencies(
                routeMapBytes = { id ->
                    routeReads += id
                    routeFailures[id]?.let { throw it }
                    routes[id]
                },
                openFolderFile = { file ->
                    folderReads += file.documentUri
                    if (file.documentUri in folderContents) {
                        folderContents[file.documentUri]?.inputStream()
                    } else {
                        gpx(46.0).inputStream()
                    }
                },
                folderRevision = { file -> folderRevisions[file.documentUri] },
                enabledPreferences = PhoneMapGpxEnabledPreferences(preferences),
                io = dispatcher,
            ),
            organizationChanges = organization,
        )

    private fun gpx(latitude: Double): ByteArray =
        (
            "<gpx><trk><trkseg>" +
                "<trkpt lat=\"$latitude\" lon=\"6.0\"/><trkpt lat=\"${latitude + 0.01}\" lon=\"6.01\"/>" +
                "</trkseg></trk></gpx>"
        ).toByteArray()
}
