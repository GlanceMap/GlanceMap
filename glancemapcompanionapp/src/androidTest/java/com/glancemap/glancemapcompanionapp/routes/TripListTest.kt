package com.glancemap.glancemapcompanionapp.routes

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.ui.theme.GlanceMapTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TripListTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val trips =
        listOf(
            Trip("a", "GR34 Brittany", "2026-06-06", "2026-06-14", people = 2),
            Trip("b", "Alps", "2026-07-01", "2026-07-03"),
        )

    @Test
    fun showsOneNewTripButtonAndDayStatus() {
        setContent(
            TripPlanUiState(
                isLoading = false,
                trips = trips,
                tripInfo = mapOf("a" to TripListInfo(hikingDays = 3, restDays = 1, daysWithRoute = 3)),
            ),
        )

        assertEquals(1, composeRule.onAllNodesWithText(text(R.string.trip_new)).fetchSemanticsNodes().size)
        composeRule.onNodeWithText("3 hiking days").assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.trip_list_no_gpx)).assertIsDisplayed()
    }

    @Test
    fun rowMenuSharesThatTrip() {
        var shared: Set<String>? = null
        setContent(TripPlanUiState(isLoading = false, trips = trips), onShare = { shared = it })

        composeRule.onNodeWithTag("trip-menu-b").performClick()
        composeRule.onNodeWithTag("trip-share").performClick()

        composeRule.runOnIdle { assertEquals(setOf("b"), shared) }
    }

    @Test
    fun longPressSelectsAndDeletesSeveralAfterConfirming() {
        var deleted: Set<String>? = null
        setContent(TripPlanUiState(isLoading = false, trips = trips), onDeleteMany = { deleted = it })

        composeRule.onNodeWithTag("trip-row-a").performTouchInput { longClick() }
        composeRule.onNodeWithTag("trip-row-b").performClick()
        composeRule.onNodeWithText("2 selected").assertIsDisplayed()
        composeRule.onNodeWithTag("trip-new").assertDoesNotExist()
        composeRule.onNodeWithTag("trip-delete-selected").performClick()
        composeRule.onNodeWithTag("trip-delete-many-confirm").performClick()

        composeRule.runOnIdle { assertEquals(setOf("a", "b"), deleted) }
    }

    private fun setContent(
        state: TripPlanUiState,
        onShare: (Set<String>) -> Unit = {},
        onDeleteMany: (Set<String>) -> Unit = {},
    ) {
        composeRule.setContent {
            GlanceMapTheme {
                TripPlanScreen(
                    uiState = state,
                    gpxLibrary = TripGpxLibrary(),
                    onBack = {},
                    onSaveTrip = { _, _ -> },
                    onSelectTrip = {},
                    onAddBlankDay = {},
                    onAssignRoute = { _, _ -> },
                    onImportRoute = { _, _ -> },
                    onCreateRoute = {},
                    onSetToday = {},
                    onChangeDay = { _, _ -> },
                    onMoveDay = { _, _ -> },
                    onRemoveDay = {},
                    onLoadDayWeather = { _, _ -> },
                    onRetry = {},
                    onDeleteTrips = onDeleteMany,
                    onShareTrips = { ids, _ -> onShare(ids) },
                )
            }
        }
    }

    private fun text(id: Int): String = composeRule.activity.getString(id)
}
