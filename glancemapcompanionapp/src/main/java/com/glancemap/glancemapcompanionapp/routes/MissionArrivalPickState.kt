package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.glancemap.trailcore.geo.GeoPoint

/**
 * Ticking a day as done from the map: the day being ticked, whether the next map tap is the hiker's real stop,
 * and the stop found so far. The map's host owns it so a tap on the map can reach the dialog.
 */
@Stable
internal class MissionArrivalPickState {
    var dayId by mutableStateOf<String?>(null)
        private set
    var pickingOnMap by mutableStateOf(false)
    var arrival by mutableStateOf(MissionDayDoneArrival())

    /** A map tap waiting to be placed on the day's GPX. */
    var tappedPoint by mutableStateOf<GeoPoint?>(null)
        private set

    fun begin(dayId: String) {
        this.dayId = dayId
        pickingOnMap = false
        tappedPoint = null
        arrival = MissionDayDoneArrival()
    }

    fun cancel() {
        dayId = null
        pickingOnMap = false
        tappedPoint = null
        arrival = MissionDayDoneArrival()
    }

    fun onMapTap(point: GeoPoint) {
        if (pickingOnMap) {
            pickingOnMap = false
            tappedPoint = point
        }
    }

    fun consumeTap() {
        tappedPoint = null
    }
}

@Composable
internal fun rememberMissionArrivalPickState(): MissionArrivalPickState = remember { MissionArrivalPickState() }
