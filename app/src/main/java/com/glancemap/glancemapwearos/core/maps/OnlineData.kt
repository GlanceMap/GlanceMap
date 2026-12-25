package com.glancemap.glancemapwearos.core.maps

import kotlinx.coroutines.flow.MutableStateFlow

/**
 * What is online right now, for code that has no access to the settings or must answer at once.
 * All of it stays false outside the online map trial.
 */
internal object OnlineData {
    /** Elevation for the area in view is fetched by itself while an online map is shown. */
    @Volatile var elevation = false

    /** Routes may be calculated by BRouter's server. */
    @Volatile var routing = false

    /** An online map is on the screen: the chosen one, or one standing in for a map file. */
    val mapShown = MutableStateFlow(false)
}
