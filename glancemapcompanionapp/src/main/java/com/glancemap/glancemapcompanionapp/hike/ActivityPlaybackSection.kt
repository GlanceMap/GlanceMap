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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.settings.PhoneClockFormat
import com.glancemap.trailcore.profile.TrailPoint
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

private val PLAYBACK_SPEEDS = listOf(1, 10, 60, 600)
private const val PLAYBACK_TICK_MILLIS = 100L

/** Offered only for a GPX with recorded times; a planned route has nothing to play. */
@Composable
internal fun ActivityPlaybackSection(
    model: PhoneHikeRouteModel?,
    zone: ZoneId,
    mapState: ActivityPlaybackMapState,
) {
    val points = model?.route?.points ?: return
    // A tab saved before point times were kept still knows it had them, so it can say how to get them back.
    if (!remember(points) { points.any(TrailPoint::hasTimestamp) }) return
    // The key also scopes the saved position, which survives rotation, to this route.
    key(model.route.id) {
        var expanded by rememberSaveable { mutableStateOf(false) }
        TextButton(onClick = { expanded = !expanded }) { Text(stringResource(R.string.activity_playback_title)) }
        if (expanded) {
            val playback = remember(points) { ActivityPlayback.create(points) }
            if (playback == null) {
                Text(stringResource(R.string.activity_playback_unavailable), style = MaterialTheme.typography.bodySmall)
            } else {
                ActivityPlaybackControls(model.route.id, playback, zone, mapState)
            }
        }
    }
}

@Composable
private fun ActivityPlaybackControls(
    routeId: String,
    playback: ActivityPlayback,
    zone: ZoneId,
    mapState: ActivityPlaybackMapState,
) {
    var savedElapsed by rememberSaveable { mutableLongStateOf(0L) }
    var playing by rememberSaveable { mutableStateOf(false) }
    var speedIndex by rememberSaveable { mutableIntStateOf(0) }
    val elapsed = savedElapsed.coerceIn(0L, playback.durationMillis)
    val lifecycle = LocalLifecycleOwner.current
    LaunchedEffect(playing, speedIndex, lifecycle, playback) {
        if (playing) {
            lifecycle.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                var last = SystemClock.elapsedRealtime()
                while (playing) {
                    delay(PLAYBACK_TICK_MILLIS)
                    val now = SystemClock.elapsedRealtime()
                    val next = savedElapsed + (now - last) * PLAYBACK_SPEEDS[speedIndex]
                    savedElapsed = next.coerceAtMost(playback.durationMillis)
                    last = now
                    if (savedElapsed == playback.durationMillis) playing = false
                }
            }
        }
    }
    val position = playback.positionAt(playback.startMillis + elapsed)
    SideEffect { mapState.show(routeId, position) }
    DisposableEffect(routeId, mapState) {
        onDispose { mapState.close(routeId) }
    }
    Text(stringResource(R.string.activity_playback_explanation), style = MaterialTheme.typography.bodySmall)
    val clock = Instant.ofEpochMilli(playback.startMillis + elapsed).atZone(zone)
    Text(PhoneClockFormat.shortDateTime(clock))
    if (position == null) {
        Text(stringResource(R.string.activity_playback_gap), style = MaterialTheme.typography.bodySmall)
    }
    Slider(
        value = (elapsed.toDouble() / playback.durationMillis).toFloat().coerceIn(0f, 1f),
        onValueChange = { savedElapsed = (it * playback.durationMillis).toLong() },
        modifier = Modifier.fillMaxWidth(),
    )
    Text(playbackDuration(elapsed) + " / " + playbackDuration(playback.durationMillis))
    Row {
        TextButton(onClick = {
            if (!playing && elapsed == playback.durationMillis) savedElapsed = 0L
            playing = !playing
        }) { Text(stringResource(if (playing) R.string.activity_playback_pause else R.string.activity_playback_play)) }
        TextButton(onClick = { speedIndex = (speedIndex + 1) % PLAYBACK_SPEEDS.size }) {
            Text(stringResource(R.string.activity_playback_speed, PLAYBACK_SPEEDS[speedIndex]))
        }
    }
}

private fun playbackDuration(millis: Long): String {
    val seconds = millis / 1_000L
    return String.format(Locale.getDefault(), "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
}
