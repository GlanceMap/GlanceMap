package com.glancemap.glancemapcompanionapp.map.gpx

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsGpxAppearanceSettings
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsGpxState
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsPanelActions

@Composable
internal fun PhoneGpxGeneralAppearanceSettings(
    state: MapToolsGpxState,
    actions: MapToolsPanelActions,
) {
    var draft by remember(state.settings) { mutableStateOf(state.settings) }
    var chooseScope by remember { mutableStateOf(false) }
    // Above the settings: below them it sat off the screen and was missed.
    Button(onClick = { chooseScope = true }, enabled = draft != state.settings, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.gpx_appearance_apply))
    }
    MapToolsGpxAppearanceSettings(draft) { draft = it }
    if (chooseScope) {
        AlertDialog(
            onDismissRequest = { chooseScope = false },
            title = { Text(stringResource(R.string.gpx_appearance_apply_title)) },
            text = { Text(stringResource(R.string.gpx_appearance_apply_description)) },
            confirmButton = {
                TextButton(onClick = {
                    actions.onGpxSettingsChanged(draft)
                    chooseScope = false
                }) { Text(stringResource(R.string.gpx_appearance_apply_inherited)) }
            },
            dismissButton = {
                Column {
                    TextButton(onClick = {
                        actions.onGpxAppearanceAppliedToAll(draft)
                        chooseScope = false
                    }) { Text(stringResource(R.string.gpx_appearance_apply_all)) }
                    TextButton(onClick = { chooseScope = false }) { Text(stringResource(R.string.map_poi_cancel)) }
                }
            },
        )
    }
}

/** [defaultColorArgb] is the own colour of a preset folder, or null for anything that follows its parent's colour. */
internal data class PhoneGpxAppearanceEditState(
    val inherited: PhoneMapGpxSettings,
    val override: PhoneGpxAppearanceOverride,
    @StringRes val hint: Int = R.string.gpx_appearance_inheritance_hint,
    val defaultColorArgb: Int? = null,
) {
    /** [draft] with its default colour back, or null when it already has it and there is nothing to reset. */
    fun withDefaultColor(draft: PhoneGpxAppearanceOverride): PhoneGpxAppearanceOverride? {
        val reset = draft.copy(trackColorArgb = defaultColorArgb)
        return reset.takeIf { it != draft }
    }
}

@Composable
internal fun PhoneGpxAppearanceOverrideDialog(
    title: String,
    state: PhoneGpxAppearanceEditState,
    onSave: (PhoneGpxAppearanceOverride) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember(state) { mutableStateOf(state.override) }
    val effective = draft.applyTo(state.inherited)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(state.hint))
                MapToolsGpxAppearanceSettings(effective) { next -> draft = draft.changedFrom(effective, next) }
                PhoneGpxAppearanceResetControls(draft, state.withDefaultColor(draft)) { draft = it }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(draft) }) { Text(stringResource(R.string.map_poi_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.map_poi_cancel)) }
        },
    )
}

@Composable
private fun PhoneGpxAppearanceResetControls(
    draft: PhoneGpxAppearanceOverride,
    colorReset: PhoneGpxAppearanceOverride?,
    onChanged: (PhoneGpxAppearanceOverride) -> Unit,
) {
    val resets =
        listOf(
            R.string.gpx_inherit_color.takeIf { colorReset != null } to (colorReset ?: draft),
            R.string.gpx_inherit_mode.takeIf { draft.colorMode != null } to draft.copy(colorMode = null),
            R.string.gpx_inherit_width.takeIf { draft.trackWidth != null } to draft.copy(trackWidth = null),
            R.string.gpx_inherit_opacity.takeIf { draft.trackOpacityPercent != null } to
                draft.copy(trackOpacityPercent = null),
            R.string.gpx_inherit_arrows.takeIf { draft.directionArrowsEnabled != null } to
                draft.copy(directionArrowsEnabled = null),
        )
    resets.forEach { (label, reset) ->
        if (label != null) TextButton(onClick = { onChanged(reset) }) { Text(stringResource(label)) }
    }
}
