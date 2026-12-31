package com.glancemap.glancemapcompanionapp.weather

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.routes.RouteWeatherUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@RunWith(AndroidJUnit4::class)
class RouteWeatherScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun imperialUnitsConvertTheDetailTiles() {
        val forecast = testForecast()
        val hour = forecast.hourly.single().timeIso8601
        WeatherUnits.apply(false)
        try {
            compose.setContent {
                MaterialTheme {
                    Column(Modifier.width(320.dp).verticalScroll(rememberScrollState())) {
                        RouteWeatherForecastContent(forecast)
                    }
                }
            }
            compose.onNodeWithTag("weather-hour-$hour").performScrollTo().performClick()
            val details = compose.onNodeWithTag("weather-selected-details")
            details.assertTextContains("9 mph", substring = true)
            details.assertTextContains("Gusts 22 mph", substring = true)
            details.assertTextContains("8202 ft", substring = true)
            details.assertTextContains("2.5 mi", substring = true)
        } finally {
            WeatherUnits.apply(true)
        }
    }

    @Test
    fun selectingAnHourUpdatesTheDetailTilesAndTomorrowOpensIntoDayParts() {
        val forecast = testForecast()
        val day = forecast.daily.single().date
        val hour = forecast.hourly.single().timeIso8601
        compose.setContent {
            MaterialTheme {
                Column(Modifier.width(320.dp).verticalScroll(rememberScrollState())) {
                    RouteWeatherForecastContent(forecast)
                }
            }
        }
        compose.onNodeWithTag("weather-current").assertIsSelected()
        compose.onNodeWithText("4.0 km").assertDoesNotExist()
        compose
            .onNodeWithTag("weather-hour-$hour")
            .performScrollTo()
            .performClick()
            .assertIsSelected()
        compose.onNodeWithTag("weather-current").assertIsNotSelected()
        compose.onNodeWithTag("weather-selected-details").assertTextContains("60%", substring = true)
        compose.onNodeWithText("Details at", substring = true).assertExists()
        compose.onNodeWithTag("weather-selected-details").assertTextContains("14 km/h", substring = true)
        compose.onNodeWithTag("weather-selected-details").assertTextContains("Gusts 35 km/h", substring = true)
        compose.onNodeWithTag("weather-selected-details").assertTextContains("2500 m", substring = true)
        compose.onNodeWithTag("weather-selected-details").assertTextContains("4.0 km", substring = true)
        compose.onNodeWithTag("weather-day-part-morning").assertDoesNotExist()
        compose.onNodeWithTag("weather-day-$day").performScrollTo().performClick()
        compose.onNodeWithTag("weather-day-part-morning").assertTextContains("8°", substring = true)
        compose.onNodeWithTag("weather-day-part-morning").assertTextContains("60%", substring = true)
        compose.onNodeWithTag("weather-day-part-morning").assertTextContains("Rain")
        compose.onNodeWithTag("weather-day-$day").performClick()
        compose.onNodeWithTag("weather-day-part-morning").assertDoesNotExist()
    }

    @Test
    fun cachedForecastStaysVisibleDuringRefreshAndHeaderActionsUseExistingCallbacks() {
        var refresh = false
        val fixture = testForecast()
        val lakeside = fixture.copy(location = fixture.location.copy(label = "Lakeside"))
        val weather = mutableStateOf(RouteWeatherUiState(forecast = lakeside, isCached = true, isStale = true))
        var choose = 0
        var back = 0
        compose.setContent {
            MaterialTheme {
                RouteWeatherScreen(
                    state = RouteWeatherScreenState("Lakeside", weather.value),
                    onBack = { back++ },
                    sourceControls = WeatherSourceControls(onChoose = { if (it == WeatherSource.MAP) choose++ }),
                    onLoadWeather = {
                        refresh = it
                        weather.value = weather.value.copy(isLoading = true)
                    },
                )
            }
        }
        // The icon before the height reads as its word.
        compose.onNodeWithText("Lakeside · Elevation\u00A01500 m").assertExists()
        compose.onNodeWithText("Updated", substring = true).assertExists()
        compose.onNodeWithText("Cached", substring = true).assertExists()
        compose.onNodeWithText("Saved forecast, couldn't update.").assertExists()
        compose.onNodeWithContentDescription("Refresh weather").performClick()
        compose.onNodeWithText("Loading forecast…").assertExists()
        compose.onNodeWithTag("weather-current").assertExists()
        compose.onNodeWithContentDescription("Refresh weather").assertIsNotEnabled()
        compose.onNodeWithText("Route").assertDoesNotExist()
        compose.onNodeWithText("Map").performClick()
        compose.runOnIdle {
            assertEquals(true, refresh)
            assertEquals(1, choose)
            assertEquals(0, back)
        }
    }

    @Test
    fun headerGearOpensTheWeatherSettingsSheet() {
        compose.setContent {
            MaterialTheme {
                RouteWeatherScreen(
                    state = RouteWeatherScreenState("Lakeside", RouteWeatherUiState(forecast = testForecast())),
                    onBack = {},
                    sourceControls = WeatherSourceControls(onChoose = {}),
                    onLoadWeather = {},
                )
            }
        }
        compose.onNodeWithContentDescription("Weather settings").performClick()
        compose.onNodeWithText("Weather settings").assertIsDisplayed()
        compose.onNodeWithText("Weather forecast", substring = true).assertIsDisplayed()
    }

    @Test
    fun weatherOffersHereAndMapOnly() {
        var current = 0
        var selected = 0
        compose.setContent {
            MaterialTheme {
                RouteWeatherScreen(
                    RouteWeatherScreenState(null, RouteWeatherUiState()),
                    onBack = {},
                    sourceControls =
                        WeatherSourceControls(onChoose = { source ->
                            when (source) {
                                WeatherSource.HERE -> current++
                                WeatherSource.MAP -> selected++
                                WeatherSource.SEARCH -> Unit
                            }
                        }),
                    onLoadWeather = {},
                )
            }
        }
        compose.onNodeWithText("Route").assertDoesNotExist()
        compose.onNodeWithText("Here").performClick()
        compose.onNodeWithText("Map").performClick()
        compose.runOnIdle {
            assertEquals(1, current)
            assertEquals(1, selected)
        }
    }

    @Test
    fun selectedLocationUsesGenericWeatherLabelsAndCanRefresh() {
        var refresh = false
        compose.setContent {
            MaterialTheme {
                RouteWeatherScreen(
                    RouteWeatherScreenState(
                        "Selected location",
                        RouteWeatherUiState(
                            forecast =
                                testForecast().copy(
                                    location = WeatherForecastLocation(45.0, 6.0, null, "Selected location"),
                                ),
                        ),
                    ),
                    {},
                    WeatherSourceControls(onChoose = {}),
                    { refresh = it },
                )
            }
        }
        compose.onNodeWithText("45.0000, 6.0000").assertExists()
        compose.onNodeWithContentDescription("Refresh weather").performClick()
        compose.runOnIdle { assertEquals(true, refresh) }
    }

    @Test
    fun aNamedGenericPointShowsItsTownNextToTheCoordinates() {
        compose.setContent {
            MaterialTheme {
                RouteWeatherScreen(
                    RouteWeatherScreenState(
                        "Current location",
                        RouteWeatherUiState(
                            forecast =
                                testForecast().copy(
                                    location =
                                        WeatherForecastLocation(45.0, 6.0, null, "Current location", "Annecy"),
                                ),
                        ),
                    ),
                    {},
                    WeatherSourceControls(onChoose = {}),
                    {},
                )
            }
        }
        compose.onNodeWithText("Annecy · 45.0000, 6.0000", substring = true).assertExists()
    }

    @Test
    fun tappingAHistoryEntryShowsItsOriginalForecastDates() {
        val fixture = testForecast()
        val snapshot =
            fixture.copy(
                location = fixture.location.copy(label = "Lakeside"),
                fetchedAtEpochMillis = Instant.parse("2023-08-05T08:30:00Z").toEpochMilli(),
                hourly = fixture.hourly.map { it.copy(timeIso8601 = "2023-08-05T09:00") },
                daily = fixture.daily.map { it.copy(date = "2023-08-06") },
            )
        val selected = mutableStateOf<WeatherForecast?>(null)
        compose.setContent {
            MaterialTheme {
                RouteWeatherScreen(
                    state =
                        RouteWeatherScreenState(
                            placeLabel = selected.value?.location?.label,
                            weather = RouteWeatherUiState(forecast = selected.value, isCached = true),
                            isSavedSnapshot = selected.value != null,
                            savedForecasts = listOf(snapshot),
                        ),
                    onBack = {},
                    sourceControls = WeatherSourceControls(onChoose = {}),
                    onLoadWeather = {},
                    historyActions = WeatherHistoryActions(onOpen = { selected.value = it }),
                )
            }
        }
        compose.onNodeWithText("History").performClick()
        compose.onNodeWithText("Lakeside").performClick()
        compose.onNodeWithText("Saved forecast", substring = true).assertExists()
        compose.onNodeWithTag("weather-hour-2023-08-05T09:00").assertExists()
        compose.onNodeWithTag("weather-day-2023-08-06").assertExists()
        compose.onNodeWithText("Now").assertDoesNotExist()
        compose.onNodeWithText("Tomorrow").assertDoesNotExist()
    }

    @Test
    fun clearingHistoryAsksFirstAndCancelKeepsIt() {
        var cleared = 0
        compose.setContent {
            MaterialTheme {
                RouteWeatherScreen(
                    state =
                        RouteWeatherScreenState(
                            placeLabel = null,
                            weather = RouteWeatherUiState(),
                            savedForecasts = listOf(testForecast()),
                        ),
                    onBack = {},
                    sourceControls = WeatherSourceControls(onChoose = {}),
                    onLoadWeather = {},
                    historyActions = WeatherHistoryActions(onClear = { cleared++ }),
                )
            }
        }
        compose.onNodeWithText("History").performClick()
        compose.onNodeWithText("Clear history").performClick()
        compose.onNodeWithText("Clear weather history?").assertExists()
        compose.onNodeWithText("Cancel").performClick()
        compose.runOnIdle { assertEquals(0, cleared) }
        compose.onNodeWithText("History").performClick()
        compose.onNodeWithText("Clear history").performClick()
        compose.onNodeWithText("Clear").performClick()
        compose.onNodeWithText("Clear weather history?").assertDoesNotExist()
        compose.runOnIdle { assertEquals(1, cleared) }
    }

    @Test
    fun choosingAMapCentreOrCancellingUsesTheSelectionCallbacks() {
        var selected = 0
        var cancelled = 0
        compose.setContent {
            MaterialTheme {
                Box { WeatherMapSelectionCard(onUseCenter = { selected++ }, onCancel = { cancelled++ }) }
            }
        }
        compose.onNodeWithText("Use map centre").performClick()
        compose.onNodeWithContentDescription("Close").performClick()
        compose.runOnIdle {
            assertEquals(1, selected)
            assertEquals(1, cancelled)
        }
    }

    private fun testForecast(): WeatherForecast {
        val tomorrow = LocalDate.now(ZoneOffset.UTC).plusDays(1).toString()
        return WeatherForecast(
            location = WeatherForecastLocation(45.0, 6.0, 1500.0, "Route start"),
            fetchedAtEpochMillis = System.currentTimeMillis(),
            current = WeatherCurrentConditions(12.0, 10.0, 2, 10.0, 20.0),
            nextHour = null,
            hourly =
                listOf(
                    WeatherHourlyOutlook(
                        60.0,
                        1.5,
                        61,
                        14.0,
                        35.0,
                        4000.0,
                        2500.0,
                        "${tomorrow}T08:00",
                        8.0,
                        5.0,
                    ),
                ),
            daily =
                listOf(
                    WeatherDailyOutlook(
                        tomorrow,
                        61,
                        4.0,
                        14.0,
                        80.0,
                        5.0,
                        50.0,
                        "${tomorrow}T07:30",
                        "${tomorrow}T18:30",
                    ),
                ),
            timeZoneId = "UTC",
        )
    }
}
