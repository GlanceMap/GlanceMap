package com.glancemap.glancemapcompanionapp.map.gpx

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.library.libraryCompactDuration
import com.glancemap.glancemapcompanionapp.map.measure.formatPhoneMapMeasuredDistance
import com.glancemap.glancemapcompanionapp.map.overlays.createPhoneMapDotBitmap
import com.glancemap.glancemapcompanionapp.map.poi.phoneMapPopupElevation
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapCardStyle
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapFloatingCard
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPopupCloseButton
import com.glancemap.glancemapcompanionapp.map.popups.phoneMapPlaceCardPlacement
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.icon

/**
 * The tapped GPX track, in the place-card position: its colour, name and trip day, the route's figures, the tapped
 * point, then Open in Activity, Send to watch and Show on map on one row.
 */
@Composable
internal fun BoxScope.PhoneMapGpxTrackCard(
    model: PhoneMapGpxTrackCardModel,
    isMetric: Boolean,
    shownOnMap: Boolean,
    actions: PhoneMapGpxTrackCardActions,
) {
    PhoneMapFloatingCard(
        alignment = Alignment.TopCenter,
        modifier = Modifier.phoneMapPlaceCardPlacement().testTag("map-gpx-track-card"),
        style = PhoneMapCardStyle(verticalSpacing = 8, contentPadding = 10, cornerRadius = 14),
    ) {
        GpxTrackCardHeader(model, actions.onDismiss)
        GpxTrackCardFigures(model, isMetric)
        GpxTrackCardTappedPoint(model, isMetric)
        GpxTrackCardActionRow(model.showSendToWatch, shownOnMap, actions)
    }
}

@Composable
private fun GpxTrackCardHeader(
    model: PhoneMapGpxTrackCardModel,
    onDismiss: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .width(COLOUR_BAR_WIDTH)
                .height(COLOUR_BAR_HEIGHT)
                .clip(RoundedCornerShape(2.dp))
                .background(Color(model.colorArgb)),
        )
        Column(Modifier.weight(1f).padding(horizontal = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = model.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            model.trip?.let { trip ->
                val day = stringResource(R.string.trip_gpx_day, trip.dayNumber)
                Text(
                    text = listOfNotNull(trip.tripName, day).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        PhoneMapPopupCloseButton(onDismiss, stringResource(R.string.common_action_close), CLOSE_BUTTON_SIZE)
    }
}

/** Distance, gain, loss and walking time, as the Library shows them; a dash for a value not known. */
@Composable
private fun GpxTrackCardFigures(
    model: PhoneMapGpxTrackCardModel,
    isMetric: Boolean,
) {
    val stats = model.stats
    val time =
        stats?.durationSeconds?.let { seconds ->
            val compact = libraryCompactDuration(seconds)
            if (stats.estimated) stringResource(R.string.library_route_estimated_time, compact) else compact
        }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        GpxTrackCardFigure(
            Icons.Filled.Route,
            stringResource(R.string.gpx_open_distance),
            stats?.distanceMeters?.let { formatPhoneMapMeasuredDistance(it, isMetric) },
        )
        GpxTrackCardFigure(
            Icons.AutoMirrored.Filled.TrendingUp,
            stringResource(R.string.gpx_open_ascent),
            stats?.ascentMeters?.let { phoneMapPopupElevation(it, isMetric) },
        )
        GpxTrackCardFigure(
            Icons.AutoMirrored.Filled.TrendingDown,
            stringResource(R.string.gpx_open_descent),
            stats?.descentMeters?.let { phoneMapPopupElevation(it, isMetric) },
        )
        GpxTrackCardFigure(Icons.Filled.Schedule, stringResource(R.string.gpx_open_time), time)
    }
}

@Composable
private fun GpxTrackCardFigure(
    icon: ImageVector,
    label: String,
    value: String?,
) {
    val shown = value ?: "—"
    Row(
        modifier = Modifier.clearAndSetSemantics { contentDescription = "$label $shown" },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
        Text(shown, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** The map's ring, then the distance from the start and, where the track has one, the elevation at the tapped point. */
@Composable
private fun GpxTrackCardTappedPoint(
    model: PhoneMapGpxTrackCardModel,
    isMetric: Boolean,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        GpxTrackCardRing(model.colorArgb)
        val distance = formatPhoneMapMeasuredDistance(model.distanceFromStartMeters, isMetric)
        GpxTrackCardPointChip(Icons.Filled.Straighten, stringResource(R.string.map_gpx_card_from_start, distance))
        model.elevationMeters?.let { GpxTrackCardPointChip(Icons.Filled.Terrain, phoneMapPopupElevation(it, isMetric)) }
    }
}

/** The very ring that marks the tapped point on the map, so the row needs no word for it. */
@Composable
private fun GpxTrackCardRing(colorArgb: Int) {
    val density = LocalDensity.current.density
    val ring =
        remember(colorArgb, density) {
            createPhoneMapDotBitmap(Color.White.toArgb(), colorArgb, density).asImageBitmap()
        }
    Image(ring, contentDescription = stringResource(R.string.weather_source_here))
}

/** The live metric chips' icon and colours, in a small pill. */
@Composable
private fun GpxTrackCardPointChip(
    icon: ImageVector,
    text: String,
) {
    Row(
        modifier =
            Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.secondaryContainer)
                .semantics(mergeDescendants = true) {}
                .padding(start = 8.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            maxLines = 1,
        )
    }
}

@Composable
private fun GpxTrackCardActionRow(
    showSendToWatch: Boolean,
    shownOnMap: Boolean,
    actions: PhoneMapGpxTrackCardActions,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Button(
            onClick = actions.onOpenInActivity,
            contentPadding = PaddingValues(horizontal = 8.dp),
            modifier = Modifier.weight(1f).height(ACTION_HEIGHT).testTag("map-gpx-track-open-activity"),
        ) {
            Icon(MapTool.HIKE.icon(), contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(
                stringResource(R.string.day_sheet_open_activity),
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (showSendToWatch) {
            val description = stringResource(R.string.transfer_title_send_to_watch)
            FilledTonalButton(
                onClick = actions.onSendToWatch,
                contentPadding = PaddingValues(horizontal = 10.dp),
                modifier =
                    Modifier
                        .height(ACTION_HEIGHT)
                        .semantics { contentDescription = description }
                        .testTag("map-gpx-track-send-watch"),
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                Icon(Icons.Filled.Watch, contentDescription = null, modifier = Modifier.size(16.dp))
            }
        }
        GpxTrackCardShowOnMap(shownOnMap, actions.onShownOnMap)
    }
}

/** A switch alone, "Show on map" for screen readers: off hides the track and the card stays open; on shows it again. */
@Composable
private fun GpxTrackCardShowOnMap(
    shownOnMap: Boolean,
    onShownOnMap: (Boolean) -> Unit,
) {
    val label = stringResource(R.string.gpx_open_show_on_map)
    Switch(
        checked = shownOnMap,
        onCheckedChange = onShownOnMap,
        modifier = Modifier.semantics { contentDescription = label }.testTag("map-gpx-track-show-on-map"),
    )
}

private val COLOUR_BAR_WIDTH = 4.dp
private val COLOUR_BAR_HEIGHT = 36.dp
private val ACTION_HEIGHT = 36.dp
private const val CLOSE_BUTTON_SIZE = 32
