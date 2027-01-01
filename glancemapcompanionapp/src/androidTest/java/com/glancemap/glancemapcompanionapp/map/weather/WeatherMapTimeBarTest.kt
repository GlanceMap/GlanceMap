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
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.height
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.ZoneOffset
import kotlin.math.roundToInt

@RunWith(AndroidJUnit4::class)
class WeatherMapTimeBarTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<String>()

    @Test
    fun thePickedTimeTheUpdateTimeAndTheButtonsWork() {
        show(barState())
        val resources = compose.activity
        val noon = weatherMapTimeText(NOON, NOON, ZoneOffset.UTC)
        val dry = resources.getString(R.string.weather_map_dry)
        compose.onNodeWithTag("weather-map-title").assertTextEquals("$noon · $dry")
        val updated = resources.getString(R.string.weather_map_updated, noon)
        compose.onNodeWithTag("weather-map-updated").assertContentDescriptionEquals(updated).assertIsDisplayed()
        compose.onNodeWithTag("weather-map-slider").performSemanticsAction(SemanticsActions.SetProgress) { it(2f) }
        compose.onNodeWithTag("weather-map-refresh").performClick()
        compose.onNodeWithTag("weather-map-close").performClick()
        compose.runOnIdle {
            assertEquals(listOf("time:${NOON + 2 * WEATHER_MAP_QUARTER_SECONDS}", "refresh", "close"), events)
        }
    }

    @Test
    fun whatFallsShowsItsAmount() {
        val rain = WeatherMapCondition(WeatherMapKind.RAIN, 2.4)
        show(barState().copy(condition = rain))
        val amount = requireNotNull(rain.amountText())
        compose.onNodeWithTag("weather-map-amount").assertTextEquals(" · $amount")
        val spoken = SemanticsMatcher("says $amount") { amount in it.config[SemanticsProperties.StateDescription] }
        compose.onNodeWithTag("weather-map-slider").assert(spoken)
    }

    @Test
    fun theBarKeepsItsHeightAndNamesEveryColourWhateverTheWeather() {
        val dry = barState()
        val storm = WeatherMapCondition(WeatherMapKind.STORM, 12.0)
        val states =
            listOf(
                dry,
                dry.copy(condition = storm),
                dry.copy(condition = null, outsideArea = true),
                dry.copy(nowEpochSeconds = NOON + 28 * 3_600L),
                barState(forecast = null, loading = true),
                barState(forecast = null).copy(failure = WeatherMapFailure.UNAVAILABLE),
            )
        val layer = show(dry)
        val heights =
            states.map { state ->
                compose.runOnIdle { layer.bar = state }
                if (state.forecast != null) {
                    WeatherMapKind.entries.forEach { kind ->
                        compose.onNodeWithText(compose.activity.getString(kind.nameRes())).assertIsDisplayed()
                    }
                }
                compose.onNodeWithTag("weather-map-bar").getUnclippedBoundsInRoot().height
            }
        assertEquals("$heights", 1, heights.map { it.value.roundToInt() }.distinct().size)
    }

    @Test
    fun offTheLoadedAreaTheBarSaysSoBesideTheTime() {
        show(barState().copy(condition = null, outsideArea = true))
        val noon = weatherMapTimeText(NOON, NOON, ZoneOffset.UTC)
        val nothing = compose.activity.getString(R.string.weather_map_outside_area)
        compose.onNodeWithTag("weather-map-title").assertTextEquals("$noon · $nothing")
    }

    @Test
    fun loadingWithoutAForecastShowsOnlyTheSentence() {
        show(barState(forecast = null, loading = true))
        compose.onNodeWithTag("weather-map-title").assertIsDisplayed()
        compose.onNodeWithTag("weather-map-slider").assertDoesNotExist()
        compose.onNodeWithTag("weather-map-updated").assertDoesNotExist()
        compose.onNodeWithTag("weather-map-refresh").assertIsNotEnabled()
    }

    private fun show(state: WeatherMapBarState): WeatherMapLayer {
        val layer =
            WeatherMapLayer().apply {
                bar = state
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
        return layer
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

private fun barState(
    forecast: WeatherMapForecast? = dryForecast(),
    loading: Boolean = false,
    nowEpochSeconds: Long = NOON,
) = WeatherMapBarState(
    epochSeconds = NOON,
    condition = WeatherMapCondition.DRY.takeIf { forecast != null },
    forecast = forecast,
    loading = loading,
    failure = null,
    outsideArea = false,
    nowEpochSeconds = nowEpochSeconds,
    zone = ZoneOffset.UTC,
)
