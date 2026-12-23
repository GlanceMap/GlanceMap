package com.glancemap.glancemapcompanionapp.diagnostics

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Whether battery-only captures also run [PhoneGnssCaptureService], which keeps them going in the background. */
internal object PhoneGpsChipTracking {
    private const val PREFS = "phone_gps_chip_tracking"
    private const val KEY_ENABLED = "enabled"
    private val enabledFlow = MutableStateFlow(false)

    val enabled: StateFlow<Boolean> = enabledFlow.asStateFlow()

    fun restore(context: Context) {
        enabledFlow.value = prefs(context).getBoolean(KEY_ENABLED, false)
    }

    /** Applies to captures started afterwards, like the battery-only mode it extends. */
    fun setEnabled(
        context: Context,
        enabled: Boolean,
    ) {
        if (PhoneDebugCapture.isActive()) return
        enabledFlow.value = enabled
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
