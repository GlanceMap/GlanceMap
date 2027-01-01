package com.glancemap.glancemapcompanionapp.map.offline.bundle

/**
 * One-shot request to open the next bundle dialog on its contents page. Settings sets it right
 * before opening the dialog; other entry points (Library, map downloads) keep the area selector.
 */
internal object PhoneOfflineBundleContentsRequest {
    private var requested = false

    fun request() {
        requested = true
    }

    fun consume(): Boolean = requested.also { requested = false }
}
