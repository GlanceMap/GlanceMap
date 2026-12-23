package com.glancemap.glancemapcompanionapp.discovery

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.guidance.formatGuidanceDuration
import com.glancemap.glancemapcompanionapp.map.measure.formatPhoneMapElevation
import com.glancemap.glancemapcompanionapp.map.measure.formatPhoneMapMeasuredDistance

/** The filters scroll away with the list, as half a screen has little room for both. */
@Composable
internal fun TrailList(
    shown: FilteredTrails,
    loading: Boolean,
    inputs: TrailRowInputs,
) {
    var open by rememberSaveable { mutableStateOf<TrailFilterKind?>(null) }
    val clear = {
        open = null
        inputs.onFilters(TrailFilters())
    }
    val menu = TrailFilterMenuState(open, onOpen = { open = it }, onClear = clear)
    Column(Modifier.fillMaxSize()) {
        TrailListProgress(loading || shown.pending > 0)
        LazyColumn(Modifier.fillMaxSize().testTag("trail-list")) {
            item(key = "filters") { TrailFilterBar(shown, inputs, menu) }
            trailRows(shown.matching, inputs)
            if (shown.matching.isEmpty() && shown.pending == 0) {
                item(key = "none") {
                    TrailListNote(
                        R.string.trails_filter_none,
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    OutlinedButton(clear) { Text(stringResource(R.string.trails_filter_clear)) }
                }
            }
            if (shown.unknown.isNotEmpty()) {
                item(key = "unknown") {
                    TrailListNote(R.string.trails_filter_unknown, Modifier.semantics { heading() })
                }
                trailRows(shown.unknown, inputs)
            }
        }
    }
}

/** The trails under the hiker's finger where several share the ground, instead of the whole list. */
@Composable
internal fun PickedTrails(
    picked: List<NearbyTrail>,
    inputs: TrailRowInputs,
    onBack: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.common_action_back))
            }
            Text(
                pluralStringResource(R.plurals.trails_here, picked.size, picked.size),
                Modifier
                    .padding(start = 4.dp)
                    .semantics {
                        heading()
                        liveRegion = LiveRegionMode.Polite
                    },
                style = MaterialTheme.typography.titleMedium,
            )
        }
        LazyColumn(Modifier.fillMaxSize().testTag("trails-here")) { trailRows(picked, inputs) }
    }
}

private fun LazyListScope.trailRows(
    trails: List<NearbyTrail>,
    inputs: TrailRowInputs,
) {
    items(trails, key = { it.trail.id }) { nearby ->
        LaunchedEffect(nearby.trail.id) { inputs.loadSummary(nearby.trail) }
        TrailRow(
            nearby.trail,
            trailRowFacts(nearby, inputs.summaries[nearby.trail.id], inputs.isMetric),
        ) { inputs.onOpen(nearby.trail, nearby.metersAway) }
        HorizontalDivider()
    }
}

@Composable
private fun TrailListNote(
    text: Int,
    modifier: Modifier,
) {
    Text(
        stringResource(text),
        modifier = modifier.padding(top = 16.dp, bottom = 8.dp),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Grey rows in the shape of the list to come. */
@Composable
internal fun TrailListLoading(onCancel: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }) {
                Text(
                    stringResource(R.string.trails_loading),
                    modifier = Modifier.padding(vertical = 8.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                )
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
internal fun trailTitle(trail: PublishedTrail): String = if (trail.title == trail.sign?.label) stringResource(R.string.trails_numbered, trail.title) else trail.title

/**
 * What is known, the most useful first, as the end is cut where two lines are not enough: length, time and climb, loop
 * or A to B, a ride or the difficulty, and how far it is from the middle of the map.
 */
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
        summary?.climb?.let { formatGuidanceDuration(LocalContext.current, it.seconds.toLong()) },
        summary?.climb?.let {
            stringResource(R.string.trails_row_climb, formatPhoneMapElevation(it.ascentMeters, isMetric))
        },
        nearby.endsWith(summary)?.isLoop?.let { stringResource(trailShapeName(it)) },
        kind?.let { stringResource(it) },
        nearby.metersAway?.let { trailDistanceAway(it, isMetric) },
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
private val PROGRESS_HEIGHT = 4.dp
private const val SECOND_LINE = 0.7f
private const val AWAY_STEP_METERS = 50.0
