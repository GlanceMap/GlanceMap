package com.glancemap.glancemapcompanionapp.map.routeanalysis

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.measure.formatPhoneMapMeasuredDistance
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapCardStyle
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapFloatingCard
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPopupCloseButton
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPromptCard
import com.glancemap.glancemapcompanionapp.map.popups.phoneMapResultCardPlacement

/**
 * The compact route analyser card: the GPX name with a point B pill, then one row per section between the start,
 * A, B, your position ([you], when on the track) and the end, in track order.
 */
@Composable
internal fun BoxScope.PhoneMapRouteAnalysisPopup(
    analysis: PhoneMapRouteAnalysis,
    you: PhoneMapRouteAnalysisYou?,
    isMetric: Boolean,
    selectingPointB: Boolean,
    actions: PhoneMapRouteAnalysisCardActions,
) {
    if (selectingPointB) {
        PhoneMapPromptCard(
            title = stringResource(R.string.map_route_analyzer_select_point_b),
            hint = stringResource(R.string.map_route_analyzer_select_point_b_hint),
            onCancel = actions.onDismiss,
        )
        return
    }
    val sections = phoneMapRouteAnalysisSections(analysis, you?.fromStart)
    PhoneMapFloatingCard(
        alignment = Alignment.TopCenter,
        modifier = Modifier.phoneMapResultCardPlacement().testTag("map-result-card"),
        style = PhoneMapCardStyle(verticalSpacing = 2, contentPadding = 12),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(width = 4.dp, height = 18.dp)
                    .background(Color(analysis.settings.trackColorArgb), RoundedCornerShape(2.dp)),
            )
            Text(
                text = analysis.displayName,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            )
            PointBPill(hasPointB = analysis.pointB != null, actions = actions)
            Spacer(Modifier.width(8.dp))
            PhoneMapPopupCloseButton(actions.onDismiss, stringResource(R.string.common_action_close), size = 32)
        }
        SectionsTable(sections, phoneMapRouteAnalysisHighlightIndex(sections), isMetric)
    }
}

@Composable
private fun PointBPill(
    hasPointB: Boolean,
    actions: PhoneMapRouteAnalysisCardActions,
) {
    val padding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
    val modifier = Modifier.height(28.dp)
    if (hasPointB) {
        val description = stringResource(R.string.map_route_analyzer_remove_point_b)
        OutlinedButton(
            onClick = actions.onRemovePointB,
            modifier = modifier.semantics { contentDescription = description },
            contentPadding = padding,
        ) {
            Text(
                text = stringResource(R.string.map_route_analyzer_remove_point_b_label),
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
    } else {
        val description = stringResource(R.string.map_route_analyzer_add_point_b)
        Button(
            onClick = actions.onSelectPointB,
            modifier = modifier.semantics { contentDescription = description },
            contentPadding = padding,
        ) {
            Text(
                text = stringResource(R.string.map_route_analyzer_add_point_b_label),
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
    }
}

@Composable
private fun SectionsTable(
    sections: List<PhoneMapRouteAnalysisSection>,
    highlightIndex: Int,
    isMetric: Boolean,
) {
    val start = stringResource(R.string.map_route_analyzer_start_mark)
    val end = stringResource(R.string.map_route_analyzer_end_mark)
    val you = stringResource(R.string.map_route_analyzer_your_position)
    Column(
        modifier = Modifier.padding(start = 2.dp, end = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))
                HeaderIcon(Icons.Filled.Straighten, R.string.gpx_open_distance, DISTANCE_WIDTH)
                HeaderIcon(Icons.AutoMirrored.Filled.TrendingUp, R.string.gpx_open_ascent, CLIMB_WIDTH)
                HeaderIcon(Icons.AutoMirrored.Filled.TrendingDown, R.string.gpx_open_descent, CLIMB_WIDTH)
                HeaderIcon(Icons.Filled.Schedule, R.string.gpx_open_time, TIME_WIDTH)
            }
        }
        sections.forEachIndexed { index, section ->
            val highlighted = index == highlightIndex
            val color =
                if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            CompositionLocalProvider(
                LocalContentColor provides color,
                LocalTextStyle provides
                    MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = if (highlighted) FontWeight.Medium else FontWeight.Normal,
                    ),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val label = phoneMapRouteAnalysisSectionLabel(section, start, end, you)
                    Row(
                        modifier = Modifier.weight(1f).clearAndSetSemantics { contentDescription = label },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MarkLabel(section.from.letter(start, end))
                        Text(" → ", softWrap = false)
                        MarkLabel(section.to.letter(start, end))
                    }
                    ValueCell(formatPhoneMapMeasuredDistance(section.leg.distanceMeters, isMetric), DISTANCE_WIDTH)
                    ValueCell(formatPhoneMapRouteAnalysisClimb(section.leg.ascentMeters, isMetric), CLIMB_WIDTH)
                    ValueCell(formatPhoneMapRouteAnalysisClimb(section.leg.descentMeters, isMetric), CLIMB_WIDTH)
                    ValueCell(formatPhoneMapRouteAnalysisDuration(section.leg.durationSeconds), TIME_WIDTH)
                }
            }
        }
    }
}

@Composable
private fun HeaderIcon(
    icon: ImageVector,
    @StringRes description: Int,
    width: Dp,
) {
    Box(modifier = Modifier.width(width), contentAlignment = Alignment.CenterEnd) {
        Icon(icon, contentDescription = stringResource(description), modifier = Modifier.size(16.dp))
    }
}

/** A mark's letter, or the location icon for your position. */
@Composable
private fun MarkLabel(letter: String?) {
    if (letter == null) {
        Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(15.dp))
    } else {
        Text(letter, softWrap = false)
    }
}

@Composable
private fun ValueCell(
    text: String,
    width: Dp,
) {
    Text(
        text = text,
        modifier = Modifier.width(width),
        textAlign = TextAlign.End,
        maxLines = 1,
        softWrap = false,
    )
}

private val DISTANCE_WIDTH = 68.dp
private val CLIMB_WIDTH = 48.dp
private val TIME_WIDTH = 46.dp
