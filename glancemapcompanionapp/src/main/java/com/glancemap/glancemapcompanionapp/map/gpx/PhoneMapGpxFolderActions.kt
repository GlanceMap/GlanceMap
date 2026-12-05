package com.glancemap.glancemapcompanionapp.map.gpx

internal class PhoneMapGpxFolderActions(
    private val scan: suspend () -> PhoneGpxFolderScanResult,
    private val hasSelected: () -> Boolean,
    private val setScan: (PhoneGpxFolderScanResult) -> Unit,
    private val setHasSelected: (Boolean) -> Unit,
    private val clearFolder: () -> Unit,
) {
    suspend fun select(selectFolder: suspend () -> PhoneGpxFolderError?) {
        val error = selectFolder()
        if (error != null) {
            setScan(PhoneGpxFolderScanResult(error = error))
            return
        }
        rescan()
    }

    suspend fun rescan() {
        setScan(scan())
        setHasSelected(hasSelected())
    }

    fun clear() {
        clearFolder()
        setHasSelected(false)
        setScan(PhoneGpxFolderScanResult())
    }
}
