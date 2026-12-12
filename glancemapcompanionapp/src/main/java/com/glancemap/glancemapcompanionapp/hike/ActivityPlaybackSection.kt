package com.glancemap.glancemapcompanionapp.hike

import android.os.SystemClock
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarker
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarkerKind
import com.glancemap.trailcore.geo.GeoPoint
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date
import java.util.Locale

private data class PlaybackMarker(
    val routeId: String,
    val location: GeoPoint?,
)

private object PlaybackMapState {
    var marker by mutableStateOf<PlaybackMarker?>(null)
}

@Composable
internal fun activityPlaybackMapMarkers(
    ui: PhoneHikeUiState,
    visible: Boolean,
): List<PhoneMapPointSelectionMarker> {
    val marker = PlaybackMapState.marker?.takeIf { it.routeId == ui.model?.route?.id }
    return remember(ui.model, ui.plan, visible, marker) {
        if (!visible) return@remember emptyList()
        val existing =
            phoneHikeMapMarkers(ui).filter {
                marker == null || it.kind != PhoneMapPointSelectionMarkerKind.HIKE_INSPECTION
            }
        val playbackMarker =
            marker?.location?.let { location ->
                PhoneMapPointSelectionMarker(
                    PhoneMapPointSelectionMarkerKind.HIKE_INSPECTION,
                    PhoneMapCoordinate(location.latitude, location.longitude),
                )
            }
        existing + listOfNotNull(playbackMarker)
    }
}

@Composable
internal fun ActivityPlaybackSection(model: PhoneHikeRouteModel?) {
    if (model == null) return
    val playback = remember(model.route.points) { ActivityPlayback.create(model.route.points) }
    var expanded by remember(model.route.id) { mutableStateOf(false) }
    TextButton(onClick = { expanded = !expanded }) { Text(stringResource(R.string.activity_playback_title)) }
    if (expanded) {
        if (playback == null) {
            Text(stringResource(R.string.activity_playback_unavailable), style = MaterialTheme.typography.bodySmall)
        } else {
            ActivityPlaybackControls(model.route.id, playback)
        }
    }
}

@Composable
private fun ActivityPlaybackControls(
    routeId: String,
    playback: ActivityPlayback,
) {
    var elapsed by remember(playback) { mutableLongStateOf(0L) }
    var playing by remember(playback) { mutableStateOf(false) }
    var speedIndex by remember(playback) { mutableIntStateOf(0) }
    val speeds = remember { listOf(1, 10, 60, 600) }
    val lifecycle = LocalLifecycleOwner.current
    LaunchedEffect(playing, speedIndex, lifecycle, playback) {
        if (playing) {
            lifecycle.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                var last = SystemClock.elapsedRealtime()
                while (playing) {
                    delay(100L)
                    val now = SystemClock.elapsedRealtime()
                    elapsed = (elapsed + (now - last) * speeds[speedIndex]).coerceAtMost(playback.durationMillis)
                    last = now
                    if (elapsed == playback.durationMillis) playing = false
                }
            }
        }
    }
    val position = playback.positionAt(playback.startMillis + elapsed)
    SideEffect { PlaybackMapState.marker = PlaybackMarker(routeId, position) }
    DisposableEffect(routeId) {
        onDispose { if (PlaybackMapState.marker?.routeId == routeId) PlaybackMapState.marker = null }
    }
    Text(stringResource(R.string.activity_playback_explanation), style = MaterialTheme.typography.bodySmall)
    Text(DateFormat.getDateTimeInstance().format(Date(playback.startMillis + elapsed)))
    if (position == null) {
        Text(stringResource(R.string.activity_playback_gap), style = MaterialTheme.typography.bodySmall)
    }
    Slider(
        value = (elapsed.toDouble() / playback.durationMillis).toFloat().coerceIn(0f, 1f),
        onValueChange = { elapsed = (it * playback.durationMillis).toLong().coerceIn(0L, playback.durationMillis) },
        modifier = Modifier.fillMaxWidth(),
    )
    Text(playbackDuration(elapsed) + " / " + playbackDuration(playback.durationMillis))
    Row {
        TextButton(onClick = {
            if (!playing && elapsed == playback.durationMillis) elapsed = 0L
            playing = !playing
        }) { Text(stringResource(if (playing) R.string.activity_playback_pause else R.string.activity_playback_play)) }
        TextButton(onClick = { speedIndex = (speedIndex + 1) % speeds.size }) {
            Text(stringResource(R.string.activity_playback_speed, speeds[speedIndex]))
        }
    }
}

private fun playbackDuration(millis: Long): String {
    val seconds = millis / 1_000L
    return String.format(Locale.getDefault(), "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
}
