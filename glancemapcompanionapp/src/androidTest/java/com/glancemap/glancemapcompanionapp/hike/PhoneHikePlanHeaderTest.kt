package com.glancemap.glancemapcompanionapp.hike

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        showTripDay("Dec 21, 08:00")

        composeRule.onNodeWithTag("hike-trip-back").assertWidthIsEqualTo(32.dp)
        composeRule.onNodeWithTag("hike-play-activity").assertWidthIsEqualTo(40.dp)
        composeRule.onNodeWithTag("hike-start-guidance").assertWidthIsEqualTo(40.dp)
        composeRule.onNodeWithTag("hike-activity-switch").assertWidthIsEqualTo(44.dp)
        val row = composeRule.onNodeWithTag("row").getUnclippedBoundsInRoot()
        val menu = composeRule.onNodeWithTag("hike-activity-switch").getUnclippedBoundsInRoot()
        assertTrue(menu.right <= row.right)
        assertTimesAreWhole()
    }

    @Test
    fun playSitsLeftOfNavigate() {
        showTripDay("08:00")

        val play = composeRule.onNodeWithTag("hike-play-activity").getUnclippedBoundsInRoot()
        val navigate = composeRule.onNodeWithTag("hike-start-guidance").getUnclippedBoundsInRoot()
        assertTrue(play.right <= navigate.left)
        assertEquals(play.top, navigate.top)
        assertTimesAreWhole()
    }

    /** Departure, walking time and arrival are each shown whole, none squeezed to a sliver. */
    private fun assertTimesAreWhole() {
        listOf("hike-departure", "hike-duration", "hike-arrival").forEach { tag ->
            val layouts = mutableListOf<TextLayoutResult>()
            composeRule
                .onNodeWithTag(tag)
                .fetchSemanticsNode()
                .config[SemanticsActions.GetTextLayoutResult]
                .action
                ?.invoke(layouts)
            assertFalse("$tag is cut off", layouts.single().hasVisualOverflow)
        }
    }

    private fun showTripDay(departure: String) {
        composeRule.setContent {
            MaterialTheme {
                // A 360 dp phone less the panel's side padding.
                Box(Modifier.width(336.dp).testTag("row")) {
                    PhoneHikePlanHeader(
                        PhoneHikeHeaderInfo(
                            departureLabel = departure,
                            finishLabel = "14:18",
                            durationLabel = "6 h 19 min",
                            weatherLoaded = true,
                            weatherLoading = false,
                            weatherUpdatedLabel = "23:35",
                            start = PhoneHikeStartState.READY,
                        ),
                        PhoneHikeHeaderActions({}, {}, {}, onAllDays = {}),
                        play = { ActivityPlaybackPlayButton(null) {} },
                    ) { PhoneHikeActivitySwitch(PhoneActivityProfile.HIKE, "", {}) }
                }
            }
        }
    }
}
