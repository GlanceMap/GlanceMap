package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glancemap.glancemapcompanionapp.R

/** One route number with its icon; [description] is what a screen reader says instead. */
internal data class PhoneHikeStat(
    val icon: ImageVector,
    val text: String,
    val description: String,
)

internal data class PhoneHikeTimeSpanLabels(
    val departure: String,
    val duration: String,
    val finish: String,
    /** Days after the departure's day that the arrival falls on: a small grey "+1" after the time, never a weekday. */
    val finishDayOffset: Int = 0,
)

private val SPAN_SHAPE = RoundedCornerShape(8.dp)

/**
 * Departure, walking time and arrival as one outlined span. Departure and arrival stay separate tap targets
 * (arrival only with [onArrival]); the walking time between them only shows how far apart they are, and folds onto
 * two lines when the times leave it little room.
 */
@Composable
internal fun PhoneHikeTimeSpan(
    labels: PhoneHikeTimeSpanLabels,
    onDeparture: () -> Unit,
    onArrival: (() -> Unit)?,
) {
    Row(
        Modifier
            .height(IntrinsicSize.Min)
            .clip(SPAN_SHAPE)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, SPAN_SHAPE),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val departureDescription = stringResource(R.string.hike_depart_chip, labels.departure)
        val durationDescription = stringResource(R.string.hike_duration_between, labels.duration)
        val finishDescription =
            when (labels.finishDayOffset) {
                0 -> stringResource(R.string.hike_arrive_chip, labels.finish)
                1 -> stringResource(R.string.hike_arrive_next_day, labels.finish)
                else -> stringResource(R.string.hike_arrive_days_later, labels.finish, labels.finishDayOffset)
            }
        SpanTime(AnnotatedString(labels.departure), departureDescription, "hike-departure", onDeparture)
        Text(
            labels.duration,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            textAlign = TextAlign.Center,
            modifier =
                Modifier
                    .weight(1f, fill = false)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .wrapContentHeight(Alignment.CenterVertically)
                    .padding(horizontal = 6.dp)
                    .testTag("hike-duration")
                    .semantics { contentDescription = durationDescription },
        )
        SpanTime(finishText(labels), finishDescription, "hike-arrival", onArrival)
    }
}

/** The arrival time with a small grey superscript "+1" (or more) when it falls on a later day. */
@Composable
private fun finishText(labels: PhoneHikeTimeSpanLabels): AnnotatedString {
    val offset = labels.finishDayOffset
    if (offset <= 0) return AnnotatedString(labels.finish)
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    return buildAnnotatedString {
        append(labels.finish)
        withStyle(SpanStyle(color = grey, fontSize = 9.sp, baselineShift = BaselineShift.Superscript)) {
            append("+$offset")
        }
    }
}

@Composable
private fun SpanTime(
    time: AnnotatedString,
    description: String,
    tag: String,
    onClick: (() -> Unit)?,
) {
    Text(
        time,
        style = MaterialTheme.typography.labelLarge,
        maxLines = 1,
        modifier =
            Modifier
                .clickable(enabled = onClick != null) { onClick?.invoke() }
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .testTag(tag)
                .clearAndSetSemantics { contentDescription = description },
    )
}

/** Icon-labelled route numbers on one small line; nothing is cut with an ellipsis. */
@Composable
internal fun PhoneHikeStatsLine(stats: List<PhoneHikeStat>) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.testTag("hike-stats"),
    ) {
        stats.forEach { stat ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clearAndSetSemantics { contentDescription = stat.description },
            ) {
                Icon(stat.icon, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    stat.text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Distance, climb and descent for the whole route, plus the daylight left when the hike ends before sunset. */
@Composable
internal fun phoneHikeHeaderStats(
    model: PhoneHikeRouteModel,
    metric: Boolean,
    daylight: PhoneHikeDaylight?,
): List<PhoneHikeStat> {
    val end = model.atDistance(model.totalDistanceMeters)
    val distance = hikeDistance(model.totalDistanceMeters, metric)
    return listOfNotNull(
        PhoneHikeStat(Icons.Default.Route, distance, stringResource(R.string.hike_stat_distance, distance)),
        end?.ascentMeters?.let { hikeElevation(it, metric) }?.let {
            PhoneHikeStat(
                Icons.AutoMirrored.Filled.TrendingUp,
                stringResource(R.string.hike_climb, it),
                stringResource(R.string.hike_stat_climb, it),
            )
        },
        end?.descentMeters?.let { hikeElevation(it, metric) }?.let {
            PhoneHikeStat(
                Icons.AutoMirrored.Filled.TrendingDown,
                stringResource(R.string.hike_descent, it),
                stringResource(R.string.hike_stat_descent, it),
            )
        },
        daylight?.let { left ->
            val duration = hikeDuration(left.minutes * 60.0)
            if (left.isEstimated) {
                PhoneHikeStat(
                    Icons.Default.WbTwilight,
                    stringResource(R.string.hike_estimated_short, duration),
                    stringResource(R.string.hike_daylight_left_estimated, duration),
                )
            } else {
                PhoneHikeStat(Icons.Default.WbTwilight, duration, stringResource(R.string.hike_daylight_left, duration))
            }
        },
    )
}
