package com.glancemap.glancemapcompanionapp.map.layers

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/** How many maps on screen draw the names now, so that OpenFreeMap is credited exactly while they are shown. */
internal object PhoneNamesOverlayState {
    var mapsDrawing by mutableIntStateOf(0)
}
