@file:Suppress("FunctionNaming")

package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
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
            completed = stage.day.completed,
        )
    }
}

/** The day under a tap at [fraction] (0–1) of the profile's width. */
internal fun List<MissionTripProfileStage>.dayAtFraction(fraction: Float): String? {
    val total = lastOrNull()?.endMeters?.takeIf { it > 0.0 } ?: return null
    val distance = fraction.coerceIn(0f, 1f) * total
    return (firstOrNull { distance < it.endMeters } ?: last()).dayId
}

/** Elevation on the trip axis, interpolated between the profile's points; null where the GPX has none. */
internal fun List<MissionTripProfileStage>.elevationAt(tripMeters: Double): Double? {
    val points = flatMap(MissionTripProfileStage::points)
    val after = points.indexOfFirst { it.first >= tripMeters }
    val to = points.getOrNull(after) ?: points.lastOrNull()
    val from = points.getOrNull(after - 1) ?: to
    val fromElevation = from?.second
    val toElevation = to?.second
    val span = (to?.first ?: 0.0) - (from?.first ?: 0.0)
    return if (fromElevation == null || toElevation == null || span <= 0.0) {
        toElevation ?: fromElevation
    } else {
        fromElevation + (tripMeters - requireNotNull(from).first) / span * (toElevation - fromElevation)
    }
}

/**
 * The whole trip's elevation, coloured per day. Tapping selects a day; dragging a night's dot sideways moves
 * that night along the GPX shared by its two linked stages and reports the new finish on release.
 */
@Composable
internal fun MissionTripProfile(
    stages: List<MissionTripStage>,
    selectedDayId: String?,
    onSelectDay: (String) -> Unit,
    onMoveNight: (MissionNightDrag) -> Unit,
    onDragNight: (MissionNightDrag?) -> Unit = {},
) {
    val profile = remember(stages) { stages.tripProfile() }
    if (profile.isEmpty()) return
    val handles = remember(stages, profile) { stages.nightHandles(profile) }
    var drag by remember { mutableStateOf<MissionNightDrag?>(null) }
    val latestProfile by rememberUpdatedState(profile)
    val latestHandles by rememberUpdatedState(handles)
    val latestOnSelect by rememberUpdatedState(onSelectDay)
    val latestOnMove by rememberUpdatedState(onMoveNight)
    val latestOnDrag by rememberUpdatedState(onDragNight)

    // The map follows the 50 m snapped target, not every pixel of the finger, and hears when the drag ends.
    fun show(next: MissionNightDrag?) {
        if (next?.targetTripMeters != drag?.targetTripMeters) latestOnDrag(next)
        drag = next
    }
    val haptics = LocalHapticFeedback.current
    val description = stringResource(R.string.mission_tab_profile_description)
    val colors = TripProfileColors(MaterialTheme.colorScheme.outlineVariant, MaterialTheme.colorScheme.surface)
    val dragLine = MaterialTheme.colorScheme.onSurface
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (handles.isNotEmpty()) MissionNightDragLabel(drag)
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(PROFILE_HEIGHT)
                .testTag("mission-trip-profile")
                .semantics { contentDescription = description }
                .pointerInput(Unit) {
                    detectTapGestures { tap -> latestProfile.dayAtFraction(tap.x / size.width)?.let(latestOnSelect) }
                }.pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { start ->
                            val metersPerPx = latestProfile.last().endMeters / size.width
                            latestHandles
                                .grabbedAt(start.x * metersPerPx, HANDLE_REACH.toPx() * metersPerPx)
                                ?.let { handle ->
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    show(MissionNightDrag(handle, handle.tripMeters))
                                }
                        },
                        onDragEnd = {
                            drag?.takeIf(MissionNightDrag::moved)?.let(latestOnMove)
                            show(null)
                        },
                        onDragCancel = { show(null) },
                        onHorizontalDrag = { change, amountPx ->
                            drag?.let { current ->
                                change.consume()
                                val metersPerPx = latestProfile.last().endMeters / size.width
                                val dragged = current.draggedTripMeters + amountPx * metersPerPx
                                show(current.copy(draggedTripMeters = dragged))
                            }
                        },
                    )
                },
        ) {
            drawTripProfile(profile, selectedDayId, colors, drag?.handle?.dayId)
            drawNightHandles(profile, drag, colors, dragLine)
        }
    }
}

/** One line above the profile: how to move a night, or the two days' new lengths while one is dragged. */
@Composable
private fun MissionNightDragLabel(drag: MissionNightDrag?) {
    Text(
        if (drag == null) {
            stringResource(R.string.mission_tab_drag_hint)
        } else {
            stringResource(
                R.string.mission_tab_drag_preview,
                drag.handle.dayNumber,
                drag.dayMeters.toMissionPlanDistance(),
                drag.handle.nextDayNumber,
                drag.nextDayMeters.toMissionPlanDistance(),
            )
        },
        style = MaterialTheme.typography.labelMedium,
        color = if (drag == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
        maxLines = 1,
    )
}

private class TripProfileColors(
    val baseline: Color,
    val marker: Color,
)

/** Maps trip distance and elevation to canvas pixels; shared by the lines, the night dots and the drag preview. */
private class TripProfileScale(
    scope: DrawScope,
    profile: List<MissionTripProfileStage>,
) {
    private val total = profile.last().endMeters
    private val elevations = profile.flatMap { stage -> stage.points.mapNotNull { it.second } }
    private val low = elevations.minOrNull() ?: 0.0
    private val span = ((elevations.maxOrNull() ?: 0.0) - low).takeIf { it > 0.0 } ?: 1.0
    private val width = scope.size.width
    private val top = with(scope) { SELECTED_MARKER_RADIUS.toPx() } + 2f
    private val chartHeight = scope.size.height - top - 2f

    fun x(tripMeters: Double) = (tripMeters / total * width).toFloat()

    fun y(elevation: Double?) = top + chartHeight * (1f - (((elevation ?: low) - low) / span).toFloat())
}

private fun DrawScope.drawTripProfile(
    profile: List<MissionTripProfileStage>,
    selectedDayId: String?,
    colors: TripProfileColors,
    draggedDayId: String?,
) {
    val scale = TripProfileScale(this, profile)
    drawLine(colors.baseline, Offset(0f, size.height - 1f), Offset(size.width, size.height - 1f))
    profile.forEach { stage ->
        val color = Color(stage.colorArgb).copy(alpha = if (stage.completed) DONE_STAGE_ALPHA else 1f)
        if (stage.dayId == selectedDayId) {
            drawRect(
                color.copy(alpha = SELECTED_SHADE_ALPHA),
                topLeft = Offset(scale.x(stage.startMeters), 0f),
                size = Size(scale.x(stage.endMeters) - scale.x(stage.startMeters), size.height),
            )
        }
        val path = Path()
        stage.points.forEachIndexed { index, (distance, elevation) ->
            if (index == 0) {
                path.moveTo(scale.x(distance), scale.y(elevation))
            } else {
                path.lineTo(scale.x(distance), scale.y(elevation))
            }
        }
        drawPath(path, color, style = Stroke(width = PROFILE_STROKE.toPx()))
    }
    // Night stops: the end of every hiking day but the last, as a moon, drawn last so they sit on top of the
    // lines. The trip's finish keeps a plain ring. A night being dragged is drawn where it would land instead.
    profile.forEachIndexed { index, stage ->
        if (stage.dayId == draggedDayId) return@forEachIndexed
        val centre = Offset(scale.x(stage.endMeters), scale.y(stage.points.lastOrNull()?.second))
        val radius = (if (stage.dayId == selectedDayId) SELECTED_MARKER_RADIUS else MARKER_RADIUS).toPx()
        if (index == profile.lastIndex) {
            drawCircle(colors.marker, radius, centre)
            drawCircle(Color(stage.colorArgb), radius, centre, style = Stroke(width = MARKER_STROKE.toPx()))
        } else {
            drawNightMoon(centre, radius, Color(stage.colorArgb), colors.marker)
        }
    }
}

/** A night stop: a crescent moon inside a ring in the day's colour. */
private fun DrawScope.drawNightMoon(
    centre: Offset,
    radius: Float,
    color: Color,
    background: Color,
) {
    drawCircle(background, radius, centre)
    drawCircle(color, radius, centre, style = Stroke(width = MARKER_STROKE.toPx()))
    val moon = radius * MOON_SIZE
    drawCircle(color, moon, centre)
    val shift = moon * MOON_SHADOW_SHIFT
    drawCircle(background, moon * MOON_SHADOW_SIZE, centre + Offset(shift, -shift))
}

/** While a night is dragged, its moon follows the finger along the profile, with a guide line under it. */
private fun DrawScope.drawNightHandles(
    profile: List<MissionTripProfileStage>,
    drag: MissionNightDrag?,
    colors: TripProfileColors,
    dragLine: Color,
) {
    drag ?: return
    val scale = TripProfileScale(this, profile)
    val stage = profile.firstOrNull { it.dayId == drag.handle.dayId }
    val target = drag.targetTripMeters
    val x = scale.x(target)
    drawLine(dragLine.copy(alpha = DRAG_LINE_ALPHA), Offset(x, 0f), Offset(x, size.height), MARKER_STROKE.toPx())
    val centre = Offset(x, scale.y(profile.elevationAt(target)))
    val color = stage?.let { Color(it.colorArgb) } ?: dragLine
    drawNightMoon(centre, SELECTED_MARKER_RADIUS.toPx(), color, colors.marker)
}

private val PROFILE_HEIGHT = 96.dp
private val PROFILE_STROKE = 2.5.dp
private val MARKER_RADIUS = 7.dp
private val SELECTED_MARKER_RADIUS = 9.dp
private val MARKER_STROKE = 2.dp

/** Crescent proportions inside a night's ring: moon radius, then the offset shadow disc that cuts it. */
private const val MOON_SIZE = 0.62f
private const val MOON_SHADOW_SIZE = 0.85f
private const val MOON_SHADOW_SHIFT = 0.45f
private const val DRAG_LINE_ALPHA = 0.5f

/** How far from a night's dot a drag may start and still grab it. */
private val HANDLE_REACH = 28.dp
private const val SELECTED_SHADE_ALPHA = 0.14f
private const val DONE_STAGE_ALPHA = 0.4f
