@file:Suppress("FunctionNaming")

package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/** Lays the hiking days end to end in day order; days off take no distance. */
internal fun List<MissionTripStage>.tripProfile(): List<MissionTripProfileStage> {
    var offset = 0.0
    return mapNotNull { stage ->
        val profile = stage.ui?.profile?.takeIf { it.totalDistanceMeters > 0.0 } ?: return@mapNotNull null
        val start = offset
        offset += profile.totalDistanceMeters
        MissionTripProfileStage(
            dayId = stage.day.id,
            colorArgb = stage.colorArgb,
            startMeters = start,
            endMeters = offset,
            points = profile.points.map { (start + it.distanceFromDayStartMeters) to it.elevationMeters },
        )
    }
}

/** The day under a tap at [fraction] (0–1) of the profile's width. */
internal fun List<MissionTripProfileStage>.dayAtFraction(fraction: Float): String? {
    val total = lastOrNull()?.endMeters?.takeIf { it > 0.0 } ?: return null
    val distance = fraction.coerceIn(0f, 1f) * total
    return (firstOrNull { distance < it.endMeters } ?: last()).dayId
}

@Composable
internal fun MissionTripProfile(
    stages: List<MissionTripStage>,
    selectedDayId: String?,
    onSelectDay: (String) -> Unit,
) {
    val profile = remember(stages) { stages.tripProfile() }
    if (profile.isEmpty()) return
    val latestProfile by rememberUpdatedState(profile)
    val latestOnSelect by rememberUpdatedState(onSelectDay)
    val description = stringResource(R.string.mission_tab_profile_description)
    val baseline = MaterialTheme.colorScheme.outlineVariant
    val marker = MaterialTheme.colorScheme.surface
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(PROFILE_HEIGHT)
            .testTag("mission-trip-profile")
            .semantics { contentDescription = description }
            .pointerInput(Unit) {
                detectTapGestures { tap -> latestProfile.dayAtFraction(tap.x / size.width)?.let(latestOnSelect) }
            },
    ) {
        drawTripProfile(profile, selectedDayId, baseline, marker)
    }
}

private fun DrawScope.drawTripProfile(
    profile: List<MissionTripProfileStage>,
    selectedDayId: String?,
    baseline: Color,
    marker: Color,
) {
    val total = profile.last().endMeters
    val elevations = profile.flatMap { stage -> stage.points.mapNotNull { it.second } }
    val low = elevations.minOrNull() ?: 0.0
    val span = ((elevations.maxOrNull() ?: 0.0) - low).takeIf { it > 0.0 } ?: 1.0
    val top = MARKER_RADIUS.toPx() + 2f
    val chartHeight = size.height - top - 2f

    fun x(distance: Double) = (distance / total * size.width).toFloat()

    fun y(elevation: Double?) = top + chartHeight * (1f - (((elevation ?: low) - low) / span).toFloat())
    drawLine(baseline, Offset(0f, size.height - 1f), Offset(size.width, size.height - 1f))
    profile.forEach { stage ->
        val color = Color(stage.colorArgb)
        if (stage.dayId == selectedDayId) {
            drawRect(
                color.copy(alpha = SELECTED_SHADE_ALPHA),
                topLeft = Offset(x(stage.startMeters), 0f),
                size = Size(x(stage.endMeters) - x(stage.startMeters), size.height),
            )
        }
        val path = Path()
        stage.points.forEachIndexed { index, (distance, elevation) ->
            if (index == 0) path.moveTo(x(distance), y(elevation)) else path.lineTo(x(distance), y(elevation))
        }
        drawPath(path, color, style = Stroke(width = PROFILE_STROKE.toPx()))
    }
    // Night stops: the end of every hiking day, drawn last so they sit on top of the lines.
    profile.forEach { stage ->
        val centre = Offset(x(stage.endMeters), y(stage.points.lastOrNull()?.second))
        val selected = stage.dayId == selectedDayId
        val radius = (if (selected) SELECTED_MARKER_RADIUS else MARKER_RADIUS).toPx()
        drawCircle(marker, radius, centre)
        drawCircle(Color(stage.colorArgb), radius, centre, style = Stroke(width = MARKER_STROKE.toPx()))
    }
}

private val PROFILE_HEIGHT = 96.dp
private val PROFILE_STROKE = 2.5.dp
private val MARKER_RADIUS = 5.dp
private val SELECTED_MARKER_RADIUS = 8.dp
private val MARKER_STROKE = 2.dp
private const val SELECTED_SHADE_ALPHA = 0.14f
