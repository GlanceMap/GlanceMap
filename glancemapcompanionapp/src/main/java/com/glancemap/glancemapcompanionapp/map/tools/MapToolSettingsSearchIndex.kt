package com.glancemap.glancemapcompanionapp.map.tools

import androidx.annotation.StringRes
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.tools.MapToolFeatureSettingsSection as Section

/** A settings page reached from General settings: its own sections, or the Maps, GPX and POI settings. */
internal data class MapToolSettingsPage(
    val tool: MapTool,
    val section: Section = Section.ROOT,
)

/** One thing the settings search can find: a page, or a setting on it. */
internal data class MapToolSettingsSearchEntry(
    val page: MapToolSettingsPage,
    /** The name as the page shows it. */
    @param:StringRes val label: Int,
    /** Other words that find it: its options, the rows it unfolds, or a page's summary. */
    val related: List<Int> = emptyList(),
    /** Set when the page shows it for this activity only. */
    val activity: PhoneActivityProfile? = null,
    /** The label's first placeholder is the activity, as in "Auto-pause for hike". */
    val namesActivity: Boolean = false,
    val isPage: Boolean = false,
)

/**
 * Everything the settings search finds, in the order of the pages. A new setting needs its entry here;
 * `MapToolSettingsSearchIndexTest` fails until it has one.
 */
internal val settingsSearchIndex: List<MapToolSettingsSearchEntry> by lazy {
    generalSettingsEntries() + activitySettingsEntries() + mapSettingsEntries() + gpxSettingsEntries() +
        poiSettingsEntries()
}

internal fun searchSetting(
    @StringRes label: Int,
    related: List<Int> = emptyList(),
    activity: PhoneActivityProfile? = null,
    namesActivity: Boolean = false,
) = MapToolSettingsSearchEntry(MapToolSettingsPage(MapTool.SETTINGS), label, related, activity, namesActivity)

/** The page itself, then its settings. [activity] limits the whole page. */
internal fun searchPage(
    page: MapToolSettingsPage,
    summary: List<Int>,
    settings: List<MapToolSettingsSearchEntry> = emptyList(),
    activity: PhoneActivityProfile? = null,
): List<MapToolSettingsSearchEntry> {
    val title = page.section.titleResource(page.tool)
    val own = MapToolSettingsSearchEntry(page, title, summary, activity, isPage = true)
    return listOf(own) + settings.map { it.copy(page = page, activity = it.activity ?: activity) }
}

private fun general(section: Section) = MapToolSettingsPage(MapTool.SETTINGS, section)

private fun generalSettingsEntries(): List<MapToolSettingsSearchEntry> =
    searchPage(
        page = general(Section.GENERAL_ACTIVITY),
        summary = emptyList(),
        settings =
            listOf(
                searchSetting(
                    R.string.map_tools_settings_activity_profile,
                    listOf(R.string.map_tools_settings_activity_hike, R.string.map_tools_settings_activity_bike),
                ),
                searchSetting(R.string.map_tools_settings_body_weight),
                searchSetting(R.string.map_tools_settings_backpack_weight, activity = PhoneActivityProfile.HIKE),
                searchSetting(R.string.map_tools_settings_luggage_weight, activity = PhoneActivityProfile.BIKE),
                searchSetting(R.string.map_tools_settings_bike_weight, activity = PhoneActivityProfile.BIKE),
                searchSetting(
                    R.string.map_tools_settings_resting_kcal,
                    listOf(R.string.map_tools_settings_resting_kcal_unit),
                ),
                searchSetting(
                    R.string.map_tools_settings_units,
                    listOf(R.string.map_tools_settings_units_metric, R.string.map_tools_settings_units_imperial),
                ),
                searchSetting(
                    R.string.map_tools_settings_time_format,
                    listOf(R.string.map_tools_settings_time_format_24, R.string.map_tools_settings_time_format_12),
                ),
                searchSetting(R.string.phone_language_label),
            ),
    ) +
        sensorSettingsEntries() +
        dataSettingsEntries()

private fun sensorSettingsEntries(): List<MapToolSettingsSearchEntry> =
    searchPage(
        page = general(Section.GENERAL_GPS),
        summary = listOf(R.string.map_tools_settings_gps_summary),
        settings =
            listOf(
                searchSetting(R.string.phone_rec_gps_preset),
                searchSetting(R.string.phone_rec_screen_on_interval),
                searchSetting(R.string.phone_rec_screen_off_interval),
                searchSetting(
                    R.string.phone_settings_turn_by_turn,
                    listOf(R.string.phone_gps_screen_on, R.string.phone_gps_screen_off),
                ),
            ),
    ) +
        searchPage(
            page = general(Section.GENERAL_COMPASS),
            summary = listOf(R.string.map_tools_maps_compass_summary),
            settings =
                listOf(
                    searchSetting(R.string.map_tools_maps_compass_provider),
                    searchSetting(
                        R.string.map_tools_maps_north_reference,
                        listOf(
                            R.string.map_tools_maps_north_reference_true,
                            R.string.map_tools_maps_north_reference_magnetic,
                        ),
                    ),
                    searchSetting(
                        R.string.map_tools_maps_compass_settings_mode,
                        listOf(R.string.map_tools_maps_compass_heading_source),
                    ),
                    searchSetting(R.string.map_tools_maps_compass_recalibrate),
                ),
        ) +
        searchPage(
            page = general(Section.GENERAL_WEATHER),
            summary = listOf(R.string.weather_settings_summary),
            settings = listOf(searchSetting(R.string.weather_model_setting)),
        )

private fun dataSettingsEntries(): List<MapToolSettingsSearchEntry> =
    // Not a page: the search starts the download itself, as General settings' row does.
    listOf(
        searchSetting(
            R.string.map_tools_settings_download_bundle,
            listOf(R.string.map_tools_settings_download_summary),
        ),
    ) +
        searchPage(
            page = general(Section.GENERAL_HEALTH_CONNECT),
            summary = listOf(R.string.health_connect_settings_summary),
            settings =
                listOf(
                    searchSetting(R.string.health_connect_access_title),
                    searchSetting(R.string.health_connect_auto_title, listOf(R.string.health_connect_auto_details)),
                ),
        ) +
        searchPage(
            page = general(Section.GENERAL_ADVANCED),
            summary =
                listOf(
                    R.string.map_tools_settings_maintenance_heading,
                    R.string.phone_settings_advanced_general_summary,
                ),
            settings =
                listOf(
                    searchSetting(
                        R.string.phone_settings_portrait_lock,
                        listOf(R.string.phone_settings_portrait_lock_summary),
                    ),
                    searchSetting(R.string.map_tools_settings_clear_cache),
                    searchSetting(R.string.map_tools_settings_clear_partial),
                    searchSetting(
                        R.string.map_tools_settings_reset_defaults,
                        listOf(R.string.map_tools_settings_reset_defaults_summary),
                    ),
                ),
        ) +
        searchPage(
            page = general(Section.GENERAL_DATA),
            summary = listOf(R.string.map_tools_settings_storage_title, R.string.map_tools_settings_storage_heading),
            settings = listOf(searchSetting(R.string.map_tools_settings_storage_selector)),
        )

/** REC and turn-by-turn pages of General settings. */
private fun activitySettingsEntries(): List<MapToolSettingsSearchEntry> =
    recordingSettingsEntries() +
        searchPage(
            page = general(Section.GENERAL_TURN_BY_TURN),
            summary = listOf(R.string.phone_settings_turn_by_turn, R.string.phone_settings_turn_by_turn_summary),
            settings =
                listOf(
                    searchSetting(R.string.phone_guidance_compact_popup),
                    searchSetting(R.string.phone_guidance_off_route_alerts),
                    searchSetting(R.string.phone_guidance_haptics),
                    searchSetting(R.string.phone_guidance_voice),
                    searchSetting(R.string.phone_rec_dashboard, listOf(R.string.phone_guidance_dashboard_summary)),
                ),
        ) +
        searchPage(
            page = general(Section.GUIDANCE_ADVANCED),
            summary = listOf(R.string.phone_guidance_advanced_summary),
            settings =
                listOf(
                    searchSetting(R.string.phone_guidance_route_start),
                    searchSetting(R.string.phone_guidance_reverse_suggestion),
                    searchSetting(R.string.phone_guidance_turn_alerts),
                    searchSetting(R.string.phone_guidance_off_route_distance),
                    searchSetting(R.string.phone_guidance_off_route_repeat),
                    searchSetting(R.string.phone_guidance_screen_off_saver),
                    searchSetting(R.string.phone_guidance_elevation_progress),
                ),
        ) +
        searchPage(
            page = general(Section.HIKE_BEST_START),
            summary = emptyList(),
            settings =
                listOf(
                    searchSetting(R.string.hike_best_start_earliest),
                    searchSetting(R.string.hike_best_start_latest),
                    searchSetting(R.string.hike_best_start_daylight),
                    searchSetting(R.string.hike_best_start_priority),
                    searchSetting(R.string.hike_best_start_days_label),
                ),
        )

private fun recordingSettingsEntries(): List<MapToolSettingsSearchEntry> =
    searchPage(
        page = general(Section.GENERAL_RECORDING),
        summary = listOf(R.string.map_tools_settings_recording_summary),
        settings =
            listOf(
                searchSetting(R.string.phone_rec_auto_pause, namesActivity = true),
                searchSetting(R.string.phone_rec_with_guidance),
                searchSetting(R.string.phone_rec_show_saved_activities),
            ),
    ) +
        searchPage(
            page = general(Section.GENERAL_RECORDING_DASHBOARD),
            summary = listOf(R.string.phone_rec_dashboard_summary),
        ) +
        searchPage(
            page = general(Section.GENERAL_RECORDING_SOURCE),
            summary = listOf(R.string.phone_rec_source_summary),
            settings =
                listOf(
                    searchSetting(R.string.phone_rec_elevation_source),
                    searchSetting(R.string.phone_ext_sensors_heading, listOf(R.string.phone_ext_sensors_hint)),
                    searchSetting(
                        R.string.map_tools_settings_sensors_heading,
                        listOf(R.string.phone_rec_sensor_barometer, R.string.phone_rec_sensor_step_counter),
                    ),
                ),
        ) +
        searchPage(
            page = general(Section.GENERAL_RECORDING_ADVANCED),
            summary = listOf(R.string.phone_rec_advanced_summary),
            settings =
                listOf(
                    searchSetting(R.string.phone_rec_smoothing, namesActivity = true),
                    searchSetting(R.string.phone_rec_distance_vibration),
                    searchSetting(R.string.phone_rec_time_vibration),
                ),
        )
