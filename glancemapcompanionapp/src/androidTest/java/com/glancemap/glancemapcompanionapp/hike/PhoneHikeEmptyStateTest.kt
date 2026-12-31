package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.glancemap.glancemapcompanionapp.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PhoneHikeEmptyStateTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun offersLibraryNewRouteTripPlanThenFindTrails() {
        val chosen = mutableListOf<String>()
        compose.setContent {
            Column {
                PhoneHikeEmptyState(
                    PhoneHikeEmptyActions(
                        onOpenRoute = { chosen += "library" },
                        onCreateRoute = { chosen += "create" },
                        onTripPlan = { chosen += "trip" },
                    ),
                    onFindTrails = { chosen += "trails" },
                )
            }
        }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val buttons =
            listOf(
                R.string.hike_empty_open_route,
                R.string.hike_empty_create_route,
                R.string.menu_trip_plan,
                R.string.trails_title,
            ).map { compose.onNodeWithText(context.getString(it)) }

        val bounds = buttons.map { it.getUnclippedBoundsInRoot() }
        val (library, create, trip, trails) = bounds
        assertEquals("first row", library.top, create.top)
        assertEquals("second row", trip.top, trails.top)
        assertTrue("two rows", trip.top >= library.bottom)
        assertTrue("two columns", create.left >= library.right && trails.left >= trip.right)
        buttons.forEach { it.performClick() }
        compose.runOnIdle { assertEquals(listOf("library", "create", "trip", "trails"), chosen) }
    }

    /** 40% of a 360 x 692 dp screen leaves 168 dp under the toolbar and the header, as on a Galaxy S8. */
    @Test
    fun allFourFitThePanelsOpeningHeightOnAShortScreen() {
        compose.setContent {
            Column(Modifier.width(336.dp)) { PhoneHikeEmptyState(PhoneHikeEmptyActions(), onFindTrails = {}) }
        }
        val list = compose.onNodeWithTag("hike-empty-actions").getUnclippedBoundsInRoot()
        val tiles = compose.onAllNodes(hasClickAction())
        tiles.assertCountEquals(4)
        assertEquals(8f, tiles[0].getUnclippedBoundsInRoot().top.value, 0.5f)
        assertTrue("bottom ${list.bottom}", list.bottom <= 168.dp)
    }
}
