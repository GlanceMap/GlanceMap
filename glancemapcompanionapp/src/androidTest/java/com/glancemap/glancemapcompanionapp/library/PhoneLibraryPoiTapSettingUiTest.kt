package com.glancemap.glancemapcompanionapp.library

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoi
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSource
import com.glancemap.glancemapcompanionapp.refuges.PoiSqliteCategory
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.poi.PoiType
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneLibraryPoiTapSettingUiTest {
    @get:Rule val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun disablingPoiTapKeepsVisibilitySwitchUsable() {
        val source = PhoneMapPoiSource("spring.poi", true, true, 1, listOf(PoiSqliteCategory(1, "Water", null, 1)))
        val poi = PhoneMapPoi("spring.poi#7", "spring.poi", GeoPoint(45.0, 6.0), PoiType.PEAK, "Spring", null)
        val initial = libraryTestMapState(composeRule.activity)
        val mapState = mutableStateOf(initial.copy(poi = initial.poi.copy(sources = listOf(source))))
        var shown = 0
        var visibilityChanges = 0
        val mapActions = libraryTestMapActions(mapState).copy(onShowPoi = { shown++ })
        val actions =
            libraryTestActions().copy(
                loadCategoryPois = { _, _ -> listOf(poi) },
                onPoiVisible = { _, _ -> visibilityChanges++ },
            )
        composeRule.setContent {
            MaterialTheme {
                libraryPanelContent(
                    PhoneLibraryListState(listOf(PhoneLibraryItem.Pois(source)), PhoneLibraryFilter.POIS),
                    mapState.value,
                    mapActions,
                    actions,
                )
            }
        }
        composeRule.onNodeWithText("spring.poi").performClick()
        composeRule.waitUntil(5_000) {
            composeRule
                .onAllNodes(
                    androidx.compose.ui.test
                        .hasTestTag("library-poi-point-spring.poi#7"),
                ).fetchSemanticsNodes()
                .isNotEmpty()
        }
        composeRule.onNodeWithTag("library-poi-point-spring.poi#7").performClick()
        composeRule.runOnIdle {
            assertEquals(1, shown)
            mapState.value =
                mapState.value.copy(
                    poi =
                        mapState.value.poi.copy(
                            settings =
                                mapState.value.poi.settings
                                    .copy(poiListTapToCenterEnabled = false),
                        ),
                )
        }
        composeRule
            .onNodeWithTag("library-poi-point-spring.poi#7", useUnmergedTree = true)
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnClick))
        composeRule.onNodeWithTag("library-poi-point-visibility-spring.poi#7").performClick()
        composeRule.waitForIdle()
        assertEquals(1, shown)
        assertEquals(1, visibilityChanges)
    }
}
