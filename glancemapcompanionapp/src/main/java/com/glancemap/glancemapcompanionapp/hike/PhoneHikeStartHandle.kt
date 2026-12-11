package com.glancemap.glancemapcompanionapp.hike

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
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
import kotlin.math.roundToInt

/** Sliding the handle across the whole strip moves the start by this much; it re-centres on release. */
private const val HANDLE_SPAN_SECONDS = 8.0 * 3_600.0
private const val HANDLE_STEP_SECONDS = 15.0 * 60.0

/**
 * The one place that moves the planned start: slide the handle left for earlier or right for later, or tap the
 * arrows for quarter-hour steps. The graph above only inspects. [label] shows the start (and arrival while
 * sliding); the new start is saved through [shift] when the finger lifts. [onBestStart], once a forecast is loaded,
 * puts Find best start at the end of the same row.
 */
@Composable
internal fun PhoneHikeStartHandle(
    label: String,
    shift: PhoneHikeStartShift,
    onBestStart: (() -> Unit)? = null,
) {
    val latest by rememberUpdatedState(shift)
    val haptics = LocalHapticFeedback.current
    var dragPx by remember { mutableFloatStateOf(0f) }
    val step = { seconds: Double ->
        latest.onMove(seconds)
        latest.onEnd(true)
    }
    Row(Modifier.fillMaxWidth().testTag("hike-start-handle"), verticalAlignment = Alignment.CenterVertically) {
        StepButton(EARLIER_ICON, R.string.hike_start_earlier) { step(-HANDLE_STEP_SECONDS) }
        val description = stringResource(R.string.hike_start_handle_description)
        Box(
            Modifier
                .weight(1f)
                .height(32.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer)
                .semantics { contentDescription = description }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { haptics.performHapticFeedback(HapticFeedbackType.LongPress) },
                        onDragEnd = {
                            latest.onEnd(true)
                            dragPx = 0f
                        },
                        onDragCancel = {
                            latest.onEnd(false)
                            dragPx = 0f
                        },
                    ) { change, amount ->
                        change.consume()
                        val limit = size.width / 2f
                        dragPx = (dragPx + amount).coerceIn(-limit, limit)
                        latest.onMove(dragPx / size.width * HANDLE_SPAN_SECONDS)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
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
        }
        StepButton(LATER_ICON, R.string.hike_start_later) { step(HANDLE_STEP_SECONDS) }
        onBestStart?.let { BestStartButton(it) }
    }
}

@Composable
private fun StepButton(
    icon: ImageVector,
    @StringRes description: Int,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, modifier = Modifier.size(36.dp)) { Icon(icon, stringResource(description)) }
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

/** The pill follows the finger at a fraction of the drag so it stays inside the strip. */
private const val HANDLE_TRAVEL = 0.45f

private val EARLIER_ICON = Icons.AutoMirrored.Filled.KeyboardArrowLeft
private val LATER_ICON = Icons.AutoMirrored.Filled.KeyboardArrowRight
