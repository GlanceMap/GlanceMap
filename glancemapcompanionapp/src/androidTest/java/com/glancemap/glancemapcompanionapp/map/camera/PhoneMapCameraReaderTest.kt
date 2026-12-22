package com.glancemap.glancemapcompanionapp.map.camera

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.map.defaultPhoneMapCamera
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneMapCameraReaderTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun aMovingMapComposesOnlyThePartThatDrawsTheCamera() {
        val state = mutableStateOf(PhoneMapCameraState(defaultPhoneMapCamera))
        var screenCompositions = 0
        composeRule.setContent {
            val camera = rememberPhoneMapCameraReader(state)
            val publisher = rememberPhoneMapCameraPublisher(state)
            SideEffect { screenCompositions += 1 }
            Text(publisher.name)
            ZoomText(camera)
        }
        composeRule.waitForIdle()

        for (zoom in 1..10) {
            composeRule.runOnIdle {
                val moved = defaultPhoneMapCamera.copy(zoom = zoom.toDouble())
                state.value = state.value.copy(camera = moved)
            }
            composeRule.onNodeWithText("zoom ${zoom.toDouble()}").assertIsDisplayed()
        }
        composeRule.runOnIdle { assertEquals(1, screenCompositions) }

        composeRule.runOnIdle { state.value = state.value.beginInput(PhoneMapCameraRenderer.COMPARISON) }
        composeRule.onNodeWithText("COMPARISON").assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(2, screenCompositions) }
    }
}

@Composable
private fun ZoomText(camera: () -> PhoneMapCameraSnapshot) {
    Text("zoom ${camera().zoom}")
}
