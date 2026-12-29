package com.glancemap.glancemapcompanionapp.gpxopen

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxAnalysis
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxElevationSample
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteBounds
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPopupStat
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPopupStatColumn
import com.glancemap.glancemapcompanionapp.map.recording.ActivityMetricFormatter
import com.glancemap.trailcore.geo.GeoPoint
import kotlin.math.PI
import kotlin.math.cos

/** What is in the opened files: one route's figures and profile, or the list of several files. */
@Composable
internal fun PhoneGpxOpenOverview(
    files: List<PhoneGpxOpenFile>,
    choices: PhoneGpxOpenChoices,
    display: PhoneGpxOpenDisplay,
) {
    val single = files.singleOrNull()
    val analysis = single?.analysis
    if (single != null && analysis != null) {
        Row(Modifier.height(112.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TrackShapes(files, display, Modifier.width(132.dp).fillMaxHeight())
            val seconds = single.estimatedSeconds(choices)
            OverviewStats(single, analysis, seconds, display, Modifier.weight(1f).fillMaxHeight())
        }
        ElevationProfile(analysis, display)
    } else {
        TrackShapes(files, display, Modifier.fillMaxWidth().height(120.dp))
        if (files.size > 1) FileList(files, display)
    }
}

@Composable
private fun OverviewStats(
    file: PhoneGpxOpenFile,
    analysis: PhoneMapGpxAnalysis,
    estimatedSeconds: Double?,
    display: PhoneGpxOpenDisplay,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val format = remember(context, display.isMetric) { ActivityMetricFormatter(context, display.isMetric) }
    val hasElevation = analysis.minElevationMeters != null
    val rows =
        listOf(
            listOf(
                PhoneMapPopupStat(
                    stringResource(R.string.gpx_open_distance),
                    format.distance(analysis.totalDistanceMeters),
                ),
                PhoneMapPopupStat(
                    stringResource(R.string.gpx_open_time),
                    "~" + format.duration(estimatedSeconds),
                ),
            ),
            listOf(
                PhoneMapPopupStat(
                    stringResource(R.string.gpx_open_ascent),
                    format.elevation(analysis.totalAscentMeters.takeIf { hasElevation }),
                ),
                PhoneMapPopupStat(
                    stringResource(R.string.gpx_open_descent),
                    format.elevation(analysis.totalDescentMeters.takeIf { hasElevation }),
                ),
            ),
            listOf(
                PhoneMapPopupStat(stringResource(R.string.gpx_open_points), analysis.pointCount.toString()),
                PhoneMapPopupStat(stringResource(R.string.gpx_open_waypoints), file.waypoints.size.toString()),
            ),
        )
    Column(modifier, verticalArrangement = Arrangement.SpaceBetween) {
        rows.forEach { stats ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                stats.forEach { PhoneMapPopupStatColumn(it, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun FileList(
    files: List<PhoneGpxOpenFile>,
    display: PhoneGpxOpenDisplay,
) {
    val context = LocalContext.current
    val format = remember(context, display.isMetric) { ActivityMetricFormatter(context, display.isMetric) }
    var trackIndex = 0
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        files.forEach { file ->
            val color =
                if (file.hasTrack) {
                    Color(phoneGpxOpenColor(trackIndex++, display.trackColorArgb))
                } else {
                    MaterialTheme.colorScheme.primary
                }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(Modifier.size(12.dp).background(color, CircleShape))
                Text(
                    file.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    file.analysis?.let { format.distance(it.totalDistanceMeters) } ?: placesLabel(file.poiCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun TrackShapes(
    files: List<PhoneGpxOpenFile>,
    display: PhoneGpxOpenDisplay,
    modifier: Modifier,
) {
    val bounds = remember(files) { files.mapBounds() } ?: return
    val placeColor = MaterialTheme.colorScheme.primary
    val description = stringResource(R.string.gpx_open_track_shape)
    Canvas(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .semantics {
                contentDescription = description
                role = Role.Image
            }.padding(12.dp),
    ) {
        val projection = ShapeProjection(bounds.center().latitude, size, bounds)
        files.filter(PhoneGpxOpenFile::hasTrack).forEachIndexed { index, file ->
            val path = Path()
            file.points.forEachIndexed { pointIndex, point ->
                val offset = projection.offset(point.location)
                if (pointIndex == 0 || point.startsNewSegment) {
                    path.moveTo(offset.x, offset.y)
                } else {
                    path.lineTo(offset.x, offset.y)
                }
            }
            drawPath(
                path,
                color = Color(phoneGpxOpenColor(index, display.trackColorArgb)),
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
        files.filterNot(PhoneGpxOpenFile::hasTrack).flatMap(PhoneGpxOpenFile::waypoints).forEach { waypoint ->
            drawCircle(placeColor, radius = 3.5.dp.toPx(), center = projection.offset(waypoint.location))
        }
    }
}

/** Fits the bounds into the thumbnail without stretching the track. */
private class ShapeProjection(
    centerLatitude: Double,
    private val size: Size,
    private val bounds: PhoneMapRouteBounds,
) {
    private val longitudeScale = cos(centerLatitude * PI / 180.0)
    private val widthDegrees = (bounds.east - bounds.west) * longitudeScale
    private val heightDegrees = bounds.north - bounds.south
    private val scale =
        minOf(
            if (widthDegrees > 0.0) size.width / widthDegrees else Double.MAX_VALUE,
            if (heightDegrees > 0.0) size.height / heightDegrees else Double.MAX_VALUE,
        ).takeIf { it < Double.MAX_VALUE } ?: 0.0

    fun offset(point: GeoPoint): Offset {
        val x = (point.longitude - bounds.west) * longitudeScale * scale + (size.width - widthDegrees * scale) / 2.0
        val y = (bounds.north - point.latitude) * scale + (size.height - heightDegrees * scale) / 2.0
        return Offset(x.toFloat(), y.toFloat())
    }
}

@Composable
private fun ElevationProfile(
    analysis: PhoneMapGpxAnalysis,
    display: PhoneGpxOpenDisplay,
) {
    val lowest = analysis.minElevationMeters
    val highest = analysis.maxElevationMeters
    if (lowest == null || highest == null || analysis.samples.size < 2) return
    val context = LocalContext.current
    val format = remember(context, display.isMetric) { ActivityMetricFormatter(context, display.isMetric) }
    val color = Color(display.trackColorArgb)
    val description = stringResource(R.string.gpx_open_profile)
    Row(Modifier.fillMaxWidth().height(56.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(
            Modifier
                .weight(1f)
                .fillMaxSize()
                .semantics {
                    contentDescription = description
                    role = Role.Image
                },
        ) {
            val line = Path()
            val area = Path()
            var lastX = 0f
            analysis.samples.forEachIndexed { index, sample ->
                val point = profileOffset(sample, analysis, highest - lowest, size)
                if (index == 0) {
                    line.moveTo(point.x, point.y)
                    area.moveTo(point.x, size.height)
                } else if (sample.startsNewSegment) {
                    line.moveTo(point.x, point.y)
                } else {
                    line.lineTo(point.x, point.y)
                }
                area.lineTo(point.x, point.y)
                lastX = point.x
            }
            area.lineTo(lastX, size.height)
            area.close()
            drawPath(area, color.copy(alpha = 0.14f))
            drawPath(line, color, style = Stroke(width = 2.dp.toPx(), join = StrokeJoin.Round))
        }
        Column(
            Modifier.fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End,
        ) {
            listOf(highest, lowest).forEach { elevation ->
                Text(
                    format.elevation(elevation),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun profileOffset(
    sample: PhoneMapGpxElevationSample,
    analysis: PhoneMapGpxAnalysis,
    elevationSpan: Double,
    size: Size,
): Offset {
    val distance = analysis.totalDistanceMeters.takeIf { it > 0.0 } ?: 1.0
    val lowest = analysis.minElevationMeters ?: 0.0
    val height = if (elevationSpan > 0.0) (sample.elevationMeters - lowest) / elevationSpan else 0.5
    return Offset(
        x = (size.width * sample.distanceMeters / distance).toFloat(),
        y = (size.height * (1.0 - height)).toFloat(),
    )
}
