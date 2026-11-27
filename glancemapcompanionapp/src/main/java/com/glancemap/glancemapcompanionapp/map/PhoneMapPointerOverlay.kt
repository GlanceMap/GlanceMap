package com.glancemap.glancemapcompanionapp.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.ui.theme.TrailGreen40

@Composable
internal fun BoxScope.phoneMapPointerOverlay(
    showPointer: Boolean,
    poiCreationActive: Boolean,
    pointerCoordinate: PhoneMapCoordinate?,
    onSelectPoiAtPointer: (PhoneMapCoordinate) -> Unit,
    onCancelPoi: () -> Unit,
) {
    if (showPointer || poiCreationActive) {
        phoneMapCrosshairPointer()
    }
    if (poiCreationActive) {
        PhoneMapPromptCard(
            title = stringResource(R.string.map_poi_add_title),
            hint = stringResource(R.string.map_poi_tap_to_add_compact),
            onCancel = onCancelPoi,
            compactTop = true,
            primaryAction =
                PhoneMapPopupAction(
                    label = stringResource(R.string.map_poi_use_pointer),
                    onClick = { pointerCoordinate?.let(onSelectPoiAtPointer) },
                    enabled = pointerCoordinate != null,
                ),
        )
    }
}

/**
 * A hollow ring with a centre dot, in the family of the measurement A/B rings. The map stays visible
 * inside the ring; a white casing keeps it legible on light and dark maps. The dot marks the exact point.
 */
@Composable
private fun BoxScope.phoneMapCrosshairPointer() {
    val description = stringResource(R.string.map_pointer_content_description)
    Canvas(
        modifier =
            Modifier
                .align(Alignment.Center)
                .size(32.dp)
                .semantics { contentDescription = description },
    ) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val ringRadius = 11.dp.toPx()
        drawCircle(Color.White, radius = ringRadius, center = center, style = Stroke(width = 4.5.dp.toPx()))
        drawCircle(TrailGreen40, radius = ringRadius, center = center, style = Stroke(width = 2.dp.toPx()))
        drawCircle(Color.White, radius = 2.5.dp.toPx(), center = center)
        drawCircle(TrailGreen40, radius = 1.5.dp.toPx(), center = center)
    }
}
