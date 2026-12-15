package com.glancemap.glancemapcompanionapp.map.recording

import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings

/** What the start card needs from the map screen: whether it shows, and the settings that hold the activity. */
internal class PhoneRecordingStartCardInputs(
    val isOpen: () -> Boolean,
    val onDismiss: () -> Unit,
    val settings: () -> PhoneGeneralSettings,
    val onSettingsChanged: (PhoneGeneralSettings) -> Unit,
)
