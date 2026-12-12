package com.glancemap.glancemapcompanionapp.map

import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapError
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapFolderSyncResult
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapImportResult
import com.glancemap.glancemapcompanionapp.map.source.PhoneMapOfflineFolderActions
import com.glancemap.glancemapcompanionapp.map.source.PhoneMapOfflineFolderDependencies
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class PhoneMapOfflineFolderActionsTest {
    @Test
    fun selectionFailureStopsBeforeSyncAndKeepsLoadingBalanced() =
        runTest {
            val fixture = Fixture()
            fixture.actions.select { PhoneOfflineMapError.FOLDER_PERMISSION_LOST }
            assertEquals(listOf("loading", "error:FOLDER_PERMISSION_LOST", "loaded"), fixture.events)
        }

    @Test
    fun selectionAndRescanPublishMapsAndTheFolderFlagBeforeTheSyncError() =
        runTest {
            val fixture = Fixture()
            fixture.actions.select {
                fixture.events += "select"
                null
            }
            fixture.actions.rescan()
            val refresh = listOf("sync", "discover", "maps", "has-folder", "selected:true", "error:null", "loaded")
            assertEquals(listOf("loading", "select") + refresh + listOf("loading") + refresh, fixture.events)
        }

    @Test
    fun importRefreshesMapsBeforeSwitchingAndFailureDoesNotRefresh() =
        runTest {
            val fixture = Fixture()
            val map = PhoneOfflineMap(File("map.map"))
            fixture.actions.importMap { PhoneOfflineMapImportResult.Success(map) }
            fixture.actions.importMap { PhoneOfflineMapImportResult.Failure(PhoneOfflineMapError.INVALID) }
            assertEquals(
                listOf("loading", "discover", "maps", "switch:map.map", "loaded", "loading", "error:INVALID", "loaded"),
                fixture.events,
            )
        }

    @Test
    fun mapSelectionValidatesBeforeSwitchingAndReportsErrorsWithoutLoading() =
        runTest {
            val fixture = Fixture()
            val map = PhoneOfflineMap(File("map.map"))
            fixture.actions.selectMap(map) {
                fixture.events += "validate"
                null
            }
            fixture.actions.selectMap(map) {
                fixture.events += "validate"
                PhoneOfflineMapError.INVALID
            }
            assertEquals(listOf("validate", "switch:map.map", "validate", "error:INVALID"), fixture.events)
        }

    @Test
    fun cancellationDuringSyncAlwaysLeavesLoading() =
        runTest {
            val fixture = Fixture()
            fixture.pending = CompletableDeferred()
            val job = launch { fixture.actions.rescan() }
            runCurrent()
            job.cancel()
            runCurrent()
            assertEquals(listOf("loading", "sync", "loaded"), fixture.events)
        }

    @Test
    fun clearOnlyReleasesTheFolderAndFlag() {
        val fixture = Fixture()
        fixture.actions.clear()
        assertEquals(listOf("clear", "selected:false"), fixture.events)
    }

    private class Fixture {
        val events = mutableListOf<String>()
        var pending: CompletableDeferred<Unit>? = null
        val actions =
            PhoneMapOfflineFolderActions(
                PhoneMapOfflineFolderDependencies(
                    withLoading = { work ->
                        events += "loading"
                        try {
                            work()
                        } finally {
                            events += "loaded"
                        }
                    },
                    sync = {
                        events += "sync"
                        pending?.await()
                        PhoneOfflineMapFolderSyncResult()
                    },
                    discover = {
                        events += "discover"
                        emptyList()
                    },
                    hasSelected = {
                        events += "has-folder"
                        true
                    },
                    setMaps = { events += "maps" },
                    setHasSelected = { events += "selected:$it" },
                    setError = { events += "error:$it" },
                    switchToOffline = { events += "switch:${it.displayName}" },
                    clearFolder = { events += "clear" },
                ),
            )
    }
}
