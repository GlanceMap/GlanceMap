package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
