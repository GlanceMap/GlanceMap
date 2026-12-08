package com.glancemap.glancemapcompanionapp.map.controls

import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettingsPreferences
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import kotlinx.coroutines.delay

/**
 * Full screen hides every map control except the attribution, like the watch's map focus mode. It shares the
 * screen's hidden-toolbar slot with "Tap map to hide toolbar". Entering closes the open tool panel; the exit
 * button just right of the centre button (or a map tap on an empty spot) leaves it. Full screen mode (the
 * Layers button, or Auto mode in Display settings) enters it again after the map was left untouched for the
 * chosen delay, until the user turns the mode off.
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

    /** Full screen mode: on, full screen comes back by itself after the map is left untouched. */
    val modeOn: Boolean get() = settings.value.fullscreenAutoEnabled

    fun enter() {
        ui.value = ui.value.closeTool().copy(toolLauncherExpanded = false)
        hidden.value = true
    }

    /**
     * The Layers panel's full-screen button switches full screen mode. Turning it on enters full screen now;
     * leaving with the exit button only pauses it until the map is idle again. Turning it off keeps the controls.
     */
    fun toggleModeFromLayers() {
        val on = !modeOn
        settings.value = saveSettings(settings.value.copy(fullscreenAutoEnabled = on))
        if (on) enter()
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

/**
 * The Layers header's full-screen button, the watch's full-screen icon, switching full screen mode. While the mode
 * is on it sits on a tinted disc with an "A", like an active toggle, so it reads as on at a glance.
 */
@Composable
internal fun PhoneMapFullscreenHeaderButton(
    autoEnabled: Boolean,
    onEnter: () -> Unit,
) {
    val label =
        stringResource(
            if (autoEnabled) R.string.map_fullscreen_mode_turn_off else R.string.map_fullscreen_mode_turn_on,
        )
    val colors =
        if (autoEnabled) IconButtonDefaults.filledTonalIconButtonColors() else IconButtonDefaults.iconButtonColors()
    IconButton(
        onClick = onEnter,
        colors = colors,
        modifier = Modifier.semantics { contentDescription = label }.testTag("map-fullscreen-header"),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(imageVector = Icons.Filled.Fullscreen, contentDescription = null)
            if (autoEnabled) {
                Text(
                    text = stringResource(R.string.map_fullscreen_auto_badge),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

private const val MILLIS_PER_SECOND = 1_000L
