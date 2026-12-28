package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.glancemap.glancemapcompanionapp.R
import org.junit.Assert.assertEquals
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
}
