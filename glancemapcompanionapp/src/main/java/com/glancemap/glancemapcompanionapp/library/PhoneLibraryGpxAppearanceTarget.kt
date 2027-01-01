package com.glancemap.glancemapcompanionapp.library

import androidx.compose.runtime.Composable
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxAppearanceEditState
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxAppearanceOverride
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxAppearanceOverrideDialog
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsGpxState
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsPanelActions

/** [parentId] is the folder it inherits from: a file's shown folder, including its preset, or a folder's parent. */
internal data class PhoneLibraryGpxAppearanceTarget(
    val key: String,
    val title: String,
    val isFolder: Boolean,
    val parentId: String?,
) {
    /** The colour Reset color brings back on a preset folder; everything else follows its parent. */
    val defaultColorArgb: Int?
        get() = PhoneLibraryPresetFolder.of(key.takeIf { isFolder })?.defaultTrackColorArgb
}

@Composable
internal fun LibraryGpxAppearanceDialog(
    target: PhoneLibraryGpxAppearanceTarget,
    organization: PhoneLibraryOrganization,
    state: MapToolsGpxState,
    actions: MapToolsPanelActions,
    onDismiss: () -> Unit,
) {
    val customization = state.customization
    val overrides = if (target.isFolder) customization.folderStyles else customization.fileStyles
    val current = if (target.isFolder) customization.folderStyle(target.key) else overrides[target.key]
    PhoneGpxAppearanceOverrideDialog(
        title = target.title,
        state =
            PhoneGpxAppearanceEditState(
                customization.settingsForFolder(target.parentId, state.settings, organization),
                current ?: PhoneGpxAppearanceOverride(),
                defaultColorArgb = target.defaultColorArgb,
            ),
        onSave = { style ->
            val next = overrides + (target.key to style)
            val updated =
                if (target.isFolder) customization.copy(folderStyles = next) else customization.copy(fileStyles = next)
            actions.onGpxCustomizationChanged(updated)
            onDismiss()
        },
        onDismiss = onDismiss,
    )
}
