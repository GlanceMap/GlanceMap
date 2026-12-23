package com.glancemap.glancemapcompanionapp.discovery

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.glancemap.trailcore.geo.GeoPoint

/** The two ways to look for trails somewhere else. */
internal enum class TrailPlaceWay { SEARCH, PICK }

/** How a pick ended: the tapped place, or null when the hiker gave it up. */
internal class TrailPlacePickEnd(
    val place: GeoPoint?,
)

/** Pick on map: with the panel closed, the next map tap chooses where to look for trails. */
@Stable
internal class TrailPlacePick {
    var picking by mutableStateOf(false)
        private set

    /** Waits until the map has opened the panel again. */
    var ended by mutableStateOf<TrailPlacePickEnd?>(null)
        private set

    /** Chosen in the tab row's menu, until the panel, which has the map's actions, does it. */
    var asked by mutableStateOf<TrailPlaceWay?>(null)
        private set

    fun ask(way: TrailPlaceWay) {
        asked = way
    }

    fun answered() {
        asked = null
    }

    fun start() {
        ended = null
        picking = true
    }

    /** Takes a tap while picking; true when it did. */
    fun take(place: GeoPoint): Boolean {
        if (!picking) return false
        end(place)
        return true
    }

    /** Back or the close button: the panel returns and the map stays where it is. */
    fun cancel() {
        if (picking) end(null)
    }

    /** Another tool took the map over, so the panel does not come back. */
    fun abandon() {
        picking = false
    }

    fun handled() {
        ended = null
    }

    private fun end(place: GeoPoint?) {
        picking = false
        ended = TrailPlacePickEnd(place)
    }
}
