package com.glancemap.glancemapcompanionapp.map.controls

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import kotlinx.coroutines.delay

/**
 * Full screen hides every map control except the attribution, like the watch's map focus mode. It shares the
 * screen's hidden-toolbar slot with "Tap map to hide toolbar". Entering closes the open tool panel; the exit
 * button at the bottom-right corner (or a map tap) leaves it. Auto mode enters it after the map was left
 * untouched for the chosen delay.
 */
@Stable
internal class PhoneMapFullscreenState(
    private val hidden: MutableState<Boolean>,
    private val ui: MutableState<PhoneMapUiState>,
) {
    /** Bumped by every touch on the map, so the auto-mode timer restarts. */
    var interaction by mutableLongStateOf(0L)
        private set

    val active: Boolean get() = hidden.value

    fun enter() {
        ui.value = ui.value.closeTool().copy(toolLauncherExpanded = false)
        hidden.value = true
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
): PhoneMapFullscreenState = remember(hidden, ui) { PhoneMapFullscreenState(hidden, ui) }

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

/** Enters full screen once the map has been left untouched for the auto-mode delay. */
@Composable
internal fun PhoneMapFullscreenAutoTimer(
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

/** The watch's full-screen exit icon, in the bottom-right corner while full screen is on. */
@Composable
internal fun BoxScope.PhoneMapFullscreenExitButton(onExit: () -> Unit) {
    IconButton(
        onClick = onExit,
        modifier =
            Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 12.dp, bottom = 12.dp)
                .background(Color.Black.copy(alpha = 0.45f), CircleShape),
    ) {
        Icon(
            imageVector = Icons.Filled.FullscreenExit,
            contentDescription = stringResource(R.string.map_fullscreen_exit),
            tint = Color.White,
        )
    }
}

/** The Layers header's full-screen button, the watch's full-screen icon with an "A" while auto mode is on. */
@Composable
internal fun PhoneMapFullscreenHeaderButton(
    autoEnabled: Boolean,
    onEnter: () -> Unit,
) {
    val label = stringResource(if (autoEnabled) R.string.map_fullscreen_enter_auto else R.string.map_fullscreen_enter)
    IconButton(onClick = onEnter, modifier = Modifier.semantics { contentDescription = label }) {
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
