package com.glancemap.glancemapcompanionapp.map

import androidx.compose.runtime.mutableStateOf
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxFolderFile
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxFolderScanResult
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxItem
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxTrack
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSourcePreference
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.File

class PhoneMapContentOperationsTest {
    @Test
    fun deletingSelectedMapSwitchesBeforeDeletionAndRefreshesSelections() =
        runBlocking {
            val f = Fixture()
            f.ui.value = PhoneMapUiState(source = PhoneMapSource.Offline(f.map))
            f.operations.delete(PhoneMapManagedContent.OfflineMap(f.map))
            assertEquals(listOf("online", "delete-map", "forget", "discover", "refresh"), f.events)
            assertEquals(PhoneMapSource.Online, f.ui.value.source)
        }

    @Test
    fun gpxFolderFilesAreRescannedAndLibraryRoutesUseTheirOwnCallbacks() =
        runBlocking {
            val f = Fixture()
            val item = PhoneMapGpxItem("route", "route.gpx", PhoneMapGpxTrack("route", emptyList()), true)
            f.scan.value = PhoneGpxFolderScanResult(files = listOf(PhoneGpxFolderFile("route", "route.gpx", "uri")))
            f.operations.rename(PhoneMapManagedContent.Gpx(item), "new")
            assertEquals(listOf("rename-folder", "scan"), f.events)
            f.events.clear()
            f.operations.delete(PhoneMapManagedContent.Gpx(item))
            assertEquals(listOf("delete-route"), f.events)
        }

    @Test
    fun removingAFolderGpxFromTheLibraryNeverDeletesTheFile() =
        runBlocking {
            val f = Fixture()
            val item = PhoneMapGpxItem("route", "route.gpx", PhoneMapGpxTrack("route", emptyList()), true)
            val folder =
                PhoneGpxFolderScanResult(files = listOf(PhoneGpxFolderFile("route", "route.gpx", "uri")))
            f.scan.value = folder
            f.operations.delete(PhoneMapManagedContent.Gpx(item, keepsFile = true))
            assertEquals(listOf("hide-folder", "scan"), f.events)

            // Already gone from the scan: there is nothing to hide, and nothing may be deleted instead.
            f.events.clear()
            f.operations.delete(PhoneMapManagedContent.Gpx(item, keepsFile = true))
            assertEquals(emptyList<String>(), f.events)

            f.scan.value = folder
            f.operations.delete(PhoneMapManagedContent.Gpx(item))
            assertEquals(listOf("delete-folder", "scan"), f.events)
        }

    @Test
    fun renamingSelectedMapUpdatesComparisonAndReselectsTheRenamedMap() =
        runBlocking {
            val f = Fixture()
            f.ui.value =
                PhoneMapUiState(source = PhoneMapSource.Offline(f.map))
                    .selectComparisonLayer(PhoneMapComparisonLayer.Offline(f.map))
            f.operations.rename(PhoneMapManagedContent.OfflineMap(f.map), "new")
            assertEquals(listOf("rename-map", "bundle", "replace", "discover", "offline", "refresh"), f.events)
            assertEquals(f.renamed, (f.ui.value.source as PhoneMapSource.Offline).map)
            assertEquals(f.renamed, (f.ui.value.comparison.layer as PhoneMapComparisonLayer.Offline).map)
        }

    @Test
    fun failedMapDeletionDoesNotForgetPreferencesOrRefresh() {
        val f = Fixture()
        f.failDelete = true
        assertThrows(IllegalStateException::class.java) {
            runBlocking { f.operations.delete(PhoneMapManagedContent.OfflineMap(f.map)) }
        }
        assertEquals(listOf("delete-map"), f.events)
        assertEquals(listOf(f.map), f.maps.value)
    }

    private class Fixture {
        val events = mutableListOf<String>()
        val map = PhoneOfflineMap(File("old.map"))
        val renamed = PhoneOfflineMap(File("new.map"))
        var failDelete = false
        val ui = mutableStateOf(PhoneMapUiState())
        val preference = mutableStateOf(PhoneMapSourcePreference())
        val maps = mutableStateOf(listOf(map))
        val scan = mutableStateOf(PhoneGpxFolderScanResult())
        val operations =
            PhoneMapContentOperations(
                PhoneMapContentOperationSlots(ui, preference, maps, scan),
                PhoneMapContentOperationDependencies(
                    renameMap = { _, _ ->
                        events.add("rename-map")
                        renamed
                    },
                    deleteMap = {
                        events.add("delete-map")
                        if (failDelete) error("delete failed")
                    },
                    discoverMaps = {
                        events.add("discover")
                        emptyList()
                    },
                    replaceBundleFile = { _, _, _ -> events.add("bundle") },
                    replaceMapPreference = { _, _ ->
                        events.add("replace")
                        preference.value
                    },
                    forgetMapPreference = {
                        events.add("forget")
                        preference.value
                    },
                    selectOffline = {
                        events.add("offline")
                        ui.value = ui.value.copy(source = PhoneMapSource.Offline(it))
                    },
                    selectOnline = {
                        events.add("online")
                        ui.value = ui.value.copy(source = PhoneMapSource.Online)
                    },
                    refreshBundles = { events.add("refresh") },
                    renameGpxFile = { _, _ -> events.add("rename-folder") },
                    deleteGpxFile = { events.add("delete-folder") },
                    hideGpxFile = { events.add("hide-folder") },
                    scanGpxFolder = {
                        events.add("scan")
                        PhoneGpxFolderScanResult()
                    },
                    renameRoute = { _, _ -> events.add("rename-route") },
                    deleteRoute = { events.add("delete-route") },
                    renamePoi = { name, _ -> name },
                    deletePoi = {},
                ),
            )
    }
}
