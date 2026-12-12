package com.glancemap.glancemapcompanionapp.routes

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.ui.theme.GlanceMapTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TripDayFinishButtonTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun finishDayTurnsIntoDayDoneAndATapReopensIt() {
        var completed by mutableStateOf(false)
        var clicks = 0
        composeRule.setContent {
            GlanceMapTheme {
                TripDayFinishButton(dayNumber = 3, completed = completed, onClick = {
                    clicks++
                    completed = !completed
                })
            }
        }

        composeRule.onNodeWithText(text(R.string.trip_day_finish)).assertIsDisplayed()
        composeRule
            .onNodeWithContentDescription(text(R.string.trip_day_finish_description, 3))
            .performClick()

        composeRule.onNodeWithText(text(R.string.trip_day_finished, 3)).assertIsDisplayed()
        composeRule
            .onNodeWithContentDescription(text(R.string.trip_day_finished_description, 3))
            .performClick()

        composeRule.onNodeWithText(text(R.string.trip_day_finish)).assertIsDisplayed()
        assertEquals(2, clicks)
    }

    private fun text(
        id: Int,
        vararg args: Any,
    ): String = composeRule.activity.getString(id, *args)
}
