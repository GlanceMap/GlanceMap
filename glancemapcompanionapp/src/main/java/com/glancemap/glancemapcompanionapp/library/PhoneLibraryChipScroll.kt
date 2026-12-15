package com.glancemap.glancemapcompanionapp.library

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow

/** Where each Library chip row was scrolled to, kept while the app runs. */
private val libraryChipScrollOffsets = mutableMapOf<String, Int>()

/**
 * A chip row's scroll that comes back where it was left. The row is rebuilt whenever it leaves the screen: the list
 * scrolls past it, Trips swaps the list, or the tab changes. Its own state would start again at the first chip.
 */
@Composable
internal fun rememberLibraryChipScroll(row: String): ScrollState {
    val scroll = rememberScrollState(libraryChipScrollOffsets[row] ?: 0)
    LaunchedEffect(scroll, row) { snapshotFlow { scroll.value }.collect { libraryChipScrollOffsets[row] = it } }
    return scroll
}
