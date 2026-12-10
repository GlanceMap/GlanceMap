package com.glancemap.glancemapcompanionapp.map.recording

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.controls.PHONE_MAP_FULLSCREEN_BUTTON_OFFSET
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapFullscreenButton
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapFullscreenState
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapModeButton
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceMessage
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceSessionStore
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceUiState
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.tools.MapToolPanelState
import com.glancemap.glancemapcompanionapp.map.tools.MapToolScaffold
import com.glancemap.glancemapcompanionapp.map.tools.MapToolScaffoldActions
import com.glancemap.glancemapcompanionapp.map.tools.MapToolScaffoldState
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import com.glancemap.glancemapcompanionapp.map.tools.mapToolLauncherHeight
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.guidance.buildTrailGuidanceSession
import com.glancemap.trailcore.guidance.computeTrailGuidanceState
import com.glancemap.trailcore.profile.TrailPoint
import com.glancemap.trailcore.recording.RecordingSessionLifecycleState
import com.glancemap.trailcore.recording.RecordingSessionPhase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneRecordingQuickControlLayoutTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()
    private val originalRecording = PhoneRecordingSessionStore.state.value
    private val originalGuidance = PhoneGuidanceSessionStore.state.value

    @After
    fun restoreRecording() {
        PhoneRecordingSessionStore.publish(originalRecording)
        PhoneGuidanceSessionStore.publish(originalGuidance)
    }

    @Test
    fun chipStaysRightOfRecenterWithPauseBeforeTheTime() {
        publishRecording(RecordingSessionPhase.RECORDING)
        var recenterTaps = 0
        var panelTaps = 0
        showMap(onRecenter = { recenterTaps++ }, onOpenRecording = { panelTaps++ })
        assertClearOfRecenter()
        val chip = bounds("phone-recording-quick-control")
        val pause = bounds("phone-recording-pause-resume")
        assertTrue(pause.left >= chip.left && pause.right < chip.center.x + chip.width / 4)
        compose.onNodeWithContentDescription(label(R.string.phone_rec_pause)).assertIsDisplayed()
        compose.onNodeWithTag("recenter").performClick()
        compose
            .onNodeWithTag("phone-recording-quick-control")
            .performTouchInput { click(centerRight - Offset(20f, 0f)) }
        compose.runOnIdle {
            assertEquals(1, recenterTaps)
            assertEquals(1, panelTaps)
        }
    }

    @Test
    fun pauseAndResumeActAtOnceWithoutOpeningThePanel() {
        publishRecording(RecordingSessionPhase.RECORDING)
        val requests = mutableListOf<Boolean>()
        var panelTaps = 0
        compose.setContent {
            MaterialTheme {
                PhoneRecordingQuickControl({ panelTaps++ }, onPauseOrResume = { paused -> requests += paused })
            }
        }
        compose.onNodeWithTag("phone-recording-pause-resume").performClick()
        compose.runOnIdle { publishRecording(RecordingSessionPhase.PAUSED, autoPaused = true) }
        compose.onNodeWithContentDescription(label(R.string.phone_rec_resume)).assertIsDisplayed()
        compose.onNodeWithTag("phone-recording-pause-resume").performClick()
        compose.runOnIdle {
            assertEquals(listOf(false, true), requests)
            assertEquals(0, panelTaps)
        }
    }

    @Test
    fun chipMovesAboveTheFullScreenButtonInAndOutOfFullScreen() {
        publishRecording(RecordingSessionPhase.RECORDING)
        val fullscreen = mutableStateOf(false)
        showMap(onRecenter = {}, fullscreen = fullscreen, mapWidth = 360.dp)
        listOf(false, true, false).forEach { active ->
            compose.runOnIdle { assertEquals(active, fullscreen.value) }
            val chip = bounds("phone-recording-quick-control")
            assertTrue(chip.bottom <= bounds("map-fullscreen-button").top)
            assertTrue(chip.right <= bounds("map").right)
            compose.onNodeWithTag("map-fullscreen-button").performClick()
        }
    }

    @Test
    fun guidanceAndRecordingKeepRecenterClearWhenEitherSideExpands() {
        val guidance = guidanceFixture()
        publishRecording(RecordingSessionPhase.RECORDING)
        PhoneGuidanceSessionStore.publish(guidance)
        var recenterTaps = 0
        showMap(onRecenter = { recenterTaps++ })
        assertOppositeSides()
        compose.onNodeWithContentDescription(label(R.string.phone_guidance_expand_controls)).performClick()
        assertOppositeSides()
        assertGuidanceButtonsFit(R.string.common_action_pause)
        compose.onNodeWithTag("recenter").performClick()
        compose.runOnIdle { assertEquals(1, recenterTaps) }
        compose.onNodeWithTag("phone-recording-pause-resume").assertIsDisplayed()
        compose.runOnIdle { PhoneGuidanceSessionStore.publish(guidance.copy(paused = true)) }
        compose.onNodeWithContentDescription(label(R.string.phone_guidance_expand_controls)).performClick()
        assertOppositeSides()
        assertGuidanceButtonsFit(R.string.common_action_resume)
    }

    private fun publishRecording(
        phase: RecordingSessionPhase,
        autoPaused: Boolean = false,
    ) {
        PhoneGuidanceSessionStore.publish(PhoneGuidanceUiState())
        PhoneRecordingSessionStore.publish(
            PhoneRecordingUiState(session = RecordingSessionLifecycleState(phase = phase, autoPaused = autoPaused)),
        )
    }

    private fun bounds(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

    private fun assertOppositeSides() {
        assertClearOfRecenter()
        val guidance = compose.onNodeWithTag("phone-guidance-quick-control").fetchSemanticsNode().boundsInRoot
        val recenter = compose.onNodeWithTag("recenter").fetchSemanticsNode().boundsInRoot
        val map = compose.onNodeWithTag("map").fetchSemanticsNode().boundsInRoot
        assertTrue(guidance.left >= map.left)
        // The expanded card must stay inside the map instead of being cut off at the top.
        assertTrue(guidance.top >= map.top)
        assertTrue(guidance.right < recenter.left)
        assertEquals(recenter.bottom, guidance.bottom, 1f)
    }

    private fun assertGuidanceButtonsFit(pauseOrResume: Int) {
        val guidance = compose.onNodeWithTag("phone-guidance-quick-control").fetchSemanticsNode().boundsInRoot
        listOf(pauseOrResume, R.string.phone_guidance_end).forEach { text ->
            val button =
                compose
                    .onNode(
                        hasContentDescription(label(text)) and hasClickAction() and
                            hasAnyAncestor(hasTestTag("phone-guidance-quick-control")),
                    ).fetchSemanticsNode()
                    .boundsInRoot
            assertTrue(button.left >= guidance.left && button.right <= guidance.right)
        }
    }

    private fun guidanceFixture(): PhoneGuidanceUiState {
        val start = GeoPoint(46.0, 11.0)
        val session =
            buildTrailGuidanceSession(
                trackId = "forest-loop",
                trackTitle = "Forest loop",
                trackPoints = listOf(TrailPoint(start), TrailPoint(GeoPoint(46.0, 11.01))),
                startReached = true,
            )
        return PhoneGuidanceUiState(
            session = session,
            guidance =
                computeTrailGuidanceState(session, start).copy(
                    distanceToInstructionMeters = 350.0,
                    distanceRemainingMeters = 2000.0,
                    estimatedRemainingSeconds = 1200L,
                ),
            message = PhoneGuidanceMessage.ACTIVE,
        )
    }

    private fun showMap(
        onRecenter: () -> Unit,
        onOpenRecording: () -> Unit = {},
        fullscreen: MutableState<Boolean>? = null,
        mapWidth: Dp = 320.dp,
    ) {
        compose.setContent {
            MaterialTheme {
                Box(Modifier.width(mapWidth).fillMaxHeight()) {
                    MapToolScaffold(
                        presentation =
                            MapToolScaffoldState(MapToolPanelState(), toolbarVisible = fullscreen?.value != true),
                        actions = noOpActions().copy(onOpenRecording = onOpenRecording),
                        panelContent = { _, _, _ -> },
                        mapContent = {
                            Box(Modifier.fillMaxSize().testTag("map")) {
                                if (fullscreen != null) {
                                    val toolbarHeight = if (fullscreen.value) 0.dp else mapToolLauncherHeight
                                    val insets = if (fullscreen.value) Modifier.navigationBarsPadding() else Modifier
                                    PhoneMapFullscreenButton(
                                        state = remember { fullscreenState(fullscreen) },
                                        modifier =
                                            Modifier
                                                .align(Alignment.BottomCenter)
                                                .then(insets)
                                                .padding(bottom = toolbarHeight + 8.dp)
                                                .offset(x = PHONE_MAP_FULLSCREEN_BUTTON_OFFSET),
                                    )
                                    return@Box
                                }
                                PhoneMapModeButton(
                                    mode = PhoneMapMode(),
                                    onClick = onRecenter,
                                    autoRecenterEnabled = false,
                                    onToggleAutoRecenter = {},
                                    modifier =
                                        Modifier
                                            .align(Alignment.BottomCenter)
                                            .padding(bottom = mapToolLauncherHeight + 8.dp)
                                            .testTag("recenter"),
                                )
                            }
                        },
                    )
                }
            }
        }
    }

    private fun fullscreenState(hidden: MutableState<Boolean>) =
        PhoneMapFullscreenState(
            hidden = hidden,
            ui = mutableStateOf(PhoneMapUiState()),
            settings = mutableStateOf(PhoneMapSettings(fullscreenButtonEnabled = true)),
        )

    private fun assertClearOfRecenter() {
        val recording = compose.onNodeWithTag("phone-recording-quick-control").fetchSemanticsNode().boundsInRoot
        val recenter = compose.onNodeWithTag("recenter").fetchSemanticsNode().boundsInRoot
        val map = compose.onNodeWithTag("map").fetchSemanticsNode().boundsInRoot
        assertTrue(recording.left > recenter.right)
        assertTrue(recording.right <= map.right)
        assertEquals(recenter.bottom, recording.bottom, 1f)
    }

    private fun label(resource: Int) = compose.activity.getString(resource)

    private fun noOpActions() =
        MapToolScaffoldActions(
            onToolSelected = {},
            onToggleLauncher = {},
            onAddPoi = {},
            onOpenRecording = {},
            onOpenGpxTools = {},
            onCycleSize = {},
            onResize = {},
            onResizeFinished = {},
            onBack = {},
            onClose = {},
            onFeatureSettings = {},
        )
}
