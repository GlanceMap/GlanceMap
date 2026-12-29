package com.glancemap.glancemapcompanionapp.hike

import android.content.res.Configuration
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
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
        val tops = bounds.map { it.top }
        assertEquals(tops.sorted(), tops)
        assertEquals("every action has the same width", 1, bounds.map { it.left to it.right }.distinct().size)
        buttons.forEach { it.performClick() }
        compose.runOnIdle { assertEquals(listOf("library", "create", "trip", "trails"), chosen) }
    }

    /** 40% of a 360 x 692 dp screen leaves 168 dp under the toolbar and the header, as on a Galaxy S8. */
    @Test
    fun allFourFitThePanelsOpeningHeightOnAShortScreen() {
        compose.setContent {
            val short = Configuration(LocalConfiguration.current).apply { screenHeightDp = 692 }
            CompositionLocalProvider(LocalConfiguration provides short) {
                Column(Modifier.width(336.dp)) { PhoneHikeEmptyState(PhoneHikeEmptyActions(), onFindTrails = {}) }
            }
        }
        val list = compose.onNodeWithTag("hike-empty-actions").getUnclippedBoundsInRoot()
        val rows = compose.onAllNodes(hasClickAction())
        rows.assertCountEquals(4)
        assertEquals(8f, rows[0].getUnclippedBoundsInRoot().top.value, 0.5f)
        assertTrue("bottom ${list.bottom}", list.bottom <= 168.dp)
    }
}
