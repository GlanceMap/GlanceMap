package com.glancemap.glancemapcompanionapp.map.weather

import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeGraphPlayback
import com.glancemap.glancemapcompanionapp.hike.graphPlayback

/** An open flyover of the activity: its marker's planned moment, which the weather follows. */
internal data class WeatherMapPlayback(
    val epochSeconds: Long,
    val seek: (Long) -> Unit,
)

/** Null while the activity's playback is closed, or while no forecast can go with it, as for a walk that is over. */
@Composable
internal fun rememberWeatherMapPlayback(
    hike: WeatherMapHike,
    walk: WeatherMapWalk?,
): WeatherMapPlayback? {
    val controller = hike.controller?.playback
    val run =
        controller?.run?.takeIf {
            it.routeId ==
                hike.ui.model
                    ?.route
                    ?.id
        }
    val graph = remember(controller, run) { run?.let { controller.graphPlayback(it) } }
    val playback by remember(graph, walk) {
        derivedStateOf {
            if (graph == null || walk == null) null else graph.weatherMapMoment(walk.departureEpochSeconds)
        }
    }
    return playback?.let { moment ->
        WeatherMapPlayback(moment) { picked ->
            if (walk != null) graph?.seek((picked - walk.departureEpochSeconds).coerceAtLeast(0L).toDouble())
        }
    }
}

/** In steps of the walk, not frames: a flyover passes a whole day in seconds. */
internal fun PhoneHikeGraphPlayback.weatherMapMoment(departureEpochSeconds: Long): Long {
    val step = cursorSeconds.toLong() / MOMENT_SECONDS
    return departureEpochSeconds + step * MOMENT_SECONDS
}

private const val MOMENT_SECONDS = 300L
