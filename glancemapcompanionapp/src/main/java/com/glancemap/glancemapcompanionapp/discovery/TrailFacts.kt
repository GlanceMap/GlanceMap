package com.glancemap.glancemapcompanionapp.discovery

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.guidance.formatGuidanceDuration
import com.glancemap.glancemapcompanionapp.map.measure.formatPhoneMapElevation
import com.glancemap.glancemapcompanionapp.map.measure.formatPhoneMapMeasuredDistance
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
        TrailNumbers(trail, profile, climb, display)
        climb?.let { TrailHeights(it, display.isMetric) }
        trail.transport.forEach { TrailNotice(it.messageResource) }
        if (trail.hasGaps) TrailNotice(R.string.trails_gaps)
        if (display.expanded) {
            TrailMoreFacts(trail)
            if (climb != null) TrailNotice(R.string.trails_estimates)
        }
    }
}

@Composable
private fun TrailNumbers(
    trail: PublishedTrail,
    profile: TrailRouteProfile,
    climb: TrailRouteProfile?,
    display: FindTrailsDisplay,
) {
    val context = LocalContext.current
    val metric = display.isMetric
    val length = R.string.trails_fact_length to formatPhoneMapMeasuredDistance(profile.totalDistanceMeters, metric)
    val time =
        climb?.let {
            R.string.trails_fact_time to formatGuidanceDuration(context, it.estimatedDurationSeconds.toLong())
        }
    val ascent = climb?.let { R.string.trails_fact_climb to formatPhoneMapElevation(it.totalAscentMeters, metric) }
    val descent = climb?.let { R.string.trails_fact_descent to formatPhoneMapElevation(it.totalDescentMeters, metric) }
    if (!display.expanded) {
        TrailNumberRow(listOfNotNull(length, time, ascent, descent))
        return
    }
    val type =
        trail.isLoop?.let { loop ->
            R.string.trails_fact_type to
                stringResource(if (loop) R.string.trails_type_loop else R.string.trails_type_one_way)
        }
    val highest =
        climb?.points?.mapNotNull { it.elevationMeters }?.maxOrNull()?.let {
            R.string.trails_fact_highest to formatPhoneMapElevation(it, metric)
        }
    TrailNumberRow(listOfNotNull(length, time, type))
    listOfNotNull(ascent, descent, highest).takeIf { it.isNotEmpty() }?.let { TrailNumberRow(it) }
}

@Composable
private fun TrailNumberRow(numbers: List<Pair<Int, String>>) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        numbers.forEach { (label, value) ->
            Surface(
                Modifier.weight(1f).semantics(mergeDescendants = true) {},
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
            ) {
                Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                    Text(stringResource(label), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun TrailHeights(
    profile: TrailRouteProfile,
    isMetric: Boolean,
) {
    val heights = remember(profile) { profile.points.map { checkNotNull(it.elevationMeters) } }
    val description = stringResource(R.string.trails_profile)
    val line = MaterialTheme.colorScheme.primary
    val area = MaterialTheme.colorScheme.secondaryContainer
    Column {
        Canvas(
            Modifier.fillMaxWidth().height(72.dp).semantics {
                contentDescription = description
                role = Role.Image
            },
        ) {
            val lowest = heights.min()
            val span = (heights.max() - lowest).coerceAtLeast(MIN_HEIGHT_SPAN_METERS)
            val outline = Path()
            heights.forEachIndexed { index, height ->
                val x = size.width * (profile.cumulativeDistanceMeters[index] / profile.totalDistanceMeters).toFloat()
                val y = size.height * (1f - ((height - lowest) / span).toFloat() * GRAPH_FILL)
                if (index == 0) outline.moveTo(x, y) else outline.lineTo(x, y)
            }
            val fill =
                Path().apply {
                    addPath(outline)
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
            drawPath(fill, area)
            drawPath(outline, line, style = Stroke(width = 2.dp.toPx(), join = StrokeJoin.Round))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val start = formatPhoneMapElevation(heights.first(), isMetric)
            val end = formatPhoneMapElevation(heights.last(), isMetric)
            Text(stringResource(R.string.trails_profile_start, start), style = MaterialTheme.typography.labelSmall)
            Text(stringResource(R.string.trails_profile_end, end), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun TrailNotice(message: Int) {
    Text(stringResource(message), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun TrailMoreFacts(trail: PublishedTrail) {
    if (trail.description.isNotBlank()) Text(trail.description, style = MaterialTheme.typography.bodyMedium)
    trail.difficulty?.let {
        val text = "${stringResource(it.nameResource)}. ${stringResource(it.adviceResource)}"
        TrailFactLine(R.string.trails_fact_difficulty, text)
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

/** A nearly flat trail stays nearly flat in the graph. */
private const val MIN_HEIGHT_SPAN_METERS = 50.0
private const val GRAPH_FILL = 0.92f
private const val LABEL_WEIGHT = 0.3f
