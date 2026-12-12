package com.glancemap.glancemapcompanionapp.layout

import android.content.pm.ActivityInfo
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.glancemap.glancemapcompanionapp.R

/** The orientation the activity asks for: upright while locked, otherwise whatever the phone and the user allow. */
internal fun companionRequestedOrientation(portraitLocked: Boolean): Int {
    if (portraitLocked) return ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    return ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
}

/**
 * Applies General settings' portrait lock now and whenever it changes, until the activity is destroyed.
 * Android 16 and later ignore the lock on large screens such as an unfolded foldable or a tablet.
 */
internal fun ComponentActivity.keepPortraitLockApplied() {
    val preferences = CompanionPortraitLockPreferences(applicationContext)
    val apply = { requestedOrientation = companionRequestedOrientation(preferences.isLocked()) }
    apply()
    val stop = preferences.observe(apply)
    lifecycle.addObserver(
        object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) = stop()
        },
    )
}

/** General settings > Advanced: the portrait lock switch. */
@Composable
internal fun CompanionPortraitLockSetting() {
    val context = LocalContext.current
    val preferences = remember(context) { CompanionPortraitLockPreferences(context) }
    var locked by remember(preferences) { mutableStateOf(preferences.isLocked()) }
    DisposableEffect(preferences) {
        val stop = preferences.observe { locked = preferences.isLocked() }
        onDispose { stop() }
    }
    val label = stringResource(R.string.phone_settings_portrait_lock)
    ListItem(
        headlineContent = { Text(label) },
        supportingContent = { Text(stringResource(R.string.phone_settings_portrait_lock_summary)) },
        trailingContent = {
            // The whole row toggles, so the switch only shows the state.
            Switch(checked = locked, onCheckedChange = null)
        },
        modifier =
            Modifier
                .fillMaxWidth()
                .toggleable(value = locked, role = Role.Switch, onValueChange = preferences::setLocked),
    )
}
