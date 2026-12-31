package com.glancemap.glancemapcompanionapp.livetracking

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LiveTrackingTypedFormTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun rotationKeepsTheTypedFormButNotARequestUnderWay() {
        lateinit var state: LiveTrackingScreenState
        val content: @Composable () -> Unit = { state = rememberLiveTrackingScreenState() }
        compose.setContent(content)
        compose.runOnIdle {
            state.page = LiveTrackingPage.SETUP
            state.group = "Typed group"
            state.participantPassword = "typed placeholder"
            state.alertRecipientInput = "half typed"
            state.isLoginJoinLoading = true
        }

        compose.activityRule.scenario.recreate()
        compose.activityRule.scenario.onActivity { activity -> activity.setContent(content = content) }

        compose.runOnIdle {
            assertEquals(LiveTrackingPage.SETUP, state.page)
            assertEquals("Typed group", state.group)
            assertEquals("typed placeholder", state.participantPassword)
            assertEquals("half typed", state.alertRecipientInput)
            assertFalse(state.isLoginJoinLoading)
        }
    }
}
