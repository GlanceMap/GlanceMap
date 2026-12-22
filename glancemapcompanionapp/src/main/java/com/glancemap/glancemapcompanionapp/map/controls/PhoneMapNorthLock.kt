package com.glancemap.glancemapcompanionapp.map.controls

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapCameraState
import com.glancemap.glancemapcompanionapp.map.camera.forMapMode
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettingsPreferences
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState

/**
 * The north indicator's tap (face north) and long press (north lock). The saved setting is the user's choice;
 * [PhoneMapMode.northLocked] is the lock in effect, which every 2D renderer obeys. The 3D view keeps its own
 * camera, so there the lock is only suspended and comes back with the 2D map.
 */
@Stable
internal class PhoneMapNorthLock(
    private val ui: MutableState<PhoneMapUiState>,
    private val camera: MutableState<PhoneMapCameraState>,
    private val settings: MutableState<PhoneMapSettings>,
    private val saveSettings: (PhoneMapSettings) -> PhoneMapSettings,
) {
    /** A tap; the map is already north-up while locked, so it changes nothing then. */
    fun faceNorth() = show(ui.value.faceNorth())

    /** A long press, offered on the 2D map only. */
    fun toggle() {
        settings.value = saveSettings(settings.value.copy(northLocked = !settings.value.northLocked))
        sync(in3d = false)
    }

    /** Brings the map mode in line with the saved lock, turning the map north-up when the lock takes effect. */
    fun sync(in3d: Boolean) {
        val locked = settings.value.northLocked && !in3d
        val mode = ui.value.mapMode
        if (mode.northLocked != locked) show(ui.value.copy(mapMode = mode.withNorthLock(locked)))
    }

    private fun show(state: PhoneMapUiState) {
        ui.value = state
        camera.value = camera.value.copy(camera = camera.value.camera.forMapMode(state.mapMode))
    }
}

@Composable
internal fun rememberPhoneMapNorthLock(
    ui: MutableState<PhoneMapUiState>,
    camera: MutableState<PhoneMapCameraState>,
    settings: MutableState<PhoneMapSettings>,
    in3d: Boolean,
): PhoneMapNorthLock {
    val context = LocalContext.current
    val lock =
        remember(ui, camera, settings, context) {
            PhoneMapNorthLock(ui, camera, settings, PhoneMapSettingsPreferences(context)::save)
        }
    // Also after a restart or a flyover, which put back a map mode that may not match the saved lock.
    LaunchedEffect(lock, in3d, settings.value.northLocked, ui.value.mapMode.northLocked) { lock.sync(in3d) }
    return lock
}

/** The small lock on the north indicator's rim; the button's state description already says it. */
@Composable
internal fun PhoneMapNorthLockBadge(modifier: Modifier = Modifier) {
    Box(
        modifier =
            modifier
                .testTag("map-north-lock")
                .size(16.dp)
                .background(MaterialTheme.colorScheme.surface, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Filled.Lock,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(10.dp),
        )
    }
}
