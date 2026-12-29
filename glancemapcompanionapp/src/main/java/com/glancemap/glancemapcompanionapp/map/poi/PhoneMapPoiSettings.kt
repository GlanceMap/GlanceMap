package com.glancemap.glancemapcompanionapp.map.poi

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

internal enum class PhoneMapPoiIconSize(
    val pixels: Int,
    val storageValue: String,
) {
    SMALL(20, "SMALL"),
    MEDIUM(28, "MEDIUM"),
    LARGE(36, "LARGE"),
    ;

    companion object {
        fun fromStorageValue(
            value: String?,
        ): PhoneMapPoiIconSize =
            when (value) {
                SMALL.storageValue -> SMALL
                MEDIUM.storageValue -> MEDIUM
                LARGE.storageValue -> LARGE
                else -> MEDIUM
            }
    }
}

internal enum class PhoneMapPoiMarkerStyle(
    val storageValue: String,
) {
    BADGE("BADGE"),
    THEME_ICON("THEME_ICON"),
    ;

    companion object {
        fun fromStorageValue(
            value: String?,
        ): PhoneMapPoiMarkerStyle =
            when (value) {
                BADGE.storageValue -> BADGE
                THEME_ICON.storageValue -> THEME_ICON
                else -> BADGE
            }
    }
}

/** Phone equivalent of the watch POI appearance and popup settings. */
internal data class PhoneMapPoiSettings(
    val iconSize: PhoneMapPoiIconSize = PhoneMapPoiIconSize.MEDIUM,
    val markerStyle: PhoneMapPoiMarkerStyle = PhoneMapPoiMarkerStyle.BADGE,
    /** Huts, shelters and peaks also show zoomed out, where the map otherwise shows no POIs. */
    val showFromFar: Boolean = true,
    val linkGpxWaypointPoiFolders: Boolean = true,
    val poiListTapToCenterEnabled: Boolean = true,
    val popupAutoCloseEnabled: Boolean = true,
    val popupTimeoutSeconds: Int = DEFAULT_PHONE_MAP_POI_POPUP_TIMEOUT_SECONDS,
    /** False keeps the pin of a tapped map feature after its popup closes, until another map tap. */
    val tapPinClosesWithPopup: Boolean = false,
) {
    fun normalized(): PhoneMapPoiSettings =
        copy(
            popupTimeoutSeconds =
                popupTimeoutSeconds.coerceIn(
                    MIN_PHONE_MAP_POI_POPUP_TIMEOUT_SECONDS,
                    MAX_PHONE_MAP_POI_POPUP_TIMEOUT_SECONDS,
                ),
        )
}

internal class PhoneMapPoiSettingsPreferences(
    private val preferences: SharedPreferences,
) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE),
    )

    /** [PhoneMapPoiSettings.showFromFar] now, then after each change or a reset to defaults, which reports no key. */
    fun showFromFar(): Flow<Boolean> =
        callbackFlow {
            val listener =
                SharedPreferences.OnSharedPreferenceChangeListener { changed, key ->
                    if (key == null || key == KEY_SHOW_FROM_FAR) trySend(changed.getBoolean(KEY_SHOW_FROM_FAR, true))
                }
            preferences.registerOnSharedPreferenceChangeListener(listener)
            trySend(preferences.getBoolean(KEY_SHOW_FROM_FAR, true))
            awaitClose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
        }

    fun load(): PhoneMapPoiSettings {
        val settings =
            PhoneMapPoiSettings(
                iconSize =
                    PhoneMapPoiIconSize.fromStorageValue(
                        preferences.getString(KEY_ICON_SIZE, PhoneMapPoiIconSize.MEDIUM.storageValue),
                    ),
                markerStyle =
                    PhoneMapPoiMarkerStyle.fromStorageValue(
                        preferences.getString(KEY_MARKER_STYLE, PhoneMapPoiMarkerStyle.BADGE.storageValue),
                    ),
                showFromFar = preferences.getBoolean(KEY_SHOW_FROM_FAR, true),
                linkGpxWaypointPoiFolders = preferences.getBoolean(KEY_LINK_GPX_WAYPOINT_POI_FOLDERS, true),
                poiListTapToCenterEnabled = preferences.getBoolean(KEY_POI_LIST_TAP_TO_CENTER_ENABLED, true),
                popupAutoCloseEnabled = preferences.getBoolean(KEY_POPUP_AUTO_CLOSE_ENABLED, true),
                popupTimeoutSeconds =
                    preferences.getInt(
                        KEY_POPUP_TIMEOUT_SECONDS,
                        DEFAULT_PHONE_MAP_POI_POPUP_TIMEOUT_SECONDS,
                    ),
                tapPinClosesWithPopup = preferences.getBoolean(KEY_TAP_PIN_CLOSES_WITH_POPUP, false),
            ).normalized()
        save(settings)
        return settings
    }

    fun save(settings: PhoneMapPoiSettings): PhoneMapPoiSettings {
        val normalized = settings.normalized()
        preferences
            .edit()
            .putString(KEY_ICON_SIZE, normalized.iconSize.storageValue)
            .putString(KEY_MARKER_STYLE, normalized.markerStyle.storageValue)
            .putBoolean(KEY_SHOW_FROM_FAR, normalized.showFromFar)
            .putBoolean(KEY_LINK_GPX_WAYPOINT_POI_FOLDERS, normalized.linkGpxWaypointPoiFolders)
            .putBoolean(KEY_POI_LIST_TAP_TO_CENTER_ENABLED, normalized.poiListTapToCenterEnabled)
            .putBoolean(KEY_POPUP_AUTO_CLOSE_ENABLED, normalized.popupAutoCloseEnabled)
            .putInt(KEY_POPUP_TIMEOUT_SECONDS, normalized.popupTimeoutSeconds)
            .putBoolean(KEY_TAP_PIN_CLOSES_WITH_POPUP, normalized.tapPinClosesWithPopup)
            .apply()
        return normalized
    }

    private companion object {
        const val KEY_POI_LIST_TAP_TO_CENTER_ENABLED = "poi_list_tap_to_center_enabled"
        const val PREFERENCES_NAME = "phone_map_poi_settings"
        const val KEY_ICON_SIZE = "icon_size"
        const val KEY_MARKER_STYLE = "marker_style"
        const val KEY_SHOW_FROM_FAR = "show_from_far"
        const val KEY_LINK_GPX_WAYPOINT_POI_FOLDERS = "link_gpx_waypoint_poi_folders"
        const val KEY_POPUP_AUTO_CLOSE_ENABLED = "popup_auto_close_enabled"
        const val KEY_POPUP_TIMEOUT_SECONDS = "popup_timeout_seconds"
        const val KEY_TAP_PIN_CLOSES_WITH_POPUP = "tap_pin_closes_with_popup"
    }
}

internal const val DEFAULT_PHONE_MAP_POI_POPUP_TIMEOUT_SECONDS = 5
internal const val MIN_PHONE_MAP_POI_POPUP_TIMEOUT_SECONDS = 1
internal const val MAX_PHONE_MAP_POI_POPUP_TIMEOUT_SECONDS = 20
