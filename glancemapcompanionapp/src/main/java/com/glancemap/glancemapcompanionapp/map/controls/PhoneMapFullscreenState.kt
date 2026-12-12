package com.glancemap.glancemapcompanionapp.map.controls

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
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
 * Full screen hides every map control except the attribution, like the watch's map focus mode. It shares the
 * screen's hidden-toolbar slot with "Tap map to hide toolbar". The Layers button only shows or hides the map
 * button, just right of the centre button. A tap on the map button enters full screen, closing the open tool
 * panel, or leaves it, as does a map tap on an empty spot. A long press on it switches auto mode, which enters
 * full screen after the map was left untouched for the chosen delay.
 */
@Stable
internal class PhoneMapFullscreenState(
    private val hidden: MutableState<Boolean>,
    private val ui: MutableState<PhoneMapUiState>,
    private val settings: MutableState<PhoneMapSettings> = mutableStateOf(PhoneMapSettings()),
    private val saveSettings: (PhoneMapSettings) -> PhoneMapSettings = { it },
) {
    /** Bumped by every touch on the map, so the auto-mode timer and the exit button's fade restart. */
    var interaction by mutableLongStateOf(0L)
        private set

    /** Holds back a map tap's restore of the controls until it is known to open no popup. */
    val tapRestore = PhoneMapFullscreenTapRestore(::exit)

    val active: Boolean get() = hidden.value

    val autoOn: Boolean get() = settings.value.fullscreenAutoEnabled

    /** Full screen always shows the button, so there is a way out however it was entered. */
    val buttonShown: Boolean get() = active || settings.value.fullscreenButtonEnabled

    fun enter() {
        ui.value = ui.value.closeTool().copy(toolLauncherExpanded = false)
        hidden.value = true
    }

    /** A tap on the map button. */
    fun toggle() = if (active) exit() else enter()

    /** The Layers button shows or hides the map button. Hiding it also ends auto mode, which needs the button. */
    fun toggleButtonFromLayers() {
        val current = settings.value
        val show = !current.fullscreenButtonEnabled
        settings.value =
            saveSettings(
                current.copy(
                    fullscreenButtonEnabled = show,
                    fullscreenAutoEnabled = show && current.fullscreenAutoEnabled,
                ),
            )
    }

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

/** Watches every touch on the map, without consuming it, to restart the auto-mode timer and the exit fade. */
internal fun Modifier.observePhoneMapFullscreenTouches(state: PhoneMapFullscreenState): Modifier =
    pointerInput(state) {
        awaitPointerEventScope {
            while (true) {
                awaitPointerEvent(PointerEventPass.Initial)
                state.touched()
            }
        }
    }

/**
 * Runs full screen's effects: auto mode enters it once the map has been left untouched for its delay, and a
 * map tap's restore of the controls waits for its popup window.
 */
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
    PhoneMapFullscreenTapRestoreEffect(state.tapRestore)
}

/** The Layers header's full-screen button. It is a solid green disc while the map button is shown. */
@Composable
internal fun PhoneMapFullscreenHeaderButton(
    mapButtonShown: Boolean,
    onToggle: () -> Unit,
) {
    val label = if (mapButtonShown) R.string.map_fullscreen_button_hide else R.string.map_fullscreen_button_show
    val colors =
        if (mapButtonShown) IconButtonDefaults.filledIconButtonColors() else IconButtonDefaults.iconButtonColors()
    IconButton(onClick = onToggle, colors = colors, modifier = Modifier.testTag("map-fullscreen-header")) {
        Icon(imageVector = Icons.Filled.Fullscreen, contentDescription = stringResource(label))
    }
}

private const val MILLIS_PER_SECOND = 1_000L
