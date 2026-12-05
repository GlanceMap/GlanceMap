package com.glancemap.glancemapcompanionapp.map

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapNoticeActions
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapNoticeState
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapNotices
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapError
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneMapNoticesTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun offlineNoticeTakesPriorityThenLocationThenHike() {
        var offlineError by mutableStateOf<PhoneOfflineMapError?>(PhoneOfflineMapError.INVALID)
        var locationMessage by mutableStateOf<Int?>(R.string.map_location_outside_offline_map)
        val hikeMessage = R.string.map_auto_center_disabled

        composeRule.setContent {
            Box {
                PhoneMapNotices(
                    state = PhoneMapNoticeState(offlineError, false, emptyList(), locationMessage, hikeMessage),
                    actions =
                        PhoneMapNoticeActions(
                            onDismissOffline = { offlineError = null },
                            onDismissRenderErrors = {},
                            onDismissLocation = { locationMessage = null },
                            onDismissHike = {},
                        ),
                )
            }
        }

        val resources = composeRule.activity.resources
        val offlineText = resources.getString(R.string.map_offline_map_invalid)
        val locationText = resources.getString(R.string.map_location_outside_offline_map)
        val hikeText = resources.getString(hikeMessage)
        composeRule.onNodeWithText(offlineText).assertIsDisplayed()
        composeRule.onNodeWithText(locationText).assertDoesNotExist()
        composeRule.onNodeWithText(hikeText).assertDoesNotExist()
        composeRule.runOnIdle { offlineError = null }
        composeRule.onNodeWithText(locationText).assertIsDisplayed()
        composeRule.onNodeWithText(hikeText).assertDoesNotExist()
        composeRule.runOnIdle { locationMessage = null }
        composeRule.onNodeWithText(hikeText).assertIsDisplayed()
    }
}
