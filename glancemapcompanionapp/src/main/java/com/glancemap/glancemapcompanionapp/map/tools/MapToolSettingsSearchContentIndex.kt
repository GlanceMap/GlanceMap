package com.glancemap.glancemapcompanionapp.map.tools

import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.tools.MapToolFeatureSettingsSection as Section

// The Maps, GPX and POI settings in the settings search; see settingsSearchIndex.

internal fun mapSettingsEntries(): List<MapToolSettingsSearchEntry> =
    searchPage(
        page = MapToolSettingsPage(MapTool.MAPS),
        summary = emptyList(),
        settings =
            listOf(
                searchSetting(R.string.map_tools_maps_marker_position),
                searchSetting(R.string.map_tools_maps_auto_recenter),
            ),
    ) +
        searchPage(
            page = MapToolSettingsPage(MapTool.MAPS, Section.MAP_3D),
            summary = listOf(R.string.map_tools_maps_settings_3d_summary, R.string.map_tools_maps_3d_hiking_theme),
            settings =
                listOf(
                    searchSetting(R.string.map_tools_maps_3d_elevation_colors),
                    searchSetting(R.string.map_tools_maps_3d_relief_strength),
                ),
        ) +
        searchPage(
            page = MapToolSettingsPage(MapTool.MAPS, Section.MAP_DISPLAY),
            summary = listOf(R.string.map_tools_maps_settings_display_summary),
            settings = mapDisplaySettings(),
        ) +
        searchPage(
            page = MapToolSettingsPage(MapTool.MAPS, Section.MAP_ONLINE),
            summary = listOf(R.string.map_tools_maps_settings_online_summary),
        ) +
        searchPage(
            page = MapToolSettingsPage(MapTool.MAPS, Section.MAP_DATA),
            summary = listOf(R.string.map_tools_maps_settings_data_summary, R.string.map_source_select_map_folder),
            settings =
                listOf(
                    searchSetting(R.string.map_source_import_local_map),
                    searchSetting(R.string.map_routing_folder_heading),
                ),
        ) +
        searchPage(
            page = MapToolSettingsPage(MapTool.MAPS, Section.MAP_TERRAIN),
            summary = listOf(R.string.map_tools_maps_settings_terrain_summary),
            settings =
                listOf(
                    searchSetting(R.string.map_tools_maps_import_elevation),
                    searchSetting(R.string.map_elevation_folder_heading),
                    searchSetting(R.string.map_tools_maps_online_elevation),
                    searchSetting(R.string.map_tools_maps_dem_source),
                ),
        )

private fun mapDisplaySettings(): List<MapToolSettingsSearchEntry> =
    listOf(
        searchSetting(R.string.phone_map_offline_feature_tap),
        searchSetting(R.string.map_tools_maps_north_indicator),
        searchSetting(R.string.map_tools_maps_zoom_buttons),
        searchSetting(R.string.phone_map_label_size),
        searchSetting(R.string.map_tools_maps_marker_style),
        searchSetting(R.string.map_tools_maps_accuracy_circle),
        searchSetting(R.string.phone_map_toolbar_icons_only),
        // Its rows are folded away until it is opened, so they lead to the section's own name.
        searchSetting(
            R.string.phone_fullscreen_mode,
            listOf(
                R.string.phone_fullscreen_auto_mode,
                R.string.map_tap_to_toggle_toolbar,
                R.string.phone_fullscreen_menu,
                R.string.phone_fullscreen_zoom,
                R.string.phone_fullscreen_north,
                R.string.phone_fullscreen_mode_button,
                R.string.phone_fullscreen_metrics,
                R.string.phone_fullscreen_search,
            ),
        ),
    )

internal fun gpxSettingsEntries(): List<MapToolSettingsSearchEntry> =
    searchPage(
        page = MapToolSettingsPage(MapTool.GPX),
        summary = emptyList(),
        settings =
            listOf(
                searchSetting(R.string.map_tools_gpx_route_analyzer),
                searchSetting(R.string.map_tools_gpx_flat_speed),
                searchSetting(R.string.map_tools_gpx_stamina_adjustment),
                searchSetting(
                    R.string.map_tools_gpx_advanced_eta,
                    listOf(R.string.map_tools_gpx_uphill_rate, R.string.map_tools_gpx_downhill_rate),
                ),
            ),
    ) +
        routeCreationSettingsEntries() +
        searchPage(
            page = MapToolSettingsPage(MapTool.GPX, Section.GPX_APPEARANCE),
            summary = listOf(R.string.map_tools_gpx_settings_appearance_summary),
            settings =
                listOf(
                    searchSetting(R.string.map_tools_gpx_track_color),
                    searchSetting(R.string.map_tools_gpx_track_direction),
                    searchSetting(R.string.gpx_appearance_width),
                    searchSetting(R.string.gpx_appearance_opacity),
                ),
        ) +
        searchPage(
            page = MapToolSettingsPage(MapTool.GPX, Section.GPX_ELEVATION_FILTER),
            summary = listOf(R.string.phone_gpx_advanced_filter_folder_summary),
            settings =
                listOf(
                    searchSetting(R.string.phone_gpx_filter_auto_adjust),
                    searchSetting(R.string.phone_gpx_filter_smoothing),
                    searchSetting(R.string.phone_gpx_filter_noise),
                    searchSetting(R.string.phone_gpx_filter_trend),
                ),
        ) +
        searchPage(
            page = MapToolSettingsPage(MapTool.GPX, Section.GPX_SOURCES),
            summary = listOf(R.string.map_tools_gpx_settings_sources_summary),
            settings = listOf(searchSetting(R.string.map_tools_gpx_settings_folder_heading)),
        )

private fun routeCreationSettingsEntries(): List<MapToolSettingsSearchEntry> =
    searchPage(
        page = MapToolSettingsPage(MapTool.GPX, Section.GPX_TOOLS),
        summary = listOf(R.string.phone_gpx_tools_summary),
        settings =
            listOf(
                searchSetting(R.string.phone_route_type),
                searchSetting(R.string.phone_route_online_title),
                searchSetting(R.string.phone_route_flatter),
                searchSetting(R.string.phone_route_forest, activity = PhoneActivityProfile.HIKE),
                searchSetting(R.string.phone_route_ferries),
                searchSetting(R.string.phone_route_live_online_fallback),
            ),
    ) +
        searchPage(
            page = MapToolSettingsPage(MapTool.GPX, Section.GPX_ROUTING_ADVANCED),
            summary = listOf(R.string.phone_route_advanced_hike_summary),
            settings =
                listOf(
                    searchSetting(R.string.phone_route_marked),
                    searchSetting(R.string.phone_route_paths),
                    searchSetting(R.string.phone_route_max_difficulty),
                    searchSetting(R.string.phone_route_preferred_difficulty),
                ),
            activity = PhoneActivityProfile.HIKE,
        )

internal fun poiSettingsEntries(): List<MapToolSettingsSearchEntry> =
    searchPage(
        page = MapToolSettingsPage(MapTool.POI),
        summary = emptyList(),
        settings =
            listOf(
                searchSetting(R.string.map_tools_poi_icon_size),
                searchSetting(R.string.map_tools_poi_marker_style),
                searchSetting(R.string.phone_poi_list_tap_to_center),
                searchSetting(R.string.map_tools_poi_link_gpx_waypoint_folders),
                searchSetting(R.string.map_tools_poi_popup_auto_close),
                searchSetting(R.string.map_tools_tap_pin_closes_with_popup),
            ),
    ) +
        searchPage(
            page = MapToolSettingsPage(MapTool.POI, Section.POI_SOURCES),
            summary = listOf(R.string.map_tools_poi_settings_sources_summary, R.string.phone_poi_folder_select),
        )
