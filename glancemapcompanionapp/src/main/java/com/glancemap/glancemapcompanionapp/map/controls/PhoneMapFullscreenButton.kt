package com.glancemap.glancemapcompanionapp.map.controls

import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.camera.LocalPhoneMapVisibleArea
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest

/** Time without touching the map before the button fades to its bare icon in full screen. */
internal const val PHONE_MAP_FULLSCREEN_EXIT_FADE_DELAY_MS = 3_000L

/** Centre-to-centre distance from the centre button: half of each 48 dp target plus a 4 dp gap. */
internal val PHONE_MAP_FULLSCREEN_BUTTON_OFFSET = 52.dp

/**
 * Shows the exit button in full and fades it after [PHONE_MAP_FULLSCREEN_EXIT_FADE_DELAY_MS] without a new map
 * touch; every touch brings it back in full and restarts the delay.
 */
internal suspend fun runPhoneMapFullscreenExitFade(
    touches: Flow<Long>,
    onFadedChanged: (Boolean) -> Unit,
) {
    touches.collectLatest {
        onFadedChanged(false)
        delay(PHONE_MAP_FULLSCREEN_EXIT_FADE_DELAY_MS)
        onFadedChanged(true)
    }
}

/**
 * The map's full-screen button, just right of the centre button. A tap enters or leaves full screen and a long
 * press switches auto mode, shown by the centre button's "A" badge. Outside full screen it looks like the centre
 * button. In full screen it is the watch's map focus exit: its dark disc fades away after a few seconds and leaves
 * only a softly shadowed white icon, and a touch on the map brings the disc back.
 */
@Composable
internal fun PhoneMapFullscreenButton(
    state: PhoneMapFullscreenState,
    modifier: Modifier = Modifier,
) {
    val visibleArea = LocalPhoneMapVisibleArea.current
    DisposableEffect(visibleArea) {
        visibleArea.fullscreenButtonShown = true
        onDispose { visibleArea.fullscreenButtonShown = false }
    }
    val emphasis = fullscreenButtonEmphasis(state)
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        FullscreenButtonDisc(state, emphasis)
        if (state.autoOn) PhoneMapAutoBadge(Modifier.align(Alignment.TopEnd).alpha(emphasis))
    }
}

@Composable
private fun FullscreenButtonDisc(
    state: PhoneMapFullscreenState,
    emphasis: Float,
) {
    val context = LocalContext.current
    val autoStatus = stringResource(autoLabel(state.autoOn))
    val normalColor = MaterialTheme.colorScheme.secondaryContainer
    Box(
        modifier =
            Modifier
                .testTag("map-fullscreen-button")
                .minimumInteractiveComponentSize()
                .size(40.dp)
                .clip(CircleShape)
                .background(if (state.active) Color.Black.copy(alpha = DISC_ALPHA * emphasis) else normalColor)
                .combinedClickable(
                    role = Role.Button,
                    onClick = state::toggle,
                    onLongClickLabel = stringResource(R.string.phone_fullscreen_auto_mode),
                    onLongClick = {
                        state.toggleAuto()
                        Toast.makeText(context, autoLabel(state.autoOn), Toast.LENGTH_SHORT).show()
                    },
                ).semantics { stateDescription = autoStatus },
        contentAlignment = Alignment.Center,
    ) {
        if (state.active) {
            FullscreenExitIcon(emphasis)
        } else {
            Icon(
                imageVector = Icons.Filled.Fullscreen,
                contentDescription = stringResource(R.string.map_fullscreen_enter),
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

/** 1 outside full screen; in full screen it falls to 0 while the map is left untouched. */
@Composable
private fun fullscreenButtonEmphasis(state: PhoneMapFullscreenState): Float {
    var faded by remember { mutableStateOf(false) }
    LaunchedEffect(state, state.active) {
        faded = false
        if (state.active) runPhoneMapFullscreenExitFade(snapshotFlow { state.interaction }) { faded = it }
    }
    val emphasis by animateFloatAsState(
        targetValue = if (faded) 0f else 1f,
        animationSpec = tween(durationMillis = FADE_ANIMATION_MS),
        label = "Full screen exit emphasis",
    )
    return emphasis
}

@Composable
private fun FullscreenExitIcon(emphasis: Float) {
    val iconSize = 20.dp + 4.dp * emphasis
    Icon(
        imageVector = Icons.Filled.FullscreenExit,
        contentDescription = null,
        modifier = Modifier.size(iconSize).offset(y = 1.dp),
        tint = Color.Black.copy(alpha = SHADOW_ALPHA),
    )
    Icon(
        imageVector = Icons.Filled.FullscreenExit,
        contentDescription = stringResource(R.string.map_fullscreen_exit),
        modifier = Modifier.size(iconSize),
        tint = Color.White.copy(alpha = FADED_ICON_ALPHA + (1f - FADED_ICON_ALPHA) * emphasis),
    )
}

@StringRes
private fun autoLabel(on: Boolean): Int = if (on) R.string.map_fullscreen_auto_on else R.string.map_fullscreen_auto_off

// The watch's map focus exit values.
private const val FADE_ANIMATION_MS = 250
private const val DISC_ALPHA = 0.78f
private const val SHADOW_ALPHA = 0.4f
private const val FADED_ICON_ALPHA = 0.6f
