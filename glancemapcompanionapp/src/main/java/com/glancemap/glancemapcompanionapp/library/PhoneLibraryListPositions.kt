package com.glancemap.glancemapcompanionapp.library

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable

/**
 * How far each Library list is scrolled. Every tab keeps the trail of places opened in it, such as a folder, a POI
 * file or the offline data: going back to one finds it where it was left, and opening one starts at its top.
 */
internal class PhoneLibraryListPositions {
    private class Stop(
        val place: String,
        val scroll: LazyListState,
    )

    private val trails = mutableMapOf<PhoneLibraryFilter, MutableList<Stop>>()

    fun at(
        tab: PhoneLibraryFilter,
        place: String,
    ): LazyListState {
        val trail = trails.getOrPut(tab) { mutableListOf() }
        val index = trail.indexOfFirst { it.place == place }
        if (index < 0) {
            trail += Stop(place, LazyListState())
        } else {
            trail.subList(index + 1, trail.size).clear()
        }
        return trail.last().scroll
    }

    companion object {
        val Saver =
            listSaver<PhoneLibraryListPositions, Any>(
                save = { positions ->
                    positions.trails.flatMap { (tab, trail) ->
                        trail.flatMap { stop ->
                            listOf(
                                tab.name,
                                stop.place,
                                stop.scroll.firstVisibleItemIndex,
                                stop.scroll.firstVisibleItemScrollOffset,
                            )
                        }
                    }
                },
                restore = { saved ->
                    PhoneLibraryListPositions().apply {
                        // In the order they were saved: tab, place, first row and how far it is scrolled off.
                        val fields = saved.iterator()
                        while (fields.hasNext()) {
                            val tab = PhoneLibraryFilter.valueOf(fields.next() as String)
                            val place = fields.next() as String
                            trails.getOrPut(tab) { mutableListOf() } +=
                                Stop(place, LazyListState(fields.next() as Int, fields.next() as Int))
                        }
                    }
                },
            )
    }
}

/** The scroll of the open list. Held by the panel, so it outlasts Trips and Checkpoints standing in for the list. */
@Composable
internal fun rememberLibraryListScroll(
    filter: PhoneLibraryFilter,
    browse: PhoneLibraryBrowseState,
): LazyListState {
    val positions = rememberSaveable(saver = PhoneLibraryListPositions.Saver) { PhoneLibraryListPositions() }
    val offlineData = filter == PhoneLibraryFilter.BUNDLES
    // The offline data opens from the Maps tab and goes back to it.
    val tab = if (offlineData) PhoneLibraryFilter.MAPS else filter
    val section = browse.offlineSection.name.takeIf { offlineData }
    val place = listOf(section, browse.folderId, browse.poiFile, browse.poiCategoryId).joinToString("/")
    return remember(positions, tab, place) { positions.at(tab, place) }
}
