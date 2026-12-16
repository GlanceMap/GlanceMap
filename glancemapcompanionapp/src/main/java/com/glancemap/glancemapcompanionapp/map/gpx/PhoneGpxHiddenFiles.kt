package com.glancemap.glancemapcompanionapp.map.gpx

import android.content.SharedPreferences

/**
 * GPX folder files the user removed from the Library while keeping the file. The folder is read in place, so the
 * app remembers which files to leave out of its scan; the files themselves are never touched.
 */
internal class PhoneGpxHiddenFiles(
    private val read: () -> Set<String>,
    private val write: (Set<String>) -> Unit,
) {
    fun hide(file: PhoneGpxFolderFile) = write(read() + file.id)

    fun showAll() = write(emptySet())

    /** Counts only hidden files still in the folder, so one deleted elsewhere is not offered back. */
    fun leaveOut(scan: PhoneGpxFolderScanResult): PhoneGpxFolderScanResult {
        val hidden = read()
        val shown = scan.files.filterNot { file -> file.id in hidden }
        return scan.copy(files = shown, hiddenCount = scan.files.size - shown.size)
    }
}

internal fun phoneGpxHiddenFiles(preferences: SharedPreferences): PhoneGpxHiddenFiles =
    PhoneGpxHiddenFiles(
        read = { preferences.getStringSet(KEY_HIDDEN_FILES, null).orEmpty() },
        write = { ids -> preferences.edit().putStringSet(KEY_HIDDEN_FILES, ids).apply() },
    )

private const val KEY_HIDDEN_FILES = "hidden_file_ids"
