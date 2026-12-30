package com.glancemap.glancemapcompanionapp.library

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.glancemap.glancemapcompanionapp.testing.InMemorySharedPreferences
import com.glancemap.glancemapcompanionapp.transfer.WatchActivitySyncClient
import com.glancemap.glancemapcompanionapp.transfer.WatchActivityWatch
import com.glancemap.glancemapcompanionapp.transfer.WatchHeldGpx
import com.glancemap.shared.transfer.WatchActivityEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PhoneWatchActivitySyncViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    /** Clears the models after each test, so none keeps following the app-wide flows. */
    private val viewModels = ViewModelStore()
    private val preferences = InMemorySharedPreferences()
    private val held = WatchHeldGpx(InMemorySharedPreferences()) { now }
    private val old = entry("aa", recordedAt = 100L)
    private val recent = entry("bb", recordedAt = 300L)
    private var listResult: WatchActivitySyncClient.ListResult =
        WatchActivitySyncClient.ListResult.Success(listOf(WatchActivityWatch("w1", "Watch", listOf(old, recent))))
    private val autoImportFlags = mutableListOf<Boolean>()
    private val sendRequests = mutableListOf<Pair<String, List<String>>>()
    private var now = 42L

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        // Automatic import was turned on at 200: only recordings made after that are taken.
        preferences.edit().putLong("auto_since", 200L).commit()
    }

    @After
    fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
    }

    private fun entry(
        sha: String,
        recordedAt: Long,
    ) = WatchActivityEntry(
        fileName = "Recording-$sha.gpx",
        title = null,
        recordedAtEpochMillis = recordedAt,
        distanceMeters = 1_000.0,
        durationSeconds = 600.0,
        sizeBytes = 10L,
        sha256 = sha,
    )

    @Test
    fun openingTheLibraryAgainWithNoWatchWaitsBeforeAskingAgainButRefreshDoesNot() =
        runTest(dispatcher) {
            listResult = WatchActivitySyncClient.ListResult.NoWatch
            val model = model()

            model.refreshOnOpen()
            advanceUntilIdle()
            now += 4_000L
            model.refreshOnOpen()
            advanceUntilIdle()
            assertEquals(1, autoImportFlags.size)
            assertEquals(WatchActivityListStatus.NO_WATCH, model.uiState.value.status)

            model.refresh()
            advanceUntilIdle()
            assertEquals(2, autoImportFlags.size)

            // The watch connects: once the wait is over, opening the Library lists and imports again.
            listResult =
                WatchActivitySyncClient.ListResult.Success(listOf(WatchActivityWatch("w1", "Watch", listOf(recent))))
            now += PhoneWatchActivitySyncViewModel.NO_WATCH_RETRY_MS
            model.refreshOnOpen()
            advanceUntilIdle()
            assertEquals(3, autoImportFlags.size)
            assertEquals(WatchActivityListStatus.READY, model.uiState.value.status)
            model.refreshOnOpen()
            advanceUntilIdle()
            assertEquals(4, autoImportFlags.size)
        }

    @Test
    fun aWatchThatDidNotAnswerIsNotAskedAgainOnEveryLibraryVisitButRefreshAndTheSheetStillAsk() =
        runTest(dispatcher) {
            listResult = WatchActivitySyncClient.ListResult.Failed
            val model = model()

            model.refreshOnOpen()
            advanceUntilIdle()
            assertEquals(WatchActivityListStatus.FAILED, model.uiState.value.status)
            // Past the no-watch wait, still within the no-reply wait.
            now += PhoneWatchActivitySyncViewModel.NO_WATCH_RETRY_MS
            model.refreshOnOpen()
            advanceUntilIdle()
            assertEquals(1, autoImportFlags.size)

            model.refresh()
            advanceUntilIdle()
            model.openSheet()
            advanceUntilIdle()
            assertEquals(3, autoImportFlags.size)

            // The watch answers again: once the wait is over, opening the Library lists, then lists every visit.
            listResult =
                WatchActivitySyncClient.ListResult.Success(listOf(WatchActivityWatch("w1", "Watch", listOf(recent))))
            now += PhoneWatchActivitySyncViewModel.NO_REPLY_RETRY_MS
            model.refreshOnOpen()
            advanceUntilIdle()
            assertEquals(4, autoImportFlags.size)
            assertEquals(WatchActivityListStatus.READY, model.uiState.value.status)
            model.refreshOnOpen()
            advanceUntilIdle()
            assertEquals(5, autoImportFlags.size)
        }

    private fun model(): PhoneWatchActivitySyncViewModel {
        val factory = viewModelFactory { initializer { newModel() } }
        return ViewModelProvider.create(viewModels, factory)[PhoneWatchActivitySyncViewModel::class]
    }

    private fun newModel() =
        PhoneWatchActivitySyncViewModel(
            PhoneWatchActivitySyncDependencies(
                list = { autoImport ->
                    autoImportFlags += autoImport
                    listResult
                },
                requestSend = { watchId, fileNames ->
                    sendRequests += watchId to fileNames
                    true
                },
                preferences = WatchActivityImportPreferences(preferences),
                held = held,
                currentTimeMillis = { now },
            ),
        )

    @Test
    fun refreshListsWatchesAndImportsOnlyRecordingsMadeAfterAutoImportStarted() =
        runTest(dispatcher) {
            val model = model()
            model.setPhoneRoutes(emptySet(), loaded = true)
            model.refresh()
            runCurrent()

            val state = model.uiState.value
            assertEquals(WatchActivityListStatus.READY, state.status)
            assertEquals(42L, state.listedAtMillis)
            assertEquals(listOf(true), autoImportFlags)
            assertEquals(listOf("w1" to listOf("Recording-bb.gpx")), sendRequests)
            assertEquals(setOf("bb"), state.requested)
        }

    @Test
    fun requestedRecordingThatNeverArrivesFailsAfterTheTimeout() =
        runTest(dispatcher) {
            val model = model()
            model.import("w1", listOf(old))
            advanceTimeBy(119_000L)
            runCurrent()
            assertEquals(setOf("aa"), model.uiState.value.requested)

            advanceUntilIdle()
            assertEquals(emptySet<String>(), model.uiState.value.requested)
            assertEquals(setOf("aa"), model.uiState.value.failed)
        }

    @Test
    fun recordingThatArrivesInTimeShowsAsAdded() =
        runTest(dispatcher) {
            val model = model()
            model.import("w1", listOf(old))
            runCurrent()
            model.setPhoneRoutes(setOf("aa"), loaded = true)
            advanceUntilIdle()

            val rows = watchActivityRows(listOf(old), setOf("aa"), model.uiState.value.requested, emptySet())
            assertEquals(listOf(WatchActivityRowStatus.ADDED), rows.map(WatchActivityRow::status))
            assertEquals(emptySet<String>(), model.uiState.value.failed)
        }

    @Test
    fun aRecordingTheWatchSendsByItselfIsKnownToBeOnTheWatchAndEndsTheWait() =
        runTest(dispatcher) {
            listResult = WatchActivitySyncClient.ListResult.Failed
            val model = model()
            model.refreshOnOpen()
            advanceUntilIdle()
            assertEquals(emptySet<String>(), model.uiState.value.watchShas)

            held.received("w1", "CC")
            advanceUntilIdle()
            assertEquals(setOf("cc"), model.uiState.value.watchShas)

            // The watch was just heard from, so opening the Library asks it without the no-reply wait.
            model.refreshOnOpen()
            advanceUntilIdle()
            assertEquals(2, autoImportFlags.size)
            assertEquals(setOf("cc"), model.uiState.value.watchShas)
        }

    @Test
    fun whatTheWatchHoldsIsRememberedUntilItListsAgain() =
        runTest(dispatcher) {
            model().refresh()
            advanceUntilIdle()
            // The app closes and opens again while the watch is away.
            viewModels.clear()
            listResult = WatchActivitySyncClient.ListResult.NoWatch
            val model = model()
            model.refresh()
            advanceUntilIdle()
            assertEquals(setOf("aa", "bb"), model.uiState.value.watchShas)

            // One was deleted on the watch.
            listResult =
                WatchActivitySyncClient.ListResult.Success(listOf(WatchActivityWatch("w1", "Watch", listOf(recent))))
            model.refresh()
            advanceUntilIdle()
            assertEquals(setOf("bb"), model.uiState.value.watchShas)
        }

    @Test
    fun noWatchAndTurningAutoImportOffAreReported() =
        runTest(dispatcher) {
            listResult = WatchActivitySyncClient.ListResult.NoWatch
            val model = model()
            model.setAutoImport(false)
            advanceUntilIdle()

            assertEquals(WatchActivityListStatus.NO_WATCH, model.uiState.value.status)
            assertEquals(false, model.uiState.value.autoImport)
            assertEquals(listOf(false), autoImportFlags)
            assertEquals(false, WatchActivityImportPreferences(preferences).autoImport)
        }
}
