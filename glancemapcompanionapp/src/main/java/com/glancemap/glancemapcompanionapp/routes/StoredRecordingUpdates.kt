package com.glancemap.glancemapcompanionapp.routes

/**
 * Tells one listener that a recording is complete in the Library. The save has already succeeded, so whatever the
 * listener does, including failing, cannot change it. A listener must return quickly and do its work elsewhere.
 */
internal object StoredRecordingUpdates {
    @Volatile
    private var listener: ((routeId: String, fromWatch: Boolean) -> Unit)? = null

    fun setListener(listener: ((routeId: String, fromWatch: Boolean) -> Unit)?) {
        this.listener = listener
    }

    fun notifyStored(
        routeId: String,
        fromWatch: Boolean,
    ) {
        runCatching { listener?.invoke(routeId, fromWatch) }
    }
}
