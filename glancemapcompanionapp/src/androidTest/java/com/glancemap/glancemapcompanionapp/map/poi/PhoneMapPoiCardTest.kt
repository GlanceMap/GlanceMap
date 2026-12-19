package com.glancemap.glancemapcompanionapp.map.poi

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.refuges.OSM_FREE_FLYING_TAKEOFF_CATEGORY_NAME
import com.glancemap.glancemapcompanionapp.refuges.PoiSqlitePoint
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneMapPoiCardTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val takeoff =
        requireNotNull(
            PoiSqlitePoint(
                sourceId = 1L,
                lat = 45.93,
                lon = 6.84,
                categoryName = OSM_FREE_FLYING_TAKEOFF_CATEGORY_NAME,
                tags =
                    mapOf(
                        "name" to "Décollage FFVL de Planpraz - Brévent",
                        "tourism" to "viewpoint",
                        "free_flying:site" to "takeoff",
                        "ele" to "1999",
                    ),
            ).toPhoneMapPoi("chamonix.poi"),
        )

    @Test
    fun aTakeoffLeadsWithItsActivityShowsItsBadgeAndTheWholeElevation() {
        val activity = composeRule.activity
        composeRule.setContent {
            MaterialTheme {
                // A narrow phone, where the kinds and the elevation used to share one shortened line.
                Box(Modifier.width(320.dp)) {
                    PhoneMapPoiDetailsCard(takeoff, isMetric = true, onDismiss = {})
                }
            }
        }

        val kinds =
            activity.getString(R.string.refuges_osm_category_free_flying_takeoff) + " · " +
                activity.getString(R.string.map_poi_type_viewpoint)
        composeRule.onNodeWithText(kinds).assertIsDisplayed()
        composeRule.onNodeWithTag("map-poi-card-badge", useUnmergedTree = true).assertIsDisplayed()
        val facts = composeRule.onNodeWithTag("map-poi-card-facts").fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        facts.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        val layout = layouts.single()
        assertTrue(
            layout.layoutInput.text.text
                .contains("1999") ||
                layout.layoutInput.text.text
                    .contains("1,999"),
        )
        assertFalse("the elevation is cut off", layout.hasVisualOverflow)
    }
}
