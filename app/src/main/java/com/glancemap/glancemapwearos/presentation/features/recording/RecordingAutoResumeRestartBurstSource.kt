package com.glancemap.glancemapwearos.presentation.features.recording

/**
 * Location-request source for the paused-restart burst budgeted by the shared
 * `RecordingAutoResumeRestartBurstBudget`. Not prefixed with "ui_", so the screen-wake skip rules
 * for fresh fixes do not suppress it.
 */
internal const val AUTO_RESUME_RESTART_BURST_SOURCE = "recording_auto_resume_poor_fix"
