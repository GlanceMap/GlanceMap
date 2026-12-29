package com.glancemap.glancemapcompanionapp.hike

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.layout.phoneChoiceColors
import com.glancemap.glancemapcompanionapp.map.settings.PhoneClockFormat
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

private const val PLAYBACK_TICK_MILLIS = 100L

/** The flyover starts without 3D's first view rather than wait longer than this. */
private const val LOADING_LIMIT_MILLIS = 15_000L

/** What the open activity can play. */
internal data class ActivityPlaybackPlan(
    val model: PhoneHikeRouteModel,
    val timeline: PhoneHikeTimeline,
    val departure: Instant?,
)

/**
 * The flyover on the Activity panel: Play at the left of the start strip, then, once it is open, its time under the
 * profile, its controls under the start strip and the graph's cursor at the marker. Leaving the panel closes it.
 */
@Composable
internal fun rememberActivityPlayback(
    controller: ActivityPlaybackController,
    plan: ActivityPlaybackPlan,
    zone: ZoneId,
): PhoneHikePlayback {
    val routeId = plan.model.route.id
    return key(routeId) {
        // Made on the first Play: a long route takes a moment, and most visits never play it.
        val timeline = remember(plan) { lazy { activityPlaybackTimeline(plan.model, plan.timeline, plan.departure) } }
        val activity = LocalActivity.current
        LaunchedEffect(timeline) {
            if (controller.run?.routeId == routeId) controller.update(routeId, timeline.value)
        }
        DisposableEffect(controller) {
            onDispose { if (activity?.isChangingConfigurations != true) controller.close(routeId) }
        }
        val run = controller.run?.takeIf { it.routeId == routeId }
        val graph = remember(controller, run) { run?.let(controller::graphPlayback) }
        // The start strip's one button opens playback, then pauses and resumes it.
        val play: @Composable () -> Unit = {
            val playing = run != null && controller.clock.isPlaying
            ActivityPlaybackPlayButton(if (run == null) null else playing) {
                when {
                    playing -> controller.clock.pause()
                    run != null -> controller.play(run.routeId, run.timeline)
                    else -> controller.play(routeId, timeline.value)
                }
            }
        }
        if (run == null) {
            PhoneHikePlayback(play = play)
        } else {
            PhoneHikePlayback(
                play = play,
                panel = {
                    ActivityPlaybackRunEffects(controller)
                    ActivityPlaybackProgress(controller, run.timeline, zone)
                },
                controls = {
                    ActivityPlaybackButtons(controller, run)
                    ActivityPlaybackNotes(controller, plan.model)
                },
                graph = graph,
            )
        }
    }
}

/**
 * The same icon button as Find best start, which it mirrors at the other end of the start strip: Play while playback
 * is closed or paused, Pause while it plays. [playing] is null while playback is closed.
 */
@Composable
internal fun ActivityPlaybackPlayButton(
    playing: Boolean?,
    onClick: () -> Unit,
) {
    val description =
        stringResource(
            when (playing) {
                null -> R.string.activity_playback_open
                true -> R.string.activity_playback_pause
                false -> R.string.activity_playback_play
            },
        )
    IconButton(
        onClick = onClick,
        modifier =
            Modifier
                .size(PHONE_HIKE_START_WIDTH)
                .testTag("hike-play-activity")
                .semantics { contentDescription = description },
    ) {
        Icon(
            if (playing == true) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
    }
}

/** Runs the clock while playback is on, the app is in front and 3D has something to show. */
@Composable
private fun ActivityPlaybackRunEffects(controller: ActivityPlaybackController) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val clock = controller.clock
    LaunchedEffect(controller, lifecycle, clock.isPlaying, controller.isLoading3d) {
        if (!clock.isPlaying) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            if (controller.isLoading3d) {
                delay(LOADING_LIMIT_MILLIS)
                controller.on3dReady()
            } else {
                try {
                    clock.start()
                    while (clock.isPlaying) {
                        delay(PLAYBACK_TICK_MILLIS)
                        clock.tick()
                    }
                } finally {
                    clock.hold()
                }
            }
        }
    }
    // Nobody touches the screen during a flyover, and two minutes is longer than most screen timeouts.
    val view = LocalView.current
    DisposableEffect(view, clock.isPlaying) {
        view.keepScreenOn = clock.isPlaying
        onDispose { view.keepScreenOn = false }
    }
}

/** The times; the profile graph above is the slider. Only this part and the graph change while playback moves. */
@Composable
private fun ActivityPlaybackProgress(
    controller: ActivityPlaybackController,
    timeline: ActivityPlaybackTimeline,
    zone: ZoneId,
) {
    val clock = controller.clock
    val elapsed = (clock.shownProgress * timeline.durationMillis).toLong()
    val estimated = stringResource(R.string.activity_playback_estimated).takeIf { timeline.isEstimated }
    val time = timeline.start?.plusMillis(elapsed)?.let { PhoneClockFormat.shortDateTime(it.atZone(zone)) }
    Text(
        listOfNotNull(
            estimated,
            time,
            playbackDuration(elapsed) + " / " + playbackDuration(timeline.durationMillis),
        ).joinToString(" · "),
        style = MaterialTheme.typography.bodyMedium,
    )
    if (timeline.positionAt(elapsed) == null) {
        Text(stringResource(R.string.activity_playback_gap), style = MaterialTheme.typography.bodySmall)
    }
}

/**
 * One row under the start strip: [15 s | 30 s], the 3D chip, and Close at the end. There is no follow button: dragging
 * the map pauses the flyover, and Play or a seek on the graph brings the camera back to the marker.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ActivityPlaybackButtons(
    controller: ActivityPlaybackController,
    run: ActivityPlaybackRun,
) {
    val clock = controller.clock
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SingleChoiceSegmentedButtonRow {
            ACTIVITY_PLAYBACK_LENGTHS_SECONDS.forEachIndexed { index, seconds ->
                SegmentedButton(
                    selected = clock.state.lengthSeconds == seconds,
                    onClick = { clock.setLength(seconds) },
                    shape = SegmentedButtonDefaults.itemShape(index, ACTIVITY_PLAYBACK_LENGTHS_SECONDS.size),
                    colors = phoneChoiceColors(),
                    icon = {},
                    label = { Text(playbackLength(seconds), maxLines = 1) },
                )
            }
        }
        val view = controller.view
        if (view != null && view.supports3d && !controller.has3dFailed) {
            FilterChip(
                selected = view.is3d,
                onClick = { controller.show(in3d = !view.is3d) },
                label = { Text(stringResource(R.string.activity_playback_3d)) },
            )
        }
        Spacer(Modifier.weight(1f))
        IconButton(onClick = { controller.close(run.routeId) }) {
            Icon(Icons.Filled.Close, stringResource(R.string.common_action_close), Modifier.size(20.dp))
        }
    }
}

/** Only what needs the user: 3D loading or missing, times lost from an old tab, or a map that misses the track. */
@Composable
private fun ActivityPlaybackNotes(
    controller: ActivityPlaybackController,
    model: PhoneHikeRouteModel,
) {
    // A tab saved before point times were kept still knows it had them, so it can say how to get them back.
    val points = model.route.points
    val lostTimes = remember(points) { points.any { it.hasTimestamp } && points.none { it.timestampMillis != null } }
    val view = controller.view
    val notes =
        listOfNotNull(
            R.string.activity_playback_loading_3d.takeIf { controller.isLoading3d },
            R.string.activity_playback_no_3d.takeIf {
                controller.has3dFailed || (view != null && !view.supports3d)
            },
            R.string.activity_playback_reopen.takeIf { lostTimes },
        )
    notes.forEach { Text(stringResource(it), style = MaterialTheme.typography.bodySmall) }
    if (controller.isOutsideMap) ActivityPlaybackOutsideMap(controller::useOnlineMap)
}

/** Says why 3D did not open on an offline map that misses the track, and offers the online map. */
@Composable
private fun ActivityPlaybackOutsideMap(onUseOnlineMap: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.activity_playback_outside_map),
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
        )
        TextButton(onClick = onUseOnlineMap) { Text(stringResource(R.string.activity_playback_use_online_map)) }
    }
}

@Composable
private fun playbackLength(seconds: Int): String = stringResource(R.string.activity_playback_length_seconds, seconds)

private fun playbackDuration(millis: Long): String {
    val seconds = millis / 1_000L
    return String.format(Locale.getDefault(), "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
}
