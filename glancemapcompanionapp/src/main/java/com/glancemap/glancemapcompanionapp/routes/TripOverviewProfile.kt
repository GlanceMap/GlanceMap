package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.hike.ElevationLineScale
import com.glancemap.glancemapcompanionapp.hike.elevationLineStroke

/** Lays the hiking days end to end in day order; days off take no distance. */
internal fun List<TripOverviewStage>.tripProfile(): List<TripOverviewProfileStage> {
    var offset = 0.0
    return mapNotNull { stage ->
        val profile = stage.ui?.profile?.takeIf { it.totalDistanceMeters > 0.0 } ?: return@mapNotNull null
        val start = offset
        offset += profile.totalDistanceMeters
        TripOverviewProfileStage(
            dayId = stage.day.id,
            colorArgb = stage.colorArgb,
            startMeters = start,
            endMeters = offset,
            points = profile.points.map { (start + it.distanceFromDayStartMeters) to it.elevationMeters },
            completed = stage.day.completed,
            dayNumber = stage.day.dayNumber,
        )
    }
}

/** The day under a tap at [fraction] (0–1) of the profile's width. */
internal fun List<TripOverviewProfileStage>.dayAtFraction(fraction: Float): String? {
    val total = lastOrNull()?.endMeters?.takeIf { it > 0.0 } ?: return null
    val distance = fraction.coerceIn(0f, 1f) * total
    return (firstOrNull { distance < it.endMeters } ?: last()).dayId
}

/** Elevation on the trip axis, interpolated between the profile's points; null where the GPX has none. */
internal fun List<TripOverviewProfileStage>.elevationAt(tripMeters: Double): Double? {
    val points = flatMap(TripOverviewProfileStage::points)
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
 * that night along the GPX shared by its two linked stages and reports the new finish on release. Long trips
 * zoom with a pinch, and one finger pans when it does not grab a night.
 */
@Composable
internal fun TripOverviewProfile(
    stages: List<TripOverviewStage>,
    selectedDayId: String?,
    onSelectDay: (String) -> Unit,
    nights: TripNightEditing,
) {
    val profile = remember(stages) { stages.tripProfile() }
    if (profile.isEmpty()) return
    val handles = remember(stages, profile) { stages.nightHandles(profile) }
    val total = profile.last().endMeters
    val interaction = remember(total) { TripProfileInteraction(total) }
    val haptics = LocalHapticFeedback.current
    SideEffect {
        interaction.profile = profile
        interaction.handles = handles
        interaction.selectedDayId = selectedDayId
        interaction.onSelectDay = onSelectDay
        interaction.onMoveNight = nights.onMove
        interaction.onDragNight = nights.onDrag
        interaction.onGrab = { haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
    }
    // A day picked from the chips or the map slides into view at the current zoom.
    LaunchedEffect(selectedDayId, profile) { interaction.reveal(profile, selectedDayId) }
    ProfileEdgeAutoScrollEffect(interaction.edge)
    val description = stringResource(R.string.trip_tab_profile_description)
    val text = rememberTextMeasurer()
    val colors =
        TripProfileColors(
            baseline = MaterialTheme.colorScheme.outlineVariant,
            marker = MaterialTheme.colorScheme.surface,
            label = MaterialTheme.colorScheme.onSurfaceVariant,
            selectedLabel = MaterialTheme.colorScheme.onSurface,
            labelStyle = MaterialTheme.typography.labelSmall,
        )
    val dragLine = MaterialTheme.colorScheme.onSurface
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val zoomable = total > MIN_ZOOMABLE_METERS
        val zoomLabels = profileZoomLabels()
        TripOverviewProfileHeader(interaction, handles.isNotEmpty(), nights.onUndo)
        Box {
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(PROFILE_HEIGHT)
                    .clipToBounds()
                    .testTag("trip-trip-profile")
                    .semantics {
                        contentDescription = description
                        if (zoomable) {
                            profileZoomActions(zoomLabels, interaction.window.isZoomed(total), interaction::zoomBy)
                        }
                    }.tripProfileGestures(interaction, HANDLE_REACH),
            ) {
                val window = interaction.window
                val drag = interaction.drag
                drawElevationGuides(profile, window, colors, text)
                drawTripProfile(profile, window, selectedDayId, colors, drag?.handle?.dayId)
                drawSelectedHighPoint(profile, window, selectedDayId, colors, text)
                drawNightHandles(profile, window, drag, colors, dragLine)
            }
            // Above the lowest altitude label, which sits on the bottom guide at the left.
            TripProfileFitButton(interaction, total, Modifier.align(Alignment.BottomStart).padding(bottom = 16.dp))
        }
        TripOverviewDayLabels(profile, interaction.window, selectedDayId, colors, text)
    }
}

/** What a night's dot does: [onMove] on release, [onDrag] while it moves; [onUndo] puts the last move back. */
internal class TripNightEditing(
    val onMove: (TripNightDrag) -> Unit,
    val onDrag: (TripNightDrag?) -> Unit = {},
    /** Null when there is nothing to undo. */
    val onUndo: (() -> Unit)? = null,
)

/** The row above the profile: the drag hint and undo. It keeps one height, so undo does not move the profile. */
@Composable
private fun TripOverviewProfileHeader(
    interaction: TripProfileInteraction,
    hasNights: Boolean,
    onUndo: (() -> Unit)?,
) {
    if (!hasNights && onUndo == null) return
    Row(Modifier.height(PROFILE_HEADER_HEIGHT), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { if (hasNights) TripNightDragLabel(interaction.drag) }
        onUndo?.let { undo ->
            IconButton(onClick = undo, modifier = Modifier.testTag("trip-undo-night")) {
                Icon(Icons.AutoMirrored.Filled.Undo, stringResource(R.string.trip_tab_undo))
            }
        }
    }
}

/** One line above the profile: how to move a night, or the two days' new lengths while one is dragged. */
@Composable
private fun TripNightDragLabel(drag: TripNightDrag?) {
    Text(
        if (drag == null) {
            stringResource(R.string.trip_tab_drag_hint)
        } else {
            stringResource(
                R.string.trip_tab_drag_preview,
                drag.handle.dayNumber,
                drag.dayMeters.toTripPlanDistance(),
                drag.handle.nextDayNumber,
                drag.nextDayMeters.toTripPlanDistance(),
            )
        },
        style = MaterialTheme.typography.labelMedium,
        color = if (drag == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
        maxLines = 1,
    )
}

internal class TripProfileColors(
    val baseline: Color,
    val marker: Color,
    val label: Color,
    val selectedLabel: Color,
    val labelStyle: TextStyle,
)

/** Maps trip distance and elevation to canvas pixels; shared by the lines, the night dots and the drag preview. */
internal class TripProfileScale(
    scope: DrawScope,
    profile: List<TripOverviewProfileStage>,
    private val window: TripProfileWindow,
) {
    private val elevations = profile.flatMap { stage -> stage.points.mapNotNull { it.second } }
    private val low = elevations.minOrNull() ?: 0.0
    private val width = scope.size.width
    private val heights =
        with(scope) {
            ElevationLineScale(
                lowest = low,
                highest = elevations.maxOrNull() ?: low,
                top = (SELECTED_MARKER_RADIUS + HIGH_POINT_LABEL_SPACE).toPx(),
                bottom = size.height - 2f,
                lineWidth = PROFILE_STROKE.toPx(),
            )
        }

    fun x(tripMeters: Double) = (window.fractionOf(tripMeters) * width).toFloat()

    fun y(elevation: Double?) = heights.y(elevation ?: low)
}

private fun DrawScope.drawTripProfile(
    profile: List<TripOverviewProfileStage>,
    window: TripProfileWindow,
    selectedDayId: String?,
    colors: TripProfileColors,
    draggedDayId: String?,
) {
    val scale = TripProfileScale(this, profile, window)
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
        drawPath(path, color, style = elevationLineStroke(PROFILE_STROKE.toPx()))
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
    profile: List<TripOverviewProfileStage>,
    window: TripProfileWindow,
    drag: TripNightDrag?,
    colors: TripProfileColors,
    dragLine: Color,
) {
    drag ?: return
    val scale = TripProfileScale(this, profile, window)
    val stage = profile.firstOrNull { it.dayId == drag.handle.dayId }
    val target = drag.targetTripMeters
    val x = scale.x(target)
    drawLine(dragLine.copy(alpha = DRAG_LINE_ALPHA), Offset(x, 0f), Offset(x, size.height), MARKER_STROKE.toPx())
    val centre = Offset(x, scale.y(profile.elevationAt(target)))
    val color = stage?.let { Color(it.colorArgb) } ?: dragLine
    drawNightMoon(centre, SELECTED_MARKER_RADIUS.toPx(), color, colors.marker)
}

private val PROFILE_HEIGHT = 112.dp
private val PROFILE_HEADER_HEIGHT = 40.dp

/** Above the line: the high point's triangle and altitude. */
private val HIGH_POINT_LABEL_SPACE = 18.dp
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

/** Trips shorter than this fit the profile well enough and offer no zoom action. */
private const val MIN_ZOOMABLE_METERS = 6_000.0
private const val DONE_STAGE_ALPHA = 0.4f
