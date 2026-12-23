package com.glancemap.glancemapcompanionapp.discovery

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.guidance.formatGuidanceDuration
import com.glancemap.glancemapcompanionapp.map.measure.formatPhoneMapElevation
import com.glancemap.glancemapcompanionapp.map.measure.formatPhoneMapMeasuredDistance

@Composable
internal fun TrailRow(
    trail: PublishedTrail,
    facts: String,
    onOpen: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TrailSignBadge(trail.sign)
        Column(Modifier.weight(1f)) {
            Text(
                trailTitle(trail),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            // Always two lines high, so the list stays still when a trail's facts arrive.
            Text(
                facts,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                minLines = FACT_LINES,
                maxLines = FACT_LINES,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The trail's name. A number alone only repeats the sign beside it, so it is called "Trail 22". */
@Composable
internal fun trailTitle(trail: PublishedTrail): String {
    val onlyNumber = trail.title == trail.sign?.label
    return if (onlyNumber) stringResource(R.string.trails_numbered, trail.title) else trail.title
}

/**
 * What is known, the most useful first, as the end is cut where two lines are not enough: length, time and climb, loop
 * or A to B, a ride or the difficulty, how far it is from the middle of the map, and who publishes it where several do.
 */
@Composable
internal fun trailRowFacts(
    nearby: NearbyTrail,
    inputs: TrailRowInputs,
): String {
    val summary = inputs.summaries.known[nearby.trail.id]
    val isMetric = inputs.isMetric
    val ride = summary?.transport?.firstOrNull()?.shortResource
    val kind =
        when {
            nearby.trail.longDistance -> R.string.trails_row_long_distance
            else -> ride ?: summary?.difficulty?.nameResource
        }
    return listOfNotNull(
        summary?.distanceMeters?.let { formatPhoneMapMeasuredDistance(it, isMetric) },
        summary?.climb?.let { formatGuidanceDuration(LocalContext.current, it.seconds.toLong()) },
        summary?.climb?.let {
            stringResource(R.string.trails_row_climb, formatPhoneMapElevation(it.ascentMeters, isMetric))
        },
        nearby.endsWith(summary)?.isLoop?.let { stringResource(trailShapeName(it)) },
        kind?.let { stringResource(it) },
        nearby.metersAway?.let { trailDistanceAway(it, isMetric) },
        // Where all trails come from one source, the credit below the list already names it.
        nearby.trail.source.origin.label
            .takeIf { inputs.origins.size > 1 },
    ).joinToString(" · ") { it.replace(' ', NO_BREAK_SPACE) }
}

@Composable
internal fun trailDistanceAway(
    meters: Double,
    isMetric: Boolean,
): String = stringResource(R.string.trails_row_away, formatPhoneMapMeasuredDistance(roundedAway(meters), isMetric))

/** The lines are simplified, so the last metres mean nothing. */
private fun roundedAway(meters: Double): Double = (meters / AWAY_STEP_METERS).toLong() * AWAY_STEP_METERS

private const val FACT_LINES = 2
private const val AWAY_STEP_METERS = 50.0
