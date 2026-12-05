package com.glancemap.glancemapcompanionapp.map.overlays

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeCheckpointCallout
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeCheckpointCalloutState
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapScreenPoint
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPopupCloseButton
import com.glancemap.glancemapcompanionapp.map.settings.PhoneClockFormat
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/**
 * The stat callout over a tapped checkpoint flag (design option 2). It sits above the flag, or
 * below it when the flag is too close to the top, and stays inside the map view.
 */
@Composable
internal fun BoxScope.PhoneMapCheckpointCallout(
    callout: PhoneHikeCheckpointCallout,
    anchor: PhoneMapScreenPoint,
    isMetric: Boolean,
    departure: ZonedDateTime?,
    onDismiss: () -> Unit,
) {
    val tailColor = MaterialTheme.colorScheme.surface
    Layout(
        modifier = Modifier.matchParentSize(),
        content = {
            Surface(
                modifier = Modifier.width(CALLOUT_WIDTH.dp).testTag("map-checkpoint-callout"),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 6.dp,
            ) {
                PhoneMapCheckpointCalloutContent(callout, isMetric, departure, onDismiss)
            }
            Canvas(modifier = Modifier.size(TAIL_WIDTH.dp, TAIL_HEIGHT.dp)) {
                val tail =
                    Path().apply {
                        moveTo(0f, 0f)
                        lineTo(size.width, 0f)
                        lineTo(size.width / 2f, size.height)
                        close()
                    }
                drawPath(tail, tailColor)
            }
        },
    ) { measurables, constraints ->
        val loose = Constraints(maxWidth = constraints.maxWidth, maxHeight = constraints.maxHeight)
        val card = measurables[0].measure(loose)
        val tail = measurables[1].measure(loose)
        val margin = EDGE_MARGIN.dp.roundToPx()
        val gap = FLAG_CLEARANCE.dp.roundToPx()
        val placement =
            phoneMapCalloutPlacement(
                anchorX = anchor.x.roundToInt(),
                anchorY = anchor.y.roundToInt(),
                cardWidth = card.width,
                cardHeight = card.height,
                viewWidth = constraints.maxWidth,
                margin = margin,
                gap = gap + tail.height,
            )
        layout(constraints.maxWidth, constraints.maxHeight) {
            card.place(placement.cardX, placement.cardY)
            val tailX = anchor.x.roundToInt() - tail.width / 2
            if (placement.above) {
                tail.place(tailX, placement.cardY + card.height - 1)
            } else {
                tail.placeWithLayer(tailX, placement.cardY - tail.height + 1) { rotationZ = 180f }
            }
        }
    }
}

/** Where the card goes for a flag at ([anchorX], [anchorY]); pure so it can be tested. */
internal data class PhoneMapCalloutPlacement(
    val cardX: Int,
    val cardY: Int,
    val above: Boolean,
)

@Suppress("LongParameterList") // Plain geometry inputs keep the placement rule testable.
internal fun phoneMapCalloutPlacement(
    anchorX: Int,
    anchorY: Int,
    cardWidth: Int,
    cardHeight: Int,
    viewWidth: Int,
    margin: Int,
    gap: Int,
): PhoneMapCalloutPlacement {
    val maxX = (viewWidth - margin - cardWidth).coerceAtLeast(margin)
    val cardX = (anchorX - cardWidth / 2).coerceIn(margin, maxX)
    val aboveY = anchorY - gap - cardHeight
    return if (aboveY >= margin) {
        PhoneMapCalloutPlacement(cardX, aboveY, above = true)
    } else {
        PhoneMapCalloutPlacement(cardX, anchorY + gap, above = false)
    }
}

@Composable
private fun PhoneMapCheckpointCalloutContent(
    callout: PhoneHikeCheckpointCallout,
    isMetric: Boolean,
    departure: ZonedDateTime?,
    onDismiss: () -> Unit,
) {
    val elevation = callout.elevationMeters?.let { checkpointElevation(it, isMetric) }
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row {
            Box(
                modifier =
                    Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = androidx.compose.ui.Alignment.Center,
            ) {
                androidx.compose.material3.Icon(
                    imageVector = Icons.Filled.Flag,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(modifier = Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(
                    text = callout.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text =
                        listOfNotNull(stringResource(R.string.map_checkpoint_number, callout.number), elevation)
                            .joinToString(" · "),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            PhoneMapPopupCloseButton(onDismiss, stringResource(R.string.common_action_close))
        }
        when (callout.state) {
            PhoneHikeCheckpointCalloutState.AHEAD -> CheckpointAheadTiles(callout, isMetric)
            PhoneHikeCheckpointCalloutState.PASSED ->
                Text(
                    text =
                        stringResource(
                            R.string.map_checkpoint_passed,
                            checkpointDistance(callout.distanceMeters, isMetric),
                        ),
                    style = MaterialTheme.typography.bodyMedium,
                )
            PhoneHikeCheckpointCalloutState.OFF_ROUTE -> CheckpointOffRoute(callout, departure)
        }
    }
}

@Composable
private fun CheckpointAheadTiles(
    callout: PhoneHikeCheckpointCallout,
    isMetric: Boolean,
) {
    val seconds = callout.seconds ?: 0.0
    val now by produceState(initialValue = Instant.now()) {
        while (true) {
            delay(ETA_REFRESH_MILLIS)
            value = Instant.now()
        }
    }
    val climb =
        if (callout.ascentMeters != null && callout.descentMeters != null) {
            stringResource(
                R.string.map_checkpoint_climb_value,
                checkpointElevation(callout.ascentMeters, isMetric),
                checkpointElevation(callout.descentMeters, isMetric),
            )
        } else {
            "—"
        }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CheckpointTile(
                stringResource(R.string.map_checkpoint_distance),
                checkpointDistance(callout.distanceMeters, isMetric),
            )
            CheckpointTile(stringResource(R.string.map_checkpoint_climb), climb)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CheckpointTile(stringResource(R.string.map_checkpoint_time), checkpointDuration(seconds))
            CheckpointTile(
                label = stringResource(R.string.map_checkpoint_eta),
                value = now.plusSeconds(seconds.roundToLong()).atZone(ZoneId.systemDefault()).format(CLOCK_FORMAT),
                highlighted = true,
            )
        }
        if (callout.includedStopMinutes > 0) {
            Text(
                text =
                    stringResource(
                        R.string.map_checkpoint_stops_included,
                        checkpointDuration(callout.includedStopMinutes * 60.0),
                    ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CheckpointOffRoute(
    callout: PhoneHikeCheckpointCallout,
    departure: ZonedDateTime?,
) {
    val planned = callout.seconds
    val plannedText =
        when {
            planned != null && departure != null ->
                stringResource(
                    R.string.map_checkpoint_planned_arrival,
                    departure.plusSeconds(planned.roundToLong()).format(CLOCK_FORMAT),
                )
            planned != null -> stringResource(R.string.map_checkpoint_planned_from_start, checkpointDuration(planned))
            else -> null
        }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        plannedText?.let { Text(text = it, style = MaterialTheme.typography.bodyMedium) }
        Text(
            text = stringResource(R.string.map_checkpoint_off_route_hint),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.CheckpointTile(
    label: String,
    value: String,
    highlighted: Boolean = false,
) {
    val container =
        if (highlighted) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        }
    val content: Color =
        if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    Column(
        modifier =
            Modifier
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(container)
                .semantics(mergeDescendants = true) {}
                .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = content.copy(alpha = 0.75f))
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun checkpointDistance(
    meters: Double,
    isMetric: Boolean,
): String =
    stringResource(
        if (isMetric) R.string.hike_distance_km else R.string.hike_distance_mi,
        meters / if (isMetric) METERS_PER_KILOMETER else METERS_PER_MILE,
    )

@Composable
private fun checkpointElevation(
    meters: Double,
    isMetric: Boolean,
): String =
    stringResource(
        if (isMetric) R.string.hike_elevation_m else R.string.hike_elevation_ft,
        (meters * if (isMetric) 1.0 else FEET_PER_METER).roundToInt(),
    )

@Composable
private fun checkpointDuration(seconds: Double): String {
    val minutes = (seconds.coerceAtLeast(0.0) / 60.0).roundToInt()
    return if (minutes < 60) {
        stringResource(R.string.hike_duration_min, minutes)
    } else {
        stringResource(R.string.hike_duration_hours, minutes / 60, minutes % 60)
    }
}

private fun Double.roundToLong(): Long = kotlin.math.round(this).toLong()

private val CLOCK_FORMAT: DateTimeFormatter get() = PhoneClockFormat.time
private const val CALLOUT_WIDTH = 264
private const val TAIL_WIDTH = 20
private const val TAIL_HEIGHT = 10
private const val EDGE_MARGIN = 12

/** Room between the flag's centre and the tail tip, so the 16 dp flag stays visible. */
private const val FLAG_CLEARANCE = 18
private const val ETA_REFRESH_MILLIS = 30_000L
private const val METERS_PER_KILOMETER = 1_000.0
private const val METERS_PER_MILE = 1_609.344
private const val FEET_PER_METER = 3.28084
