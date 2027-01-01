package com.glancemap.glancemapcompanionapp.map.recording

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.compass.PhoneSensorCapabilities
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsGeneralState
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneRecordingSettingsSectionsUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()
    private val originalRecording = PhoneRecordingSessionStore.state.value
    private val originalSettings = PhoneRecordingSettingsState.state.value

    @After
    fun restoreState() {
        PhoneRecordingSessionStore.publish(originalRecording)
        PhoneRecordingSettingsState.publish(originalSettings)
    }

    @Test
    fun recordingPanelShowsTheDashboardAndLeavesSettingsToGeneralSettings() {
        PhoneRecordingSessionStore.publish(PhoneRecordingUiState())
        compose.setContent {
            MaterialTheme {
                PhoneRecordingPanel(
                    general =
                        MapToolsGeneralState(
                            sensorCapabilities =
                                PhoneSensorCapabilities(
                                    gpsAvailable = true,
                                    compassFeatureAvailable = false,
                                    headingSensorAvailable = false,
                                    rotationVectorAvailable = false,
                                    accelerometerAvailable = false,
                                    magnetometerAvailable = false,
                                    gyroscopeAvailable = false,
                                    barometerAvailable = true,
                                    stepDetectorAvailable = false,
                                    stepCounterAvailable = true,
                                ),
                        ),
                )
            }
        }

        compose.onNodeWithText(label(R.string.phone_rec_status_idle)).assertIsDisplayed()
        compose.onNodeWithTag("recording-live-statistics").assertExists()
        compose.onNodeWithText(label(R.string.phone_profile_title)).assertDoesNotExist()
        compose.onNode(hasText("Progress vibration:", substring = true)).assertDoesNotExist()
        compose.onNode(hasText("Auto-pause", substring = true)).assertDoesNotExist()
    }

    private fun label(resource: Int) = compose.activity.getString(resource)
}
