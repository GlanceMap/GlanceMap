package com.glancemap.glancemapwearos.presentation.features.recording.external

import com.glancemap.glancemapwearos.core.service.diagnostics.DebugTelemetry

/** The shared Bluetooth sensor clients (`shared-ble-sensors`) write to the watch's diagnostics through this. */
internal object ExternalSensorLogger {
    fun isEnabled(): Boolean = DebugTelemetry.isEnabled()

    fun log(
        tag: String,
        message: String,
    ) {
        DebugTelemetry.log(tag, message)
    }
}
