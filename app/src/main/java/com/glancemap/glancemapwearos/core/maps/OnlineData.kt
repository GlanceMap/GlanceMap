package com.glancemap.glancemapwearos.core.maps

import kotlinx.coroutines.flow.MutableStateFlow

/** What is online right now, for code that has no access to the settings or must answer at once. */
internal object OnlineData {
    /** Elevation for the area in view is fetched by itself while an online map is shown. */
    @Volatile var elevation = false

    /** Routes may be calculated by BRouter's server. */
    @Volatile var routing = false

    /** The height in metres at a latitude and longitude whose elevation area is still on its way; null otherwise. */
    @Volatile var heightWhileLoading: (Double, Double) -> Double? = { _, _ -> null }

    /** An online map is on the screen: the chosen one, or one standing in for a map file. */
    val mapShown = MutableStateFlow(false)
}
