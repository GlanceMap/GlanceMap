package com.glancemap.glancemapcompanionapp.map.controls

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettingsPreferences
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import kotlinx.coroutines.delay

/**
 * Full screen hides the map controls, like the watch's map focus mode, keeping the attribution and the controls
 * chosen in its settings (the centre/mode button by default). It owns the screen's hidden-toolbar slot. The Layers
 * header button enters it, closing the open tool panel; full screen always shows the map button below the zoom
 * buttons, and only a tap on that button leaves it, so map taps keep their normal job. A long press on the map
 * button switches auto mode, which enters full screen after the map was left untouched for the chosen delay.
 */
@Stable
internal class PhoneMapFullscreenState(
    private val hidden: MutableState<Boolean>,
    private val ui: MutableState<PhoneMapUiState>,
    private val settings: MutableState<PhoneMapSettings> = mutableStateOf(PhoneMapSettings()),
    private val saveSettings: (PhoneMapSettings) -> PhoneMapSettings = { it },
) {
    /** Bumped by every touch on the map, so the auto-mode timer restarts. */
    var interaction by mutableLongStateOf(0L)
        private set

    val active: Boolean get() = hidden.value

    val autoOn: Boolean get() = settings.value.fullscreenAutoEnabled

    /** Full screen always shows the button, so there is a way out; outside it, auto mode needs it. */
    val buttonShown: Boolean get() = active || autoOn

    fun enter() {
        ui.value = ui.value.closeTool().copy(toolLauncherExpanded = false)
        hidden.value = true
    }

    /** A tap on the map button. */
    fun toggle() = if (active) exit() else enter()

    /** A long press on the map button. It leaves full screen as it is; the idle timer starts from here. */
    fun toggleAuto() {
        settings.value = saveSettings(settings.value.copy(fullscreenAutoEnabled = !autoOn))
        interaction++
    }

    fun exit() {
        hidden.value = false
        interaction++
    }

    fun touched() {
        interaction++
    }
}

/** Seconds until auto mode enters full screen, or null when it should not run now. */
internal fun phoneMapFullscreenAutoDelaySeconds(
    settings: PhoneMapSettings,
    fullscreenActive: Boolean,
    mapIdle: Boolean,
): Int? = settings.fullscreenAutoDelaySeconds.takeIf { settings.fullscreenAutoEnabled && !fullscreenActive && mapIdle }

@Composable
internal fun rememberPhoneMapFullscreenState(
    hidden: MutableState<Boolean>,
    ui: MutableState<PhoneMapUiState>,
    settings: MutableState<PhoneMapSettings>,
): PhoneMapFullscreenState {
    val context = LocalContext.current
    return remember(hidden, ui, settings, context) {
        val preferences = PhoneMapSettingsPreferences(context)
        PhoneMapFullscreenState(hidden, ui, settings, preferences::save)
    }
}

/** Watches every touch on the map, without consuming it, to restart the auto-mode timer. */
internal fun Modifier.observePhoneMapFullscreenTouches(state: PhoneMapFullscreenState): Modifier =
    pointerInput(state) {
        awaitPointerEventScope {
            while (true) {
                awaitPointerEvent(PointerEventPass.Initial)
                state.touched()
            }
        }
    }

/** Runs auto mode: it enters full screen once the map has been left untouched for its delay. */
@Composable
internal fun PhoneMapFullscreenEffects(
    state: PhoneMapFullscreenState,
    settings: PhoneMapSettings,
    mapIdle: Boolean,
) {
    val delaySeconds = phoneMapFullscreenAutoDelaySeconds(settings, state.active, mapIdle)
    val latestState by rememberUpdatedState(state)
    LaunchedEffect(delaySeconds, state.interaction) {
        if (delaySeconds != null) {
            delay(delaySeconds * MILLIS_PER_SECOND)
            latestState.enter()
        }
    }
}

/** The Layers header's full-screen button: one tap enters full screen. */
@Composable
internal fun PhoneMapFullscreenHeaderButton(onEnter: () -> Unit) {
    IconButton(onClick = onEnter, modifier = Modifier.testTag("map-fullscreen-header")) {
        Icon(imageVector = Icons.Filled.Fullscreen, contentDescription = stringResource(R.string.map_fullscreen_enter))
    }
}

private const val MILLIS_PER_SECOND = 1_000L
