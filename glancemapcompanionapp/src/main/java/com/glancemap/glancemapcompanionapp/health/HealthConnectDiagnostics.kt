package com.glancemap.glancemapcompanionapp.health

import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture

/** What started a send. */
internal enum class HealthSendTrigger(
    val label: String,
) {
    MANUAL("manual"),
    AUTOMATIC("auto"),
}

/** Short events for the diagnostics log. Never health values, places, times, file names or activity titles. */
internal object HealthConnectDiagnostics {
    private const val TAG = "HealthConnect"

    fun started(trigger: HealthSendTrigger) = log("started", trigger)

    fun sent(
        trigger: HealthSendTrigger,
        recordCount: Int,
        notAllowedCount: Int,
    ) = log("sent", trigger, "records=$recordCount not_allowed=$notAllowedCount")

    fun failed(
        trigger: HealthSendTrigger,
        errorType: String,
    ) = log("failed", trigger, "error=$errorType")

    fun automatic(
        event: String,
        detail: String = "",
    ) = log(event, HealthSendTrigger.AUTOMATIC, detail)

    private fun log(
        event: String,
        trigger: HealthSendTrigger,
        detail: String = "",
    ) {
        PhoneDebugCapture.log(TAG, "event=$event trigger=${trigger.label} $detail".trimEnd())
    }
}
