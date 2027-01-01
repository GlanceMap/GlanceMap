package com.glancemap.glancemapcompanionapp.map

import com.glancemap.glancemapcompanionapp.map.source.PhoneMapElevationFolderActions
import com.glancemap.glancemapcompanionapp.map.source.PhoneMapElevationFolderDependencies
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneElevationFolderError
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneElevationFolderSyncResult
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneMapElevationFolderActionsTest {
    @Test
    fun failedSelectionOnlyPublishesTheError() =
        runTest {
            val fixture = Fixture()
            fixture.actions.select { PhoneElevationFolderError.PERMISSION_LOST }
            assertEquals(listOf("sync:PERMISSION_LOST"), fixture.events)
        }

    @Test
    fun selectionAndRescanRefreshDataInTheExistingOrder() =
        runTest {
            val fixture = Fixture()
            fixture.actions.select {
                fixture.events += "select"
                null
            }
            fixture.actions.rescan()
            val refresh =
                listOf(
                    "scan",
                    "sync:null",
                    "has-folder",
                    "selected:true",
                    "has-data",
                    "data:true",
                    "version",
                    "invalidate",
                )
            assertEquals(listOf("select") + refresh + refresh, fixture.events)
        }

    @Test
    fun importedTilesAndClearKeepTheirDifferentEffects() {
        val fixture = Fixture()
        fixture.actions.imported(0)
        fixture.actions.imported(2)
        fixture.actions.clear()
        assertEquals(
            listOf("data:true", "version", "invalidate", "clear", "selected:false", "sync:null"),
            fixture.events,
        )
    }

    private class Fixture {
        val events = mutableListOf<String>()
        val actions =
            PhoneMapElevationFolderActions(
                PhoneMapElevationFolderDependencies(
                    sync = {
                        events += "scan"
                        PhoneElevationFolderSyncResult()
                    },
                    hasSelected = {
                        events += "has-folder"
                        true
                    },
                    hasData = {
                        events += "has-data"
                        true
                    },
                    setSync = { events += "sync:${it.error}" },
                    setHasSelected = { events += "selected:$it" },
                    setHasData = { events += "data:$it" },
                    advanceTerrainVersion = { events += "version" },
                    invalidateElevation = { events += "invalidate" },
                    clearFolder = { events += "clear" },
                ),
            )
    }
}
