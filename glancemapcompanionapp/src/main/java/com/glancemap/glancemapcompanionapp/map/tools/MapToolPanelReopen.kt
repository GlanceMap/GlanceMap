package com.glancemap.glancemapcompanionapp.map.tools

/** The bar's end grip with no panel open: the panel closed last comes back on the same page and at the same size. */
internal fun PhoneMapUiState.reopenLastTool(): PhoneMapUiState {
    val panel = toolPanel.takeUnless { it.isOpen }?.lastClosed ?: return this
    return copy(toolPanel = panel, toolLauncherExpanded = false)
}

/** A full settings page opened from the menu covers the bar, so the grip never brings it back as a panel. */
internal fun PhoneMapUiState.closeSettingsPage(): PhoneMapUiState {
    val closed = toolPanel.close()
    return copy(toolPanel = closed.copy(lastClosed = null))
}
