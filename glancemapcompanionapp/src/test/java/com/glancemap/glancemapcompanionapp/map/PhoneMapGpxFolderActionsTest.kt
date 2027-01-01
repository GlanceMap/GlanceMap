package com.glancemap.glancemapcompanionapp.map

import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxFolderError
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxFolderScanResult
import com.glancemap.glancemapcompanionapp.map.source.PhoneMapGpxFolderActions
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneMapGpxFolderActionsTest {
    @Test
    fun failedSelectionReportsTheErrorWithoutScanningOrChangingTheFolderFlag() =
        runTest {
            val fixture = Fixture()
            fixture.actions.select {
                fixture.events += "select"
                PhoneGpxFolderError.PERMISSION_LOST
            }

            assertEquals(listOf("select", "result:PERMISSION_LOST"), fixture.events)
        }

    @Test
    fun selectionAndRescanPublishTheScanBeforeTheSelectedFlag() =
        runTest {
            val fixture = Fixture()
            fixture.actions.select {
                fixture.events += "select"
                null
            }
            fixture.actions.rescan()

            assertEquals(
                listOf(
                    "select",
                    "scan",
                    "result:null",
                    "has",
                    "selected:true",
                    "scan",
                    "result:null",
                    "has",
                    "selected:true",
                ),
                fixture.events,
            )
        }

    @Test
    fun onlyAskingForHiddenFilesBringsThemBack() =
        runTest {
            val fixture = Fixture()
            fixture.actions.rescan()
            fixture.actions.rescan(showHidden = true)

            assertEquals(listOf("scan", "scan+hidden"), fixture.events.filter { it.startsWith("scan") })
        }

    @Test
    fun clearResetsTheFlagAndScanAfterReleasingTheFolder() {
        val fixture = Fixture()
        fixture.actions.clear()

        assertEquals(listOf("clear", "selected:false", "result:null"), fixture.events)
    }

    private class Fixture {
        val events = mutableListOf<String>()
        val actions =
            PhoneMapGpxFolderActions(
                scan = { showHidden ->
                    events += if (showHidden) "scan+hidden" else "scan"
                    PhoneGpxFolderScanResult()
                },
                hasSelected = {
                    events += "has"
                    true
                },
                setScan = { events += "result:${it.error}" },
                setHasSelected = { events += "selected:$it" },
                clearFolder = { events += "clear" },
            )
    }
}
