package com.glancemap.glancemapcompanionapp.map.weather

import kotlin.math.roundToInt

/**
 * Colours drawn on the map, the same on every map and theme. The areas are see-through, since the names of offline
 * maps are part of the picture underneath, and the route is a darker shade so it stands out inside its own weather.
 */
internal val WeatherMapKind.areaColor: Int
    get() =
        when (this) {
            WeatherMapKind.RAIN -> 0xFF2F80D8.toInt()
            WeatherMapKind.SNOW -> 0xFF8A6FD1.toInt()
            WeatherMapKind.STORM -> 0xFFD6409F.toInt()
        }

internal val WeatherMapKind.routeColor: Int
    get() =
        when (this) {
            WeatherMapKind.RAIN -> 0xFF0B3F91.toInt()
            WeatherMapKind.SNOW -> 0xFF4B2A9B.toInt()
            WeatherMapKind.STORM -> 0xFF9C0F63.toInt()
        }

/** Stronger rain lies on top of weaker rain, so together they come to about 40, 58 and 70 percent. */
internal val WeatherMapLevel.areaOpacity: Float
    get() =
        when (this) {
            WeatherMapLevel.LIGHT -> 0.40f
            WeatherMapLevel.MODERATE -> 0.30f
            WeatherMapLevel.HEAVY -> 0.30f
        }

/** Only the weakest level has a line around it: where the weather begins. */
internal val WeatherMapShape.hasOutline: Boolean get() = level == WeatherMapLevel.LIGHT

internal const val WEATHER_MAP_OUTLINE_OPACITY = 0.85f
internal const val WEATHER_MAP_OUTLINE_WIDTH_DP = 1.5f

/** The edge of the loaded forecast. */
internal const val WEATHER_MAP_EDGE_COLOR = 0xFF5F6B73.toInt()
internal const val WEATHER_MAP_EDGE_OPACITY = 0.55f
internal const val WEATHER_MAP_EDGE_WIDTH_DP = 1f

/**
 * Up close one forecast cell fills the screen, so the areas fade out between these zoom levels (of 256-pixel tiles)
 * and leave the map clear; the time bar still names the weather.
 */
internal const val WEATHER_MAP_FADE_FROM_ZOOM = 14f
internal const val WEATHER_MAP_FADE_TO_ZOOM = 16f

/** How much of the areas shows at [zoom], from 1 to 0. */
internal fun weatherMapVisibility(zoom: Float): Float {
    val left = WEATHER_MAP_FADE_TO_ZOOM - zoom
    return (left / (WEATHER_MAP_FADE_TO_ZOOM - WEATHER_MAP_FADE_FROM_ZOOM)).coerceIn(0f, 1f)
}

internal fun Int.withOpacity(opacity: Float): Int {
    val alpha = (opacity.coerceIn(0f, 1f) * MAX_CHANNEL).roundToInt()
    return (alpha shl ALPHA_SHIFT) or (this and RGB_MASK)
}

private const val MAX_CHANNEL = 255
private const val ALPHA_SHIFT = 24
private const val RGB_MASK = 0x00FFFFFF
