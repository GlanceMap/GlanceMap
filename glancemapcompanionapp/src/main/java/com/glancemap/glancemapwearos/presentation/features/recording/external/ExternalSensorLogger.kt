package com.glancemap.glancemapwearos.presentation.features.recording.external

import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture

/** The shared Bluetooth sensor clients (`shared-ble-sensors`) write to the phone's debug capture through this. */
internal object ExternalSensorLogger {
    fun isEnabled(): Boolean = PhoneDebugCapture.isActive()

    fun log(
        tag: String,
        message: String,
    ) {
        PhoneDebugCapture.log(tag, message)
    }
}
