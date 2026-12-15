package com.glancemap.glancemapcompanionapp.map.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R

/**
 * One-shot note that a settings page was closed with its X, not Back. The settings host reads it
 * to return to the map with the menu closed. It is kept outside CompanionMapScreen, which is at the
 * JVM method size limit.
 */
internal object PhoneSettingsCloseRequest {
    private var requested = false

    fun request() {
        requested = true
    }

    fun consume(): Boolean = requested.also { requested = false }
}

/** Panel close button; settings pages close straight to the map rather than back to the menu. */
@Composable
internal fun MapToolPanelCloseButton(
    fullScreenPage: Boolean,
    onClose: () -> Unit,
) {
    IconButton(
        onClick = {
            if (fullScreenPage) PhoneSettingsCloseRequest.request()
            onClose()
        },
    ) {
        Icon(
            imageVector = Icons.Filled.Close,
            contentDescription = stringResource(R.string.common_action_close),
        )
    }
}
