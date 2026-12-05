package com.glancemap.glancemapcompanionapp.map

import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapOfflineStartupActions
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapError
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapFolderSyncResult
import com.glancemap.glancemapcompanionapp.map.offline.runPhoneMapOfflineStartup
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSourcePreference
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSourcePreferenceMode
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class PhoneMapOfflineStartupCoordinatorTest {
    @Test
    fun missingPreferredMapFallsBackAfterFolderSync() =
        runTest {
            val preference = PhoneMapSourcePreference(PhoneMapSourcePreferenceMode.OFFLINE, "missing")
            var state = PhoneMapUiState()
            var missing = false
            var error: PhoneOfflineMapError? = null
            var onlineActivations = 0
            var loaded = false
            runPhoneMapOfflineStartup(
                PhoneMapOfflineStartupActions(
                    currentPreference = { preference },
                    currentState = { state },
                    setState = { state = it },
                    discover = { emptyList() },
                    synchronizeFolder = { PhoneOfflineMapFolderSyncResult() },
                    currentMaps = { emptyList() },
                    setMaps = {},
                    setDiscoveryFinished = {},
                    setLoaded = { loaded = it },
                    hasSelectedFolder = { false },
                    setHasSelectedFolder = {},
                    setError = { error = it },
                    setMissing = { missing = it },
                    switchToOffline = { throw AssertionError("No map should be selected") },
                    activateOnline = { onlineActivations++ },
                ),
            )

            assertEquals(1, onlineActivations)
            assertEquals(PhoneOfflineMapError.MISSING, error)
            assertTrue(missing)
            assertTrue(loaded)
        }

    @Test
    fun userSourceChoiceDuringFolderSyncIsNotOverridden() =
        runTest {
            val map = PhoneOfflineMap(File("fixture.map"), "fixture")
            var preference = PhoneMapSourcePreference(PhoneMapSourcePreferenceMode.OFFLINE, "fixture")
            var state = PhoneMapUiState()
            var maps = emptyList<PhoneOfflineMap>()
            var loaded = false
            var missing = false
            var switches = 0
            var discoveries = 0
            val finishSync = CompletableDeferred<Unit>()
            val actions =
                PhoneMapOfflineStartupActions(
                    currentPreference = { preference },
                    currentState = { state },
                    setState = { state = it },
                    discover = { if (++discoveries == 1) emptyList() else listOf(map) },
                    synchronizeFolder = {
                        finishSync.await()
                        PhoneOfflineMapFolderSyncResult()
                    },
                    currentMaps = { maps },
                    setMaps = { maps = it },
                    setDiscoveryFinished = {},
                    setLoaded = { loaded = it },
                    hasSelectedFolder = { true },
                    setHasSelectedFolder = {},
                    setError = {},
                    setMissing = { missing = it },
                    switchToOffline = { switches++ },
                    activateOnline = {},
                )
            val job = launch { runPhoneMapOfflineStartup(actions) }
            runCurrent()
            assertFalse(loaded)
            preference = PhoneMapSourcePreference(PhoneMapSourcePreferenceMode.ONLINE)
            finishSync.complete(Unit)
            job.join()

            assertEquals(0, switches)
            assertEquals(PhoneMapSource.Online, state.source)
            assertEquals(listOf(map), maps)
            assertTrue(loaded)
            assertFalse(missing)
        }
}
