package com.glancemap.glancemapcompanionapp.map.weather

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.ZoneOffset

@RunWith(AndroidJUnit4::class)
class WeatherMapTimeBarTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<String>()

    @Test
    fun theSentenceThePickedTimeAndTheButtonsWork() {
        show(barState())
        val resources = compose.activity
        compose.onNodeWithTag("weather-map-outlook").assertIsDisplayed()
        val noon = weatherMapTimeText(NOON, NOON, ZoneOffset.UTC)
        val dry = resources.getString(R.string.weather_map_dry)
        compose.onNodeWithTag("weather-map-picked").assertTextEquals("$noon · $dry")
        val updated = resources.getString(R.string.weather_map_updated, noon)
        compose.onNodeWithTag("weather-map-updated").assertTextEquals(updated)
        compose.onNodeWithTag("weather-map-slider").performSemanticsAction(SemanticsActions.SetProgress) { it(2f) }
        compose.onNodeWithTag("weather-map-refresh").performClick()
        compose.onNodeWithTag("weather-map-close").performClick()
        compose.runOnIdle {
            assertEquals(listOf("time:${NOON + 2 * WEATHER_MAP_QUARTER_SECONDS}", "refresh", "close"), events)
        }
    }

    @Test
    fun whatFallsShowsItsAmountInPlaceOfTheUpdateTimeAndSnowNamesItsColours() {
        val rain = WeatherMapCondition(WeatherMapKind.RAIN, 2.4)
        show(barState().copy(condition = rain), shapes(WeatherMapKind.RAIN, WeatherMapKind.SNOW))
        val resources = compose.activity
        compose.onNodeWithText(resources.getString(R.string.weather_condition_rain)).assertIsDisplayed()
        compose.onNodeWithText(resources.getString(R.string.weather_condition_snow)).assertIsDisplayed()
        val amount = requireNotNull(rain.amountText())
        compose.onNodeWithTag("weather-map-amount").assertTextEquals(" · $amount")
        val spoken = SemanticsMatcher("says $amount") { amount in it.config[SemanticsProperties.StateDescription] }
        compose.onNodeWithTag("weather-map-slider").assert(spoken)
        compose.onNodeWithTag("weather-map-updated").assertDoesNotExist()
    }

    @Test
    fun anOldForecastKeepsItsAgeBesideTheColours() {
        show(barState(nowEpochSeconds = NOON + 4 * 3_600L), shapes(WeatherMapKind.SNOW))
        val resources = compose.activity
        compose.onNodeWithText(resources.getString(R.string.weather_condition_snow)).assertIsDisplayed()
        compose.onNodeWithTag("weather-map-updated").assertIsDisplayed()
    }

    @Test
    fun loadingWithoutAForecastShowsOnlyTheSentence() {
        show(barState(forecast = null, loading = true))
        compose.onNodeWithTag("weather-map-outlook").assertIsDisplayed()
        compose.onNodeWithTag("weather-map-slider").assertDoesNotExist()
        compose.onNodeWithTag("weather-map-refresh").assertIsNotEnabled()
    }

    private fun show(
        state: WeatherMapBarState,
        shapes: WeatherMapShapes? = null,
    ) {
        val layer =
            WeatherMapLayer().apply {
                bar = state
                this.shapes = shapes
                actions =
                    WeatherMapBarActions(
                        onTimePicked = { events += "time:$it" },
                        onRefresh = { events += "refresh" },
                        onClose = { events += "close" },
                    )
            }
        compose.setContent {
            MaterialTheme { Box(Modifier.fillMaxSize()) { WeatherMapTimeBar(layer, toolbarVisible = true) } }
        }
    }
}

/** 28 December 2026, noon in UTC. */
private const val NOON = 1_798_459_200L

private val grid = WeatherMapGrid(47.0, 11.0, 0.02, 0.02, 2, 2)

private fun dryForecast(frames: Int = 5) =
    WeatherMapForecast(
        grid = grid,
        fetchedAtEpochMillis = NOON * 1_000L,
        firstStampEpochSeconds = NOON + WEATHER_MAP_QUARTER_SECONDS,
        stepSeconds = WEATHER_MAP_QUARTER_SECONDS,
        values =
            WeatherMapValues(
                rates = FloatArray(frames * grid.size),
                kinds = ByteArray(frames * grid.size) { WeatherMapValues.NO_KIND },
            ),
    )

private fun shapes(vararg kinds: WeatherMapKind) =
    WeatherMapShapes(
        key = kinds.joinToString(),
        shapes = kinds.map { WeatherMapShape(it, WeatherMapLevel.LIGHT, emptyList()) },
        area = grid.area,
    )

private fun barState(
    forecast: WeatherMapForecast? = dryForecast(),
    loading: Boolean = false,
    nowEpochSeconds: Long = NOON,
) = WeatherMapBarState(
    onRoute = false,
    outlook = WeatherMapOutlook.Wet(WeatherMapKind.RAIN, NOON + 1_800L, NOON + 3_600L, false).takeIf { forecast != null },
    epochSeconds = NOON,
    condition = WeatherMapCondition.DRY.takeIf { forecast != null },
    forecast = forecast,
    loading = loading,
    failure = null,
    outsideArea = false,
    nowEpochSeconds = nowEpochSeconds,
    zone = ZoneOffset.UTC,
)
