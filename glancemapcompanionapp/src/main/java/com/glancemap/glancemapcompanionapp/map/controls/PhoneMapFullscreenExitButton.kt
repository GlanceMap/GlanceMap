package com.glancemap.glancemapcompanionapp.map.controls

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest

/** Seconds without touching the map before the exit button fades to its bare icon. */
internal const val PHONE_MAP_FULLSCREEN_EXIT_FADE_DELAY_MS = 3_000L

/** Centre-to-centre distance from the centre button: half of each 48 dp target plus a 4 dp gap. */
internal val PHONE_MAP_FULLSCREEN_EXIT_OFFSET = 52.dp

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
 * The watch's full-screen exit control, just right of the centre button while full screen is on. Like the watch's
 * map focus exit, its dark disc fades away after a while and leaves only a softly shadowed white icon; a touch on
 * the map brings the disc back. It never fades when full screen was turned on from the Layers panel or while
 * auto mode is on.
 */
@Composable
internal fun PhoneMapFullscreenExitButton(
    state: PhoneMapFullscreenState?,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
    autoEnabled: Boolean = false,
) {
    val fades = state?.exitButtonFades(autoEnabled) == true
    var faded by remember { mutableStateOf(false) }
    LaunchedEffect(state, fades) {
        faded = false
        if (state != null && fades) runPhoneMapFullscreenExitFade(snapshotFlow { state.interaction }) { faded = it }
    }
    val emphasis by animateFloatAsState(
        targetValue = if (faded) 0f else 1f,
        animationSpec = tween(durationMillis = FADE_ANIMATION_MS),
        label = "Full screen exit emphasis",
    )
    IconButton(onClick = onExit, modifier = modifier.offset(x = PHONE_MAP_FULLSCREEN_EXIT_OFFSET)) {
        Box(
            modifier = Modifier.size(40.dp).background(Color.Black.copy(alpha = DISC_ALPHA * emphasis), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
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
    }
}

// The watch's map focus exit values.
private const val FADE_ANIMATION_MS = 250
private const val DISC_ALPHA = 0.78f
private const val SHADOW_ALPHA = 0.4f
private const val FADED_ICON_ALPHA = 0.6f
