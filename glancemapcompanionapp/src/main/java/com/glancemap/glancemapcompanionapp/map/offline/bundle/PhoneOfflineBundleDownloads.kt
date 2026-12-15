package com.glancemap.glancemapcompanionapp.map.offline.bundle

/** Bundle downloads as the bundle screen starts and steers them; [PhoneOfflineBundleDownloadClient] runs them. */
internal interface PhoneOfflineBundleDownloads {
    fun start(selection: PhoneOfflineBundleSelection)

    fun start(
        selections: List<PhoneOfflineBundleSelection>,
        refreshForces: List<PhoneOfflineBundleRefreshForces> = emptyList(),
    )

    fun pausedSelection(): PhoneOfflineBundleSelection?

    /** Saves a changed selection for the paused download; null when nothing changed or nothing is saved. */
    fun updatePausedSelection(selection: PhoneOfflineBundleSelection): PhoneOfflineBundleSelection?

    fun hasSavedOperation(): Boolean

    fun pause()

    fun stop()

    fun cancel()

    fun resume()

    /** Restarts the download service when a download was running when the app last stopped. */
    fun resumeIfNeeded()
}
