package com.glancemap.glancemapcompanionapp.map.gestures

import androidx.compose.runtime.mutableStateOf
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

    private class Fixture {
        val selectedPoi = mutableStateOf<PhoneMapPoi?>(null)
        val feature = mutableStateOf<PhoneOfflineMapFeature?>(null)
        val checkpoint = mutableStateOf<String?>("checkpoint")
        val pin = mutableStateOf<PhoneMapCoordinate?>(null)
        val idle = mutableStateOf<PhoneMapIdleTap?>(null)
        val job = mutableStateOf<Job?>(null)
        val state = PhoneMapInteractionState(PhoneMapInteractionSlots(selectedPoi, feature, checkpoint, pin, idle, job))
    }
}
