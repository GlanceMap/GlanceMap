package com.glancemap.glancemapcompanionapp.map.weather

import com.glancemap.glancemapcompanionapp.hike.PhoneHikeUiState
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarker
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarkerKind

/** The moment under the cursor of the activity's graph; null while it is not being inspected. */
internal fun cursorEpochSeconds(
    hike: PhoneHikeUiState,
    walk: WeatherMapWalk?,
): Long? {
    val cursor = hike.cursor.takeIf { hike.plan?.inspecting == true }
    return if (walk == null || cursor == null) {
        null
    } else {
        hike.cursorPlannedSeconds?.let { walk.departureEpochSeconds + it.toLong() } ?: walk.epochSecondsAt(cursor)
    }
}

/** The slider's time, else the activity's cursor, else now, or the start of a walk still ahead. */
internal fun weatherMapTime(
    state: WeatherMapUiState,
    cursor: Long?,
    walk: WeatherMapWalk?,
    now: Long,
): Long {
    val time = state.pickedEpochSeconds ?: cursor ?: maxOf(now, walk?.departureEpochSeconds ?: now)
    val forecast = state.forecast ?: return time
    return time.coerceIn(forecast.startEpochSeconds, forecast.endEpochSeconds - 1)
}

/** Where the hiker plans to be at the slider's time. The graph's cursor has its own marker. */
internal fun pickedMarker(
    walk: WeatherMapWalk?,
    pickedEpochSeconds: Long?,
): List<PhoneMapPointSelectionMarker> =
    listOfNotNull(
        pickedEpochSeconds?.let { walk?.placeAt(it) }?.let { place ->
            PhoneMapPointSelectionMarker(
                PhoneMapPointSelectionMarkerKind.HIKE_INSPECTION,
                PhoneMapCoordinate(place.latitude, place.longitude),
            )
        },
    )
