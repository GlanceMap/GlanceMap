package com.glancemap.glancemapcompanionapp.map.measure

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.R
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneMapMeasureHintTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()
    private val enabled = mutableStateOf(false)
    private val hasMeasurement = mutableStateOf(false)
    private val hintSeen = mutableStateOf(false)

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
    fun gotItMarksTheHintSeenSoItDoesNotComeBack() {
        enabled.value = true
        setContent()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.map_measure_hint_got_it)).performClick()
        composeRule.runOnIdle { assertTrue(hintSeen.value) }
        prompt().assertDoesNotExist()

        composeRule.runOnIdle { enabled.value = false }
        composeRule.runOnIdle { enabled.value = true }
        prompt().assertDoesNotExist()
    }

    @Test
    fun placingAMeasurementMarksTheHintSeen() {
        enabled.value = true
        setContent()
        composeRule.runOnIdle { hasMeasurement.value = true }
        composeRule.runOnIdle { assertTrue(hintSeen.value) }
    }

    @Test
    fun cancelTurnsMeasureOffAndMarksTheHintSeen() {
        enabled.value = true
        setContent()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.common_action_cancel)).performClick()
        composeRule.runOnIdle {
            assertFalse(enabled.value)
            assertTrue(hintSeen.value)
        }
        prompt().assertDoesNotExist()
    }

    @Test
    fun closeTurnsMeasureOffAndMarksTheHintSeen() {
        enabled.value = true
        setContent()
        composeRule
            .onNodeWithContentDescription(composeRule.activity.getString(R.string.common_action_close))
            .performClick()
        composeRule.runOnIdle {
            assertFalse(enabled.value)
            assertTrue(hintSeen.value)
        }
        prompt().assertDoesNotExist()
    }

    private fun prompt() = composeRule.onNodeWithText(composeRule.activity.getString(R.string.map_measure_hint_title))

    private fun setContent() {
        composeRule.setContent {
            MaterialTheme {
                Box(Modifier.size(360.dp, 640.dp)) {
                    PhoneMapMeasureHint(
                        enabled = enabled.value,
                        hasMeasurement = hasMeasurement.value,
                        hintSeen = hintSeen.value,
                        onHintSeen = { hintSeen.value = true },
                        onTurnOff = { enabled.value = false },
                    )
                }
            }
        }
    }
}
