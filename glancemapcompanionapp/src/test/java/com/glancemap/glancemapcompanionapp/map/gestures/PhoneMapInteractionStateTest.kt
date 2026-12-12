package com.glancemap.glancemapcompanionapp.map.gestures

import androidx.compose.runtime.mutableStateOf
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeCheckpoint
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapFullscreenTapRestore
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneMapIdleTap
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapFeature
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapFeatureKind
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapFeatureQuery
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapFeatureType
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoi
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.poi.PoiType
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class PhoneMapInteractionStateTest {
    private val point = PhoneMapCoordinate(46.0, 6.0)
    private val query = PhoneOfflineMapFeatureQuery(File("fixture.map"), point, 15, 256, 20.0)
    private val feature =
        PhoneOfflineMapFeature(
            kind = PhoneOfflineMapFeatureKind.POINT,
            type = PhoneOfflineMapFeatureType.PEAK,
            name = "Summit",
            location = GeoPoint(46.0, 6.0),
            elevationMeters = 1_000,
        )

    @Test
    fun idleTapHidesTheToolbarAndRecordsWhetherItWasToggled() {
        val fixture = Fixture()
        val hidden = mutableStateOf(false)
        val ui = mutableStateOf(PhoneMapUiState().copy(toolLauncherExpanded = true))

        fixture.state.handleIdleTap(point, true, hidden, ui) { 123L }

        assertTrue(hidden.value)
        assertFalse(ui.value.toolLauncherExpanded)
        assertEquals(PhoneMapIdleTap(point, 123L, toggledToolbar = true), fixture.idle.value)
    }

    @Test
    fun idleTapPreservesToolbarWithoutToggleAndRestoresHiddenControlsWhenToggled() {
        val fixture = Fixture()
        val hidden = mutableStateOf(true)
        val ui = mutableStateOf(PhoneMapUiState().copy(toolLauncherExpanded = true))

        fixture.state.handleIdleTap(point, false, hidden, ui) { 123L }
        assertTrue(hidden.value)
        assertTrue(ui.value.toolLauncherExpanded)
        assertEquals(PhoneMapIdleTap(point, 123L, toggledToolbar = false), fixture.idle.value)

        fixture.state.handleIdleTap(point, true, hidden, ui) { 124L }
        assertFalse(hidden.value)
        assertTrue(ui.value.toolLauncherExpanded)
        assertEquals(PhoneMapIdleTap(point, 124L, toggledToolbar = true), fixture.idle.value)
    }

    @Test
    fun matchingFeatureOpensItsCardAndRestoresTheToolbar() =
        runTest {
            val fixture = Fixture()
            fixture.idle.value = PhoneMapIdleTap(point, 100L, toggledToolbar = true)
            var toolbarRestores = 0

            fixture.state.identifyFeature(
                scope = this,
                query = query,
                onRestoreToolbar = { toolbarRestores++ },
                nowMillis = { 101L },
                identify = { feature },
            )
            runCurrent()

            assertNull(fixture.idle.value)
            assertEquals(feature, fixture.feature.value)
            assertEquals(point, fixture.pin.value)
            assertEquals(1, toolbarRestores)
        }

    @Test
    fun laterPoiSelectionPreventsAnOlderFeatureResultFromOpening() =
        runTest {
            val fixture = Fixture()
            val pending = CompletableDeferred<PhoneOfflineMapFeature?>()
            fixture.idle.value = PhoneMapIdleTap(point, 100L, toggledToolbar = true)
            var toolbarRestores = 0
            fixture.state.identifyFeature(
                scope = this,
                query = query,
                onRestoreToolbar = { toolbarRestores++ },
                nowMillis = { 101L },
                identify = { pending.await() },
            )
            runCurrent()
            fixture.selectedPoi.value =
                PhoneMapPoi("poi", "source", GeoPoint(46.0, 6.0), PoiType.GENERIC, "POI", null)
            pending.complete(feature)
            runCurrent()

            assertNull(fixture.feature.value)
            assertNull(fixture.pin.value)
            assertEquals(0, toolbarRestores)
        }

    @Test
    fun aNewTapCancelsThePendingLookupAndKeepsTheSelectedPoi() =
        runTest {
            val fixture = Fixture()
            val pending = CompletableDeferred<PhoneOfflineMapFeature?>()
            val selected = PhoneMapPoi("poi", "source", GeoPoint(46.0, 6.0), PoiType.GENERIC, "POI", null)
            fixture.selectedPoi.value = selected
            fixture.idle.value = PhoneMapIdleTap(point, 100L, toggledToolbar = false)
            fixture.state.identifyFeature(this, query, {}, { 101L }) { pending.await() }
            runCurrent()
            val running = requireNotNull(fixture.job.value)

            fixture.state.clearForMapTap()
            runCurrent()

            assertTrue(running.isCancelled)
            assertEquals(selected, fixture.selectedPoi.value)
            assertNull(fixture.feature.value)
            assertNull(fixture.pin.value)
            assertNull(fixture.checkpoint.value)
        }

    @Test
    fun expiredFeatureTapDoesNotStartOrCancelALookup() =
        runTest {
            val fixture = Fixture()
            val previous = Job()
            fixture.job.value = previous
            fixture.idle.value = PhoneMapIdleTap(point, 100L, toggledToolbar = false)
            var lookupStarted = false

            fixture.state.identifyFeature(this, query, {}, { 2_000L }) {
                lookupStarted = true
                feature
            }
            runCurrent()

            assertNull(fixture.idle.value)
            assertFalse(lookupStarted)
            assertFalse(previous.isCancelled)
            previous.cancel()
        }

    @Test
    fun openAddressPopupIsOnlyClosedByTheNextTapAndTheTapAfterCanOpenItAgain() {
        val fixture = Fixture()
        fixture.feature.value = feature
        fixture.pin.value = point

        assertTrue(fixture.state.dismissFeatureForMapTap())
        assertNull(fixture.feature.value)
        assertNull(fixture.pin.value)
        assertNull(fixture.checkpoint.value)

        assertFalse(fixture.state.dismissFeatureForMapTap())
    }

    @Test
    fun inFullScreenATapWaitsBeforeRestoringTheControlsAndAPoiCardKeepsThemHidden() {
        val fixture = Fixture(withFullscreen = true)
        val hidden = mutableStateOf(true)
        val ui = mutableStateOf(PhoneMapUiState())

        fixture.state.handleIdleTap(point, true, hidden, ui) { 123L }

        assertTrue(hidden.value)
        assertEquals(PhoneMapIdleTap(point, 123L, toggledToolbar = false), fixture.idle.value)
        val tap = requireNotNull(fixture.restore.pendingTap)

        fixture.state.selectPoi(PhoneMapPoi("poi", "source", GeoPoint(46.0, 6.0), PoiType.GENERIC, "POI", null))
        fixture.restore.windowElapsed(tap)

        assertEquals(0, fixture.restores)
    }

    @Test
    fun inFullScreenAFeatureTapShowsOnlyThePopup() =
        runTest {
            val fixture = Fixture(withFullscreen = true)
            val hidden = mutableStateOf(true)
            fixture.state.handleIdleTap(point, true, hidden, mutableStateOf(PhoneMapUiState())) { 100L }
            val tap = requireNotNull(fixture.restore.pendingTap)
            var toolbarRestores = 0

            fixture.state.identifyFeature(this, query, { toolbarRestores++ }, { 101L }) { feature }
            fixture.restore.windowElapsed(tap)
            runCurrent()

            assertEquals(feature, fixture.feature.value)
            assertEquals(0, toolbarRestores)
            assertEquals(0, fixture.restores)
        }

    @Test
    fun inFullScreenAnEmptyOfflineTapRestoresTheControlsOnceTheLookupFindsNothing() =
        runTest {
            val fixture = Fixture(withFullscreen = true)
            val pending = CompletableDeferred<PhoneOfflineMapFeature?>()
            fixture.state.handleIdleTap(point, true, mutableStateOf(true), mutableStateOf(PhoneMapUiState())) { 100L }
            val tap = requireNotNull(fixture.restore.pendingTap)

            fixture.state.identifyFeature(this, query, {}, { 101L }) { pending.await() }
            runCurrent()
            fixture.restore.windowElapsed(tap)
            assertEquals(0, fixture.restores)

            pending.complete(null)
            runCurrent()

            assertNull(fixture.feature.value)
            assertEquals(1, fixture.restores)
        }

    @Test
    fun withControlsShownTheTapStillHidesThemAtOnce() {
        val fixture = Fixture(withFullscreen = true)
        val hidden = mutableStateOf(false)

        fixture.state.handleIdleTap(point, true, hidden, mutableStateOf(PhoneMapUiState())) { 123L }

        assertTrue(hidden.value)
        assertNull(fixture.restore.pendingTap)
    }

    @Test
    fun aPoiTappedWithItsCheckpointFlagJoinsTheCallout() {
        val fixture = Fixture()
        val poi = PhoneMapPoi("7", "views.poi", GeoPoint(46.1, 6.1), PoiType.VIEWPOINT, "Belvedere", null)

        fixture.state.showPoi(poi, listOf(checkpointAt(46.0, 6.0, placeId = "poi/views.poi/7")))

        assertNull(fixture.selectedPoi.value)
        assertEquals(poi, fixture.state.checkpointSelection.currentPoi)
    }

    @Test
    fun aPoiNextToTheOpenFlagJoinsItButAFarOneOpensItsOwnCard() {
        val near = PhoneMapPoi("1", "source", GeoPoint(46.0001, 6.0), PoiType.GENERIC, "Near", null)
        val far = PhoneMapPoi("2", "source", GeoPoint(46.01, 6.0), PoiType.GENERIC, "Far", null)
        val checkpoints = listOf(checkpointAt(46.0, 6.0, placeId = "elsewhere"))

        val nearFixture = Fixture()
        nearFixture.state.showPoi(near, checkpoints)
        assertEquals(near, nearFixture.state.checkpointSelection.currentPoi)

        val farFixture = Fixture()
        farFixture.state.showPoi(far, checkpoints)
        assertEquals(far, farFixture.selectedPoi.value)
        assertNull(farFixture.state.checkpointSelection.currentPoi)
    }

    @Test
    fun withNoFlagOpenAPoiOpensItsOwnCardAndAFoldedPoiLeavesWithItsFlag() {
        val fixture = Fixture()
        val poi = PhoneMapPoi("7", "views.poi", GeoPoint(46.0, 6.0), PoiType.VIEWPOINT, "Belvedere", null)
        val checkpoints = listOf(checkpointAt(46.0, 6.0, placeId = "poi/views.poi/7"))
        fixture.state.showPoi(poi, checkpoints)

        fixture.checkpoint.value = "another"
        assertNull(fixture.state.checkpointSelection.currentPoi)

        fixture.checkpoint.value = null
        fixture.state.showPoi(poi, checkpoints)
        assertEquals(poi, fixture.selectedPoi.value)
    }

    private fun checkpointAt(
        latitude: Double,
        longitude: Double,
        placeId: String,
    ) = PhoneHikeCheckpoint("checkpoint", placeId, "Checkpoint", latitude, longitude, segmentIndex = 0, fraction = 0.5)

    private class Fixture(
        withFullscreen: Boolean = false,
    ) {
        var restores = 0
        val restore = PhoneMapFullscreenTapRestore { restores++ }
        val selectedPoi = mutableStateOf<PhoneMapPoi?>(null)
        val feature = mutableStateOf<PhoneOfflineMapFeature?>(null)
        val checkpoint = mutableStateOf<String?>("checkpoint")
        val pin = mutableStateOf<PhoneMapCoordinate?>(null)
        val idle = mutableStateOf<PhoneMapIdleTap?>(null)
        val job = mutableStateOf<Job?>(null)
        val state =
            PhoneMapInteractionState(
                PhoneMapInteractionSlots(selectedPoi, feature, checkpoint, pin, idle, job),
                restore.takeIf { withFullscreen },
            )
    }
}
