package com.glancemap.glancemapcompanionapp.hike

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneHikePlanHeaderTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun aLongDepartureOnATripDayLeavesEveryButtonItsSizeOnANarrowPhone() {
        composeRule.setContent {
            MaterialTheme {
                // A 360 dp phone less the panel's side padding.
                Box(Modifier.width(336.dp).testTag("row")) {
                    PhoneHikePlanHeader(
                        PhoneHikeHeaderInfo(
                            departureLabel = "Dec 21, 08:00",
                            finishLabel = "14:18",
                            durationLabel = "6 h 19 min",
                            weatherLoaded = true,
                            weatherLoading = false,
                            weatherUpdatedLabel = "23:35",
                            start = PhoneHikeStartState.READY,
                        ),
                        PhoneHikeHeaderActions({}, {}, {}, onAllDays = {}),
                    ) { PhoneHikeActivityMenu(PhoneActivityProfile.HIKE, "", null, {}, {}) }
                }
            }
        }

        composeRule.onNodeWithTag("hike-trip-back").assertWidthIsEqualTo(32.dp)
        composeRule.onNodeWithTag("hike-refresh-weather").assertWidthIsEqualTo(48.dp)
        composeRule.onNodeWithTag("hike-start-guidance").assertWidthIsEqualTo(40.dp)
        composeRule.onNodeWithTag("hike-activity-menu").assertWidthIsEqualTo(32.dp)
        val row = composeRule.onNodeWithTag("row").getUnclippedBoundsInRoot()
        val menu = composeRule.onNodeWithTag("hike-activity-menu").getUnclippedBoundsInRoot()
        assertTrue(menu.right <= row.right)
    }
}
