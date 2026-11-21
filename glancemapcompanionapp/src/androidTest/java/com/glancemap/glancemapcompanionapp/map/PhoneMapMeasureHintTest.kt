package com.glancemap.glancemapcompanionapp.map

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.R
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneMapMeasureHintTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()
    private val enabled = mutableStateOf(false)
    private val hasMeasurement = mutableStateOf(false)

    @Test
    fun hintShowsWhenMeasureTurnsOnAndHidesOnceAPointIsPlaced() {
        setContent()
        prompt().assertDoesNotExist()

        composeRule.runOnIdle { enabled.value = true }
        prompt().assertExists()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.map_measure_hint)).assertExists()

        composeRule.runOnIdle { hasMeasurement.value = true }
        prompt().assertDoesNotExist()
        composeRule.runOnIdle { hasMeasurement.value = false }
        prompt().assertDoesNotExist()
    }

    @Test
    fun gotItDismissesUntilMeasureIsTurnedOnAgainAndCancelTurnsItOff() {
        enabled.value = true
        setContent()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.map_measure_hint_got_it)).performClick()
        prompt().assertDoesNotExist()

        composeRule.runOnIdle { enabled.value = false }
        composeRule.runOnIdle { enabled.value = true }
        prompt().assertExists()

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.common_action_cancel)).performClick()
        composeRule.runOnIdle { assertFalse(enabled.value) }
        prompt().assertDoesNotExist()
    }

    private fun prompt() = composeRule.onNodeWithTag("map-prompt-card")

    private fun setContent() {
        composeRule.setContent {
            MaterialTheme {
                Box(Modifier.size(360.dp, 640.dp)) {
                    phoneMapMeasureHint(
                        enabled = enabled.value,
                        hasMeasurement = hasMeasurement.value,
                        onTurnOff = { enabled.value = false },
                    )
                }
            }
        }
    }
}
