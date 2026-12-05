package com.glancemap.glancemapcompanionapp.map

import com.glancemap.glancemapcompanionapp.map.source.PhoneMapRoutingFolderActions
import com.glancemap.glancemapcompanionapp.map.source.PhoneMapRoutingFolderDependencies
import com.glancemap.glancemapcompanionapp.map.source.PhoneRoutingFolderError
import com.glancemap.glancemapcompanionapp.map.source.PhoneRoutingFolderSyncResult
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneMapRoutingFolderActionsTest {
    @Test
    fun failedSelectionReportsAnErrorWithoutChangingTheCurrentFolder() =
        runTest {
            val fixture = Fixture()
            fixture.actions.select { PhoneRoutingFolderError.PERMISSION_LOST }
            assertEquals(listOf("sync:PERMISSION_LOST"), fixture.events)
        }

    @Test
    fun selectionAndRescanUpdateTheVersionBeforeCheckingTheFolderFlag() =
        runTest {
            val fixture = Fixture()
            fixture.actions.select {
                fixture.events += "select"
                null
            }
            fixture.actions.rescan()
            val refresh = listOf("scan", "sync:null", "version", "has-folder", "selected:true")
            assertEquals(listOf("select") + refresh + refresh, fixture.events)
        }

    @Test
    fun clearReleasesTheFolderBeforeResettingItsState() {
        val fixture = Fixture()
        fixture.actions.clear()
        assertEquals(listOf("clear", "selected:false", "sync:null"), fixture.events)
    }

    private class Fixture {
        val events = mutableListOf<String>()
        val actions =
            PhoneMapRoutingFolderActions(
                PhoneMapRoutingFolderDependencies(
                    sync = {
                        events += "scan"
                        PhoneRoutingFolderSyncResult()
                    },
                    hasSelected = {
                        events += "has-folder"
                        true
                    },
                    setSync = { events += "sync:${it.error}" },
                    setHasSelected = { events += "selected:$it" },
                    advanceRoutingVersion = { events += "version" },
                    clearFolder = { events += "clear" },
                ),
            )
    }
}
