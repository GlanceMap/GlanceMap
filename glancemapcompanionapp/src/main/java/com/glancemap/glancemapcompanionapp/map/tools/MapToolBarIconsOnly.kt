package com.glancemap.glancemapcompanionapp.map.tools

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettingsPreferences

/** Tool bar height when Display settings show its icons without their labels. */
internal val mapToolLauncherIconsOnlyHeight = 40.dp

internal fun mapToolBarHeight(iconsOnly: Boolean): Dp =
    when {
        iconsOnly -> mapToolLauncherIconsOnlyHeight
        else -> mapToolLauncherHeight
    }

/**
 * Whether the bottom bar shows icons only (Maps settings > Display). The bar reads and watches this one saved
 * setting itself, so a change in Display settings resizes it at once.
 */
@Composable
internal fun rememberMapToolBarIconsOnly(): Boolean {
    val context = LocalContext.current
    val preferences = remember(context) { PhoneMapSettingsPreferences(context) }
    var iconsOnly by remember(preferences) { mutableStateOf(preferences.loadToolbarIconsOnly()) }
    DisposableEffect(preferences) {
        val stop = preferences.observeToolbarIconsOnly { iconsOnly = it }
        onDispose { stop() }
    }
    return iconsOnly
}
