package com.glancemap.glancemapcompanionapp.map.controls

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Makes what follows it [touchSize] large and centred, while the layout around it only sees [layoutSize]: a button
 * that is easier to hit, for example with gloves, but looks the same and stays where it was. The part outside
 * [layoutSize] overlaps the neighbours, so it must fit in the gap to them.
 */
internal fun Modifier.phoneMapTouchArea(
    layoutSize: Dp,
    touchSize: Dp,
): Modifier =
    layout { measurable, _ ->
        val size = layoutSize.roundToPx()
        val touch = touchSize.roundToPx()
        val placeable = measurable.measure(Constraints.fixed(touch, touch))
        val offset = (size - touch) / 2
        layout(size, size) { placeable.place(offset, offset) }
    }

/** The zoom buttons' tap area: 8 dp past the 40 dp disc, up to the nearest neighbour's own area. */
internal val PHONE_MAP_ZOOM_TOUCH_SIZE = 56.dp

/** The centre button's tap area; it stands alone, 8 dp above the toolbar. */
internal val PHONE_MAP_MODE_TOUCH_SIZE = 60.dp
