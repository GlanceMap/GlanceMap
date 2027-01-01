package com.glancemap.glancemapcompanionapp.library

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsMapsActions
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsMapsState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mapsforge.core.model.BoundingBox
import java.io.File

@RunWith(AndroidJUnit4::class)
class PhoneLibraryMapDataUiTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun selectingElevationWithoutRoutingStartsOnlyThatDownload() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val mapState = mutableStateOf(libraryTestMapState(context))
        val map = PhoneOfflineMap(File("/maps/alps.map"))
        val item = PhoneLibraryItem.OfflineMap(map, 1, PhoneLibraryMapCoverage(BoundingBox(45.0, 6.0, 46.0, 7.0), 2, 0, 2, 0))
        var selected: Pair<Boolean, Boolean>? = null
        val actions =
            libraryTestMapActions(mapState).maps.copy(onDownloadMapData = { requested, request ->
                assertEquals(map, requested)
                selected = request.includeElevation to request.includeRouting
                true
            })
        compose.setContent { MapDataBadgesWithDialog(item, mapState.value.maps, actions) }
        compose.onNodeWithTag("library-map-data-elevation-${item.key}").performClick()
        compose.onNodeWithTag("library-map-data-routing").performClick()
        compose.onNodeWithTag("library-map-data-start").performClick()
        compose.runOnIdle { assertEquals(true to false, selected) }
    }

    @Test
    fun tilesTheServerDoesNotHaveLeaveNothingToDownloadForThatSource() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val mapState = mutableStateOf(libraryTestMapState(context))
        val source = mapState.value.maps.settings.demSource
        val coverage =
            PhoneLibraryMapCoverage(
                BoundingBox(45.0, 6.0, 46.0, 7.0),
                2,
                1,
                0,
                0,
                elevationSources =
                    mapOf(source to PhoneLibraryElevationSourceCoverage(inSourceFolder = 1, unavailable = 1)),
            )
        val item = PhoneLibraryItem.OfflineMap(PhoneOfflineMap(File("/maps/alps.map")), 1, coverage)
        val actions = libraryTestMapActions(mapState).maps
        compose.setContent { MapDataBadgesWithDialog(item, mapState.value.maps, actions) }
        compose.onNodeWithTag("library-map-data-elevation-${item.key}").performClick()
        compose.onNodeWithTag("library-map-data-elevation").performClick()

        compose.onNodeWithTag("library-map-data-already").assertExists()
        compose.onNodeWithTag("library-map-data-start").assertIsNotEnabled()
        compose.onNodeWithTag("library-map-data-retry").performClick()
        compose.onNodeWithTag("library-map-data-start").assertIsEnabled()
    }

    @Test
    fun offlineMapMenuListsDetailsAndDataThenRenameThenDeleteLast() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val mapState = mutableStateOf(libraryTestMapState(context))
        val map = PhoneOfflineMap(File("/maps/alps.map"))
        val item = PhoneLibraryItem.OfflineMap(map, 1, PhoneLibraryMapCoverage(BoundingBox(45.0, 6.0, 46.0, 7.0), 2, 0, 2, 0))
        compose.setContent {
            LibraryItemRow(PhoneLibraryRowState(item, enabled = true), mapState.value, libraryTestMapActions(mapState)) {}
        }

        compose.onNodeWithTag("library-map-details-${item.key}").performClick()

        val tops =
            listOf("details", "data", "rename", "delete").map { tag ->
                compose.onNodeWithTag("library-map-$tag").getUnclippedBoundsInRoot().top
            }
        assertEquals(tops.sorted(), tops)
    }

    @Test
    fun anMbtilesMapOffersTheSameDataAsAMapsforgeMap() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val mapState = mutableStateOf(libraryTestMapState(context))
        val map = PhoneOfflineMap(File("/maps/andorra.mbtiles"))
        val item = PhoneLibraryItem.OfflineMap(map, 1, PhoneLibraryMapCoverage(BoundingBox(42.4, 1.4, 42.7, 1.8), 1, 0, 1, 0))
        compose.setContent {
            LibraryItemRow(PhoneLibraryRowState(item, enabled = true), mapState.value, libraryTestMapActions(mapState)) {}
        }

        compose.onNodeWithTag("library-map-data-elevation-${item.key}").assertExists()
        compose.onNodeWithTag("library-map-data-routing-${item.key}").assertExists()
        compose.onNodeWithTag("library-map-details-${item.key}").performClick()
        compose.onNodeWithTag("library-map-data").assertExists()
    }

    @Test
    fun unknownMapBoundsCannotStartADataDownload() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val mapState = mutableStateOf(libraryTestMapState(context))
        val item = PhoneLibraryItem.OfflineMap(PhoneOfflineMap(File("/maps/missing.map")), null)
        val actions = libraryTestMapActions(mapState).maps
        compose.setContent { MapDataBadgesWithDialog(item, mapState.value.maps, actions) }
        compose.onNodeWithTag("library-map-data-elevation-${item.key}").performClick()
        compose.onNodeWithTag("library-map-data-elevation").performClick()
        compose.onNodeWithTag("library-map-data-start").assertIsNotEnabled()
    }
}

@Composable
private fun MapDataBadgesWithDialog(
    item: PhoneLibraryItem.OfflineMap,
    state: MapToolsMapsState,
    actions: MapToolsMapsActions,
) {
    var open by remember { mutableStateOf(false) }
    LibraryMapDataBadges(item, state.settings.demSource, true) { open = true }
    if (open) LibraryMapDataDialog(item, state, actions) { open = false }
}
