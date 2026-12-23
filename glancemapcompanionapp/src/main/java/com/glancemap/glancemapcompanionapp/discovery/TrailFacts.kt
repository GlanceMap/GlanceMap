package com.glancemap.glancemapcompanionapp.discovery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.hike.hikeDistance
import com.glancemap.glancemapcompanionapp.hike.hikeDuration
import com.glancemap.glancemapcompanionapp.hike.phoneHikeElevationText
import com.glancemap.trailcore.profile.TrailRouteProfile

/** A trail's numbers, height graph and notices; the expanded panel adds everything else known about it. */
@Composable
internal fun TrailFacts(
    trail: PublishedTrail,
    display: FindTrailsDisplay,
) {
    val profile = trail.profile ?: return
    val climb = profile.takeIf { trail.hasReliableClimb }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TrailNumbers(profile, climb, display.isMetric)
        climb?.let { TrailHeightGraph(it, display.isMetric) }
        trail.transport.forEach { TrailNotice(it.messageResource) }
        if (trail.hasGaps) TrailNotice(R.string.trails_gaps)
        if (display.expanded) {
            TrailMoreFacts(trail, climb, display.isMetric)
            if (climb != null) TrailNotice(R.string.trails_estimates)
        }
    }
}

/** "104.1 km · ↑3111 ↓3047 m · 30 h 19 min" on one card, as an Activity shows its position and forecast. */
@Composable
private fun TrailNumbers(
    profile: TrailRouteProfile,
    climb: TrailRouteProfile?,
    metric: Boolean,
) {
    val length = hikeDistance(profile.totalDistanceMeters, metric)
    val shown = mutableListOf(length)
    val spoken = mutableListOf(stringResource(R.string.trails_fact_length) to length)
    climb?.let {
        val ascent = phoneHikeElevationText(it.totalAscentMeters, metric)
        val descent = phoneHikeElevationText(it.totalDescentMeters, metric)
        val time = hikeDuration(it.estimatedDurationSeconds)
        shown += "↑${ascent.substringBefore(' ')} ↓$descent"
        shown += time
        spoken += stringResource(R.string.trails_fact_climb) to ascent
        spoken += stringResource(R.string.trails_fact_descent) to descent
        spoken += stringResource(R.string.trails_fact_time) to time
    }
    val description = spoken.joinToString { (label, value) -> "$label $value" }
    Surface(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Text(
            // A line that is too long breaks between two numbers, never inside one.
            shown.joinToString(" · ") { it.replace(' ', NO_BREAK_SPACE) },
            Modifier
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .testTag("trail-numbers")
                .semantics { contentDescription = description },
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
private fun TrailNotice(message: Int) {
    Text(stringResource(message), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun TrailMoreFacts(
    trail: PublishedTrail,
    climb: TrailRouteProfile?,
    metric: Boolean,
) {
    if (trail.description.isNotBlank()) Text(trail.description, style = MaterialTheme.typography.bodyMedium)
    trail.difficulty?.let {
        val text = "${stringResource(it.nameResource)}. ${stringResource(it.adviceResource)}"
        TrailFactLine(R.string.trails_fact_difficulty, text)
    }
    trail.isLoop?.let { loop ->
        val type = if (loop) R.string.trails_type_loop else R.string.trails_type_one_way
        TrailFactLine(R.string.trails_fact_type, stringResource(type))
    }
    climb?.points?.mapNotNull { it.elevationMeters }?.maxOrNull()?.let {
        TrailFactLine(R.string.trails_fact_highest, phoneHikeElevationText(it, metric))
    }
    if (trail.surfaces.isNotEmpty()) {
        val shares = trail.surfaces.map { stringResource(it.surface.shareResource, it.percent) }
        TrailFactLine(R.string.trails_fact_surface, shares.joinToString(" · "))
    }
    val marking = listOfNotNull(trail.sign?.label, trail.signDescription).filter(String::isNotBlank)
    if (marking.isNotEmpty()) TrailFactLine(R.string.trails_fact_marked, marking.joinToString(", "))
    TrailFactLine(R.string.trails_fact_conditions, stringResource(R.string.trails_conditions_text))
}

@Composable
private fun TrailFactLine(
    label: Int,
    value: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(label),
                Modifier.weight(LABEL_WEIGHT),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(value, Modifier.weight(1f - LABEL_WEIGHT), style = MaterialTheme.typography.bodyMedium)
        }
        HorizontalDivider()
    }
}

private const val NO_BREAK_SPACE = '\u00A0'
private const val LABEL_WEIGHT = 0.3f
