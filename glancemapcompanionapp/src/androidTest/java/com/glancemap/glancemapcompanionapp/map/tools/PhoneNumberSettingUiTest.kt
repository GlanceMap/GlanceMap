package com.glancemap.glancemapcompanionapp.map.tools

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneNumberSettingUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun stepsAndTypedValuesSaveAndOutOfRangeTextShowsTheRange() {
        var saved by mutableFloatStateOf(4.5f)
        val spec = PhoneNumberSpec(unit = "km/h", step = 0.5f, range = 0.4f..60f, decimals = 1)
        composeRule.setContent {
            MaterialTheme { PhoneNumberSetting("Flat speed", saved, spec, onChange = { saved = it }) }
        }
        val text = composeRule.activity
        composeRule
            .onNodeWithContentDescription(text.getString(R.string.map_tools_number_increase, "Flat speed"))
            .performClick()
        composeRule.runOnIdle { assertEquals(5f, saved, 0.0001f) }

        val field = composeRule.onNodeWithTag("number-field:Flat speed")
        field.performTextReplacement("3,2")
        composeRule.runOnIdle { assertEquals(3.2f, saved, 0.0001f) }

        field.performTextReplacement("90")
        composeRule.runOnIdle { assertEquals(3.2f, saved, 0.0001f) }
        composeRule
            .onNodeWithText(text.getString(R.string.map_tools_number_range, "0.4", "60.0", "km/h"))
            .assertExists()

        composeRule
            .onNodeWithContentDescription(text.getString(R.string.map_tools_number_decrease, "Flat speed"))
            .performClick()
        composeRule.runOnIdle { assertEquals(2.7f, saved, 0.0001f) }
    }
}
