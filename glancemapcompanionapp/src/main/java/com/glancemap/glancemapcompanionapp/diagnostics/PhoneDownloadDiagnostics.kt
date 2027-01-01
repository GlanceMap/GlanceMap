package com.glancemap.glancemapcompanionapp.diagnostics

object PhoneDownloadDiagnostics {
    private const val TAG = "PhoneDownload"

    fun log(
        component: String,
        message: String,
    ) {
        PhoneDebugCapture.log(TAG, "[$component] $message")
    }

    fun warn(
        component: String,
        message: String,
    ) {
        log(component, "WARN $message")
    }

    fun error(
        component: String,
        message: String,
        throwable: Throwable? = null,
    ) {
        // Only the class: exception messages can carry paths, URIs or file names.
        val detail = throwable?.let { " exception=${captureErrorClass(it)}" }.orEmpty()
        log(component, "ERROR $message$detail")
    }
}
