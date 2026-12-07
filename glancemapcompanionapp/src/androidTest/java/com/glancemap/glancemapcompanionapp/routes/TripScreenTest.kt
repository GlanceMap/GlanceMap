package com.glancemap.glancemapcompanionapp.routes

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.ui.theme.GlanceMapTheme
import com.glancemap.trailcore.profile.TrailWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class TripScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun createsAnTripBeforeAnyGpxExists() {
        var saved: TripUpdate? = null
        setContent(mutableStateOf(TripPlanUiState(isLoading = false)), onSave = { saved = it })
        composeRule.onAllNodesWithText(text(R.string.trip_new))[0].performClick()
        composeRule.onNodeWithText(text(R.string.trip_name)).performTextReplacement("Mountain escape")
        // Hikers is a stepper starting at 1.
        composeRule.onNodeWithContentDescription(text(R.string.trip_more_hikers)).performClick()
        composeRule.onNodeWithText(text(R.string.common_action_save)).performClick()
        composeRule.runOnIdle {
            assertNotNull(saved)
            assertEquals("Mountain escape", saved?.name)
            assertEquals(2, saved?.people)
            assertEquals(LocalDate.now().toString(), saved?.startDate)
        }
    }

    @Test
    fun draftDayCanBecomeADayOffWithoutLosingMealsOrNotes() {
        val day = TripPlanDay("day", 1, breakfast = TripMeal.PACK, notes = "Keep my notes")
        val state =
            mutableStateOf(
                TripPlanUiState(
                    isLoading = false,
                    trips =
                        listOf(
                            Trip(
                                "trip",
                                "Trip",
                                people = 2,
                            ),
                        ),
                    selectedTripId = "trip",
                    planDays = listOf(day),
                ),
            )
        setContent(state, onSave = {}, onChange = { id, edit ->
            state.value =
                state.value.copy(
                    planDays = state.value.planDays.map { if (it.id == id) it.withUpdate(edit(it)) else it },
                )
        })
        composeRule.onNodeWithText(text(R.string.trip_choose_route)).assertDoesNotExist()
        composeRule.onNodeWithText(text(R.string.trip_route_to_choose)).performClick()
        composeRule.onNodeWithText(text(R.string.trip_day_off)).performClick()
        composeRule.onNodeWithText(text(R.string.trip_choose_route)).assertDoesNotExist()
        composeRule.onNodeWithText("Keep my notes").performScrollTo().assertIsDisplayed()
        composeRule.runOnIdle {
            assertEquals(
                TripMeal.PACK,
                state.value.planDays
                    .single()
                    .breakfast,
            )
            assertEquals(
                true,
                state.value.planDays
                    .single()
                    .isRestDay,
            )
        }
    }

    @Test
    fun compactOverviewShowsAllFourDaysIncludingADayOff() {
        val dates = (0..3).map { LocalDate.now().plusDays(it.toLong()).toString() }
        val plans = compactPlans(dates)
        val routes =
            listOf(
                fixture(plans[0], "Valley → Lake", 14_200.0, 900.0, 200.0),
                fixture(plans[1], "Lake → Ridge refuge", 11_600.0, 700.0, 450.0),
                fixture(plans[3], "Ridge refuge → Valley", 13_100.0, 180.0, 1_130.0),
            )
        val trip = Trip("trip", "Mountain escape", dates.first(), dates.last(), people = 2)
        setContent(
            mutableStateOf(
                TripPlanUiState(
                    isLoading = false,
                    trips = listOf(trip),
                    selectedTripId = trip.id,
                    planDays = plans,
                    days = routes,
                ),
            ),
            onSave = {},
        )
        composeRule.onNodeWithText("Valley → Lake").assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.trip_day_off)).assertIsDisplayed()
        composeRule.onNodeWithText("Ridge refuge → Valley").assertIsDisplayed()
        capturePreview()
    }

    private fun compactPlans(dates: List<String>): List<TripPlanDay> =
        listOf(
            TripPlanDay(
                "first",
                1,
                "first-route",
                plannedDate = dates[0],
                overnightType = TripOvernight.BIVOUAC,
                lunch = TripMeal.PACK,
                dinner = TripMeal.PACK,
            ),
            TripPlanDay(
                "second",
                2,
                "second-route",
                plannedDate = dates[1],
                overnightType = TripOvernight.REFUGE,
                breakfast = TripMeal.PACK,
                lunch = TripMeal.PACK,
            ),
            TripPlanDay(
                "rest",
                3,
                plannedDate = dates[2],
                isRestDay = true,
                overnightType = TripOvernight.REFUGE,
                notes = "Rest and resupply",
            ),
            TripPlanDay(
                "last",
                4,
                "last-route",
                plannedDate = dates[3],
                overnightType = TripOvernight.NONE,
                lunch = TripMeal.PACK,
            ),
        )

    private fun capturePreview() {
        val image = composeRule.onRoot().captureToImage().asAndroidBitmap()
        File(
            InstrumentationRegistry.getInstrumentation().targetContext.cacheDir,
            "trip-plan-preview.png",
        ).outputStream().use {
            image.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun fixture(
        day: TripPlanDay,
        name: String,
        distance: Double,
        up: Double,
        down: Double,
    ): TripPlanDayUi {
        val summary = RouteLibrarySummary(distance, up, down, 14_400.0, 0, 0.0, 0.0)
        val route = RouteLibraryRoute(requireNotNull(day.routeId), name, "example.gpx", 0L, summary)
        val window = TrailWindow(0.0, distance, distance, up, down, 14_400.0)
        return TripPlanDayUi(
            day,
            route,
            window,
            TripDayTimeline(window, emptyList()),
            TripDayPlanProfile(distance, 14_400.0, emptyList()),
        )
    }

    private fun setContent(
        state: State<TripPlanUiState>,
        onSave: (TripUpdate) -> Unit,
        onChange: (String, (TripPlanDay) -> TripPlanDayUpdate) -> Unit = { _, _ -> },
    ) {
        composeRule.setContent {
            GlanceMapTheme {
                TripPlanScreen(
                    uiState = state.value,
                    gpxLibrary = TripGpxLibrary(),
                    onBack = {},
                    onSaveTrip = { _, update -> onSave(update) },
                    onSelectTrip = {},
                    onAddBlankDay = {},
                    onAssignRoute = { _, _ -> },
                    onImportRoute = { _, _ -> },
                    onCreateRoute = {},
                    onSetToday = {},
                    onChangeDay = onChange,
                    onMoveDay = { _, _ -> },
                    onRemoveDay = {},
                    onLoadDayWeather = { _, _ -> },
                    onRetry = {},
                )
            }
        }
    }

    private fun text(id: Int): String = composeRule.activity.getString(id)
}
