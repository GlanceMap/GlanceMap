package com.glancemap.glancemapcompanionapp.hike

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Sliding the handle across the whole strip moves the start by this much (±4 h); it re-centres on release. */
private const val HANDLE_SPAN_SECONDS = 8.0 * 3_600.0
private const val HANDLE_STEP_SECONDS = 15.0 * 60.0

/**
 * The one place that moves the planned start: slide the handle left for earlier or right for later, or tap the
 * arrows for quarter-hour steps. The graph above only inspects. [label] shows the start (and arrival while
 * sliding); the new start is saved through [shift] when the finger lifts. [onBestStart], once a forecast is loaded,
 * puts Find best start at the end of the same row, and [play] puts the flyover's Play at its start, opposite it; the
 * arrows sit inside the track at its ends, so the track takes all the width between them.
 */
@Composable
internal fun PhoneHikeStartHandle(
    label: String,
    shift: PhoneHikeStartShift,
    onBestStart: (() -> Unit)? = null,
    play: @Composable () -> Unit = {},
) {
    val latest by rememberUpdatedState(shift)
    val haptics = LocalHapticFeedback.current
    var dragPx by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    val jog = remember { PhoneHikeStartJog(MAX_SHIFT_SECONDS) }
    val step = { seconds: Double ->
        latest.onMove(seconds)
        latest.onEnd(true)
    }
    Row(
        Modifier.fillMaxWidth().testTag("hike-start-handle"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        play()
        val description = stringResource(R.string.hike_start_handle_description)
        // The whole 48 dp row height takes the drag; the drawn track is the 32 dp strip in its middle.
        Box(
            Modifier
                .weight(1f)
                .height(TOUCH_HEIGHT)
                .semantics { contentDescription = description }
                .startHandleDrag(StartHandleDrag(latest = { latest }, haptics, scope, jog)) { dragPx = it },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(32.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
            )
            Surface(
                color = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary,
                shape = CircleShape,
                modifier = Modifier.offset { IntOffset((dragPx * HANDLE_TRAVEL).roundToInt(), 0) },
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                )
            }
            // Inside the track at its two ends, drawn over the pill; a drag that starts on them still slides.
            StepButton(EARLIER_ICON, R.string.hike_start_earlier, Modifier.align(Alignment.CenterStart)) {
                step(-HANDLE_STEP_SECONDS)
            }
            StepButton(LATER_ICON, R.string.hike_start_later, Modifier.align(Alignment.CenterEnd)) {
                step(HANDLE_STEP_SECONDS)
            }
        }
        onBestStart?.let { BestStartButton(it) }
    }
}

/** A 48 dp touch target with the arrow, at one end of the track. */
@Composable
private fun StepButton(
    icon: ImageVector,
    @StringRes description: Int,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, modifier = modifier.size(TOUCH_HEIGHT)) { Icon(icon, stringResource(description)) }
}

@Composable
private fun BestStartButton(onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(40.dp).testTag("hike-best-start-button")) {
        Icon(
            Icons.Default.AutoAwesome,
            stringResource(R.string.hike_best_start),
            Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
    }
}

/** What a drag on the strip talks to: the latest shift callbacks, haptics, and the jog dial's coroutine and state. */
private class StartHandleDrag(
    val latest: () -> PhoneHikeStartShift,
    val haptics: HapticFeedback,
    val scope: CoroutineScope,
    val jog: PhoneHikeStartJog,
)

/**
 * One drag moves the start by up to half the strip (±4 h). Held at either end, the jog dial keeps it moving that way
 * every half second, faster the longer it is held, with a light tick each hour; sliding back off the end stops it and
 * the drag goes on 1:1. The new start is saved on release, as before.
 */
private fun Modifier.startHandleDrag(
    drag: StartHandleDrag,
    onPill: (Float) -> Unit,
): Modifier =
    pointerInput(drag.jog) {
        var dragPx = 0f
        var jogJob: Job? = null
        val dragSeconds = { dragPx / size.width * HANDLE_SPAN_SECONDS }
        val move = { drag.latest().onMove(dragSeconds() + drag.jog.offsetSeconds) }
        val stopJog = {
            drag.jog.release()
            jogJob?.cancel()
            jogJob = null
        }
        val end = { commit: Boolean ->
            stopJog()
            drag.latest().onEnd(commit)
            drag.jog.reset()
            dragPx = 0f
            onPill(0f)
        }
        detectHorizontalDragGestures(
            onDragStart = {
                drag.jog.reset()
                drag.haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            },
            onDragEnd = { end(true) },
            onDragCancel = { end(false) },
        ) { change, amount ->
            change.consume()
            val limit = size.width / 2f
            dragPx = (dragPx + amount).coerceIn(-limit, limit)
            onPill(dragPx)
            val edge = JOG_EDGE_DP * density
            val atEnd =
                if (dragPx >= limit - edge) {
                    1
                } else if (dragPx <= -limit + edge) {
                    -1
                } else {
                    0
                }
            if (atEnd == 0) {
                stopJog()
            } else if (!drag.jog.running) {
                drag.jog.hold(atEnd)
                jogJob =
                    drag.scope.launch {
                        while (isActive) {
                            delay(START_JOG_TICK_MILLIS)
                            if (drag.jog.tick(dragSeconds())) {
                                drag.haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            move()
                        }
                    }
            }
            move()
        }
    }

/** The finger counts as held at an end of the strip within this distance of it. */
private const val JOG_EDGE_DP = 6f

/** The pill follows the finger at a fraction of the drag so it stays inside the strip. */
private const val HANDLE_TRAVEL = 0.45f

/** The drag area and the step buttons' height: the minimum touch target. */
private val TOUCH_HEIGHT = 48.dp

private val EARLIER_ICON = Icons.AutoMirrored.Filled.KeyboardArrowLeft
private val LATER_ICON = Icons.AutoMirrored.Filled.KeyboardArrowRight
