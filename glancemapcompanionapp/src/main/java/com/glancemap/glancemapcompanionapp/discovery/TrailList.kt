package com.glancemap.glancemapcompanionapp.discovery

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.measure.formatPhoneMapMeasuredDistance

@Composable
internal fun TrailList(
    state: TrailResultsState,
    inputs: TrailRowInputs,
) {
    Column(Modifier.fillMaxSize()) {
        TrailListHeading(R.string.trails_list_heading, R.string.trails_list_hint)
        TrailListProgress(state.loading)
        LazyColumn(Modifier.fillMaxSize().testTag("trail-list")) {
            items(state.trails, key = { it.trail.id }) { nearby ->
                LaunchedEffect(nearby.trail.id) { inputs.loadSummary(nearby.trail) }
                TrailRow(
                    nearby.trail,
                    trailRowFacts(nearby, inputs.summaries[nearby.trail.id], inputs.isMetric),
                ) { inputs.onOpen(nearby.trail, nearby.metersAway) }
                HorizontalDivider()
            }
        }
    }
}

/** Grey rows in the shape of the list to come. */
@Composable
internal fun TrailListLoading(onCancel: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }) {
                TrailListHeading(R.string.trails_loading, null)
            }
            OutlinedButton(onCancel) { Text(stringResource(R.string.common_action_cancel)) }
        }
        TrailListProgress(true)
        val tone = MaterialTheme.colorScheme.surfaceContainerHighest
        listOf(0.55f, 0.7f, 0.45f).forEach { width ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(SIGN_SIZE).background(tone, signShape))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.fillMaxWidth(width).height(12.dp).background(tone, signShape))
                    Box(Modifier.fillMaxWidth(width * SECOND_LINE).height(10.dp).background(tone, signShape))
                }
            }
        }
    }
}

@Composable
private fun TrailListHeading(
    title: Int,
    hint: Int?,
) {
    Column(Modifier.padding(vertical = 8.dp)) {
        Text(
            stringResource(title),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
        )
        hint?.let {
            Text(
                stringResource(it),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Keeps its height while idle, so the list does not jump at every refresh. */
@Composable
private fun TrailListProgress(loading: Boolean) {
    if (loading) {
        LinearProgressIndicator(Modifier.fillMaxWidth().height(PROGRESS_HEIGHT))
    } else {
        Spacer(Modifier.height(PROGRESS_HEIGHT))
    }
}

@Composable
private fun TrailRow(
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
                trail.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                facts,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Length, then a ride or the difficulty, then how far the trail is from the middle of the map. */
@Composable
private fun trailRowFacts(
    nearby: NearbyTrail,
    summary: TrailSummary?,
    isMetric: Boolean,
): String {
    val ride = summary?.transport?.firstOrNull()?.shortResource
    val kind =
        when {
            nearby.trail.longDistance -> R.string.trails_row_long_distance
            else -> ride ?: summary?.difficulty?.nameResource
        }
    return listOfNotNull(
        summary?.distanceMeters?.let { formatPhoneMapMeasuredDistance(it, isMetric) },
        kind?.let { stringResource(it) },
        nearby.metersAway?.let { trailDistanceAway(it, isMetric) },
    ).joinToString(" · ")
}

@Composable
internal fun trailDistanceAway(
    meters: Double,
    isMetric: Boolean,
): String = stringResource(R.string.trails_row_away, formatPhoneMapMeasuredDistance(roundedAway(meters), isMetric))

/** The lines are simplified, so the last metres mean nothing. */
private fun roundedAway(meters: Double): Double = (meters / AWAY_STEP_METERS).toLong() * AWAY_STEP_METERS

/** The trail's sign, as it looks on the way; decorative for screen readers, which get the title. */
@Composable
internal fun TrailSignBadge(sign: TrailSign?) {
    val background = sign?.background?.argb?.let(::Color) ?: Color.White
    Box(
        Modifier
            .size(SIGN_SIZE)
            .clip(signShape)
            .background(background)
            .border(1.dp, MaterialTheme.colorScheme.outline, signShape)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        if (sign?.label.isNullOrBlank()) {
            Column {
                sign?.stripes.orEmpty().forEach { stripe ->
                    Box(Modifier.size(width = 22.dp, height = 9.dp).background(Color(stripe.argb)))
                }
            }
        } else {
            Text(
                sign.label,
                color = signTextColor(sign),
                fontSize = if (sign.label.length > SHORT_LABEL) 10.sp else 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}

/** The painted text colour, unless it would disappear on the background. */
private fun signTextColor(sign: TrailSign): Color {
    val background = sign.background ?: TrailSignColor.WHITE
    val text = sign.text?.takeIf { it != background }
    val light = background in setOf(TrailSignColor.WHITE, TrailSignColor.YELLOW, TrailSignColor.ORANGE)
    return Color((text ?: if (light) TrailSignColor.BLACK else TrailSignColor.WHITE).argb)
}

private val SIGN_SIZE = 36.dp
private val PROGRESS_HEIGHT = 4.dp
private val signShape = RoundedCornerShape(8.dp)
private const val SECOND_LINE = 0.7f
private const val SHORT_LABEL = 3
private const val AWAY_STEP_METERS = 50.0
