package com.glancemap.glancemapwearos.presentation

import androidx.annotation.ArrayRes
import com.glancemap.glancemapwearos.R

internal data class WatchReleaseNotes(
    val versionName: String,
    @ArrayRes val notesRes: Int,
)

/**
 * Newest first. The What's new pop-up after an update, the changelog and its row in the settings all read this list, so
 * a release is added here once.
 */
internal val watchReleaseHistory =
    listOf(
        WatchReleaseNotes("2.0.0", R.array.changelog_2_0_0_notes),
        WatchReleaseNotes("1.3.0", R.array.changelog_1_3_0_notes),
        WatchReleaseNotes("1.2.3", R.array.changelog_1_2_3_notes),
        WatchReleaseNotes("1.2.2", R.array.changelog_1_2_2_notes),
        WatchReleaseNotes("1.2.1", R.array.changelog_1_2_1_notes),
        WatchReleaseNotes("1.2.0", R.array.changelog_1_2_0_notes),
        WatchReleaseNotes("1.1.3", R.array.changelog_1_1_3_notes),
        WatchReleaseNotes("1.1.2", R.array.changelog_1_1_2_notes),
        WatchReleaseNotes("1.1.0", R.array.changelog_1_1_0_notes),
        WatchReleaseNotes("1.0.5", R.array.changelog_1_0_5_notes),
        WatchReleaseNotes("1.0.4", R.array.changelog_1_0_4_notes),
    )

/** Null for a version without notes of its own, so the pop-up never shows an older release's list as new. */
internal fun List<WatchReleaseNotes>.forVersion(name: String): WatchReleaseNotes? = find { it.versionName == name }
