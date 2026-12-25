@file:Suppress("FunctionName", "FunctionNaming")

package com.glancemap.glancemapwearos.presentation.features.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import com.glancemap.glancemapwearos.BuildConfig
import com.glancemap.glancemapwearos.core.maps.OnlineData
import com.glancemap.glancemapwearos.data.repository.OnlineMapSettings
import com.glancemap.glancemapwearos.presentation.ui.WearHelpDialog
import kotlinx.coroutines.flow.first

/**
 * For settings that change map files only. Call the result when such a setting is changed: if an online map is on the
 * screen, a pop-up says why nothing changes there. Once per visit of the page, so that it does not get in the way.
 * Trial builds only, so the texts are not translated.
 */
@Composable
internal fun rememberOfflineMapOnlyNotice(): () -> Unit {
    var wasShown by rememberSaveable { mutableStateOf(false) }
    var visible by remember { mutableStateOf(false) }
    WearHelpDialog(
        visible = visible,
        title = "Offline maps only",
        lines = listOf("You are using an online map. This setting only changes your offline maps."),
        onDismiss = { visible = false },
    )
    return {
        if (OnlineData.mapShown.value && !wasShown) {
            wasShown = true
            visible = true
        }
    }
}

/** Explains what themes are for. Opens by itself the first time; [ThemeInfoState.button] opens it again. */
@Composable
internal fun rememberThemeInfo(settings: OnlineMapSettings): ThemeInfoState {
    val state = remember { ThemeInfoState() }
    LaunchedEffect(settings) {
        if (BuildConfig.WATCH_ONLINE_MAP_TRIAL && !settings.themeInfoShown.first()) {
            state.visible = true
            settings.setThemeInfoShown()
        }
    }
    WearHelpDialog(
        visible = state.visible,
        title = "About themes",
        lines =
            listOf(
                "Themes change how offline maps look: the Mapsforge map files stored on your watch.",
                "Online maps are ready-made pictures, so themes do not change them.",
            ),
        onDismiss = { state.visible = false },
    )
    return state
}

internal class ThemeInfoState {
    var visible by mutableStateOf(false)

    fun button(scope: ScalingLazyListScope) {
        if (!BuildConfig.WATCH_ONLINE_MAP_TRIAL) return
        scope.item { SettingsInfoButton(contentDescription = "About themes", onClick = { visible = true }) }
    }
}
