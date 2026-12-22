package com.glancemap.glancemapcompanionapp.map.gestures

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.map.defaultPhoneMapCamera
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingQuickControl
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingSessionStore
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingUiState
import com.glancemap.glancemapcompanionapp.map.search.PhoneMapSearchActions
import com.glancemap.glancemapcompanionapp.map.search.PhoneMapSearchControl
import com.glancemap.glancemapcompanionapp.map.search.PhoneMapSearchControlState
import com.glancemap.glancemapcompanionapp.map.search.PhoneMapSearchUiState
import com.glancemap.trailcore.recording.RecordingSessionLifecycleState
import com.glancemap.trailcore.recording.RecordingSessionPhase
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** A tap that just misses a floating button must not count as a map tap. */
@RunWith(AndroidJUnit4::class)
class PhoneMapGuardedButtonsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()
    private val originalRecording = PhoneRecordingSessionStore.state.value
    private lateinit var guard: PhoneMapTapGuard

    @After
    fun restoreRecording() = PhoneRecordingSessionStore.publish(originalRecording)

    @Test
    fun missedRecordingChipIsGuardedOnlyWhileItShows() {
        publishRecording(RecordingSessionPhase.RECORDING)
        showMap { PhoneRecordingQuickControl(onOpenRecording = {}) }
        val beside = besideButton("phone-recording-quick-control")

        assertTrue(guardedAt(beside))
        assertFalse(guardedAt(Offset(5f, 5f)))

        compose.runOnIdle { publishRecording(RecordingSessionPhase.IDLE) }
        assertFalse(guardedAt(beside))
    }

    @Test
    fun missedSearchButtonIsGuarded() {
        val search = PhoneMapSearchControlState(PhoneMapSearchUiState(), false, { defaultPhoneMapCamera }, true)
        showMap { PhoneMapSearchControl(search, PhoneMapSearchActions({}, {}, {}, {}, {}, {}), Modifier.size(200.dp)) }

        assertTrue(guardedAt(besideButton("map-search-open")))
    }

    private fun showMap(button: @Composable () -> Unit) =
        compose.setContent {
            MaterialTheme {
                guard = rememberPhoneMapTapGuard()
                CompositionLocalProvider(LocalPhoneMapGuardedBounds provides guard::updateGuardedBounds) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Box(Modifier.fillMaxSize().observePhoneMapTouchDowns(guard).testTag("map"))
                        button()
                    }
                }
            }
        }

    /** 10dp left of the button: outside it, within its guarded ring. */
    private fun besideButton(tag: String): Offset {
        val button = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
        return Offset(button.left - with(compose.density) { 10.dp.toPx() }, button.center.y)
    }

    private fun guardedAt(root: Offset): Boolean {
        val map = compose.onNodeWithTag("map").fetchSemanticsNode().boundsInRoot
        compose.onNodeWithTag("map").performTouchInput { click(root - map.topLeft) }
        return compose.runOnIdle { guard.isLastTouchGuarded() }
    }

    private fun publishRecording(phase: RecordingSessionPhase) =
        PhoneRecordingSessionStore.publish(
            PhoneRecordingUiState(session = RecordingSessionLifecycleState(phase = phase)),
        )
}
