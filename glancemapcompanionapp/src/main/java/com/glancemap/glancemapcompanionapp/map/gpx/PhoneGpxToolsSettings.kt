package com.glancemap.glancemapcompanionapp.map.gpx

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.layers.summary
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfileSwitch
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettingsPreferences
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsMapSettingPicker
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsMapsToggle
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsSettingsSection
import com.glancemap.trailcore.routing.BRouterHikeProfileParams
import com.glancemap.trailcore.routing.BRouterRoutePreset

internal val phoneGpxToolHikeStyles =
    listOf(
        BRouterRoutePreset.BALANCED_HIKE to R.string.phone_route_balanced_hike,
        BRouterRoutePreset.PREFER_TRAILS to R.string.phone_route_prefer_trails,
        BRouterRoutePreset.PREFER_EASIEST to R.string.phone_route_prefer_easiest,
        BRouterRoutePreset.CUSTOM_HIKE to R.string.phone_route_custom_hike,
    )

internal val phoneGpxToolBikeStyles =
    listOf(
        BRouterRoutePreset.BIKE_TOURING to R.string.phone_route_touring_bike,
        BRouterRoutePreset.BIKE_ROAD to R.string.phone_route_road_bike,
        BRouterRoutePreset.BIKE_QUIET_ROAD to R.string.phone_route_quiet_road_bike,
        BRouterRoutePreset.BIKE_GRAVEL to R.string.phone_route_gravel,
        BRouterRoutePreset.BIKE_MTB to R.string.phone_route_mtb,
    )

internal fun phoneGpxToolStyles(profile: PhoneActivityProfile): List<Pair<BRouterRoutePreset, Int>> =
    when (profile) {
        PhoneActivityProfile.BIKE -> phoneGpxToolBikeStyles
        else -> phoneGpxToolHikeStyles
    }

private val hikingRouteOptions =
    listOf(
        0f to R.string.phone_settings_off,
        0.20f to R.string.phone_route_moderate,
        0.60f to R.string.phone_route_high,
        1f to R.string.phone_route_very_high,
    )
private val pathOptions =
    listOf(
        0f to R.string.phone_route_neutral,
        10f to R.string.phone_route_prefer_paths,
        20f to R.string.phone_route_strong,
    )
private val difficultyOptions =
    listOf(
        1 to R.string.phone_route_t1,
        2 to R.string.phone_route_t2,
        3 to R.string.phone_route_t3,
        4 to R.string.phone_route_t4,
    )

internal val defaultPhoneHikeRouting =
    BRouterHikeProfileParams(
        hikingRoutesPreference = 0.20f,
        pathPreference = 0f,
        sacScaleLimit = 3,
        sacScalePreferred = 1,
        considerForest = false,
    )

internal data class PhoneGpxToolOptions(
    val preset: BRouterRoutePreset,
    val useElevation: Boolean = true,
    val allowFerries: Boolean = false,
    val hike: BRouterHikeProfileParams = defaultPhoneHikeRouting,
)

/** Values the hike style uses, so editing one value of a built-in style starts from what it already does. */
internal fun PhoneGpxToolOptions.effectiveHike(): BRouterHikeProfileParams =
    when (preset) {
        BRouterRoutePreset.CUSTOM_HIKE -> hike
        BRouterRoutePreset.PREFER_TRAILS ->
            hike.copy(
                hikingRoutesPreference = 0.60f,
                pathPreference = 20f,
                sacScaleLimit = 3,
                sacScalePreferred = 2,
            )
        BRouterRoutePreset.PREFER_EASIEST ->
            hike.copy(hikingRoutesPreference = 0f, pathPreference = 0f, sacScaleLimit = 1, sacScalePreferred = 1)
        else -> defaultPhoneHikeRouting.copy(considerForest = hike.considerForest)
    }

/** Route creation defaults. Hike and bike keep separate styles. */
internal class PhoneGpxToolPreferences(
    private val preferences: SharedPreferences,
) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(PHONE_ROUTE_TOOLS_PREFERENCES_NAME, Context.MODE_PRIVATE),
    )

    fun load(profile: PhoneActivityProfile): PhoneGpxToolOptions {
        val styles = phoneGpxToolStyles(profile).map { it.first }
        val saved = preferences.getString(presetKey(profile), null)
        val limit = preferences.getInt(KEY_SAC_LIMIT, defaultPhoneHikeRouting.sacScaleLimit).coerceIn(1, 4)
        return PhoneGpxToolOptions(
            preset = styles.firstOrNull { it.name == saved } ?: styles.first(),
            useElevation = preferences.getBoolean(KEY_USE_ELEVATION, true),
            allowFerries = preferences.getBoolean(KEY_ALLOW_FERRIES, false),
            hike =
                BRouterHikeProfileParams(
                    hikingRoutesPreference =
                        preferences
                            .getFloat(KEY_HIKING_ROUTES, defaultPhoneHikeRouting.hikingRoutesPreference)
                            .coerceIn(0f, 1f),
                    pathPreference =
                        preferences.getFloat(KEY_PATHS, defaultPhoneHikeRouting.pathPreference).coerceIn(0f, 20f),
                    sacScaleLimit = limit,
                    sacScalePreferred =
                        preferences
                            .getInt(KEY_SAC_PREFERRED, defaultPhoneHikeRouting.sacScalePreferred)
                            .coerceIn(1, limit),
                    considerForest = preferences.getBoolean(KEY_FOREST, false),
                ),
        )
    }

    fun save(
        profile: PhoneActivityProfile,
        options: PhoneGpxToolOptions,
    ) {
        preferences
            .edit()
            .putString(presetKey(profile), options.preset.name)
            .putBoolean(KEY_USE_ELEVATION, options.useElevation)
            .putBoolean(KEY_ALLOW_FERRIES, options.allowFerries)
            .putFloat(KEY_HIKING_ROUTES, options.hike.hikingRoutesPreference)
            .putFloat(KEY_PATHS, options.hike.pathPreference)
            .putInt(KEY_SAC_LIMIT, options.hike.sacScaleLimit)
            .putInt(KEY_SAC_PREFERRED, options.hike.sacScalePreferred)
            .putBoolean(KEY_FOREST, options.hike.considerForest)
            .apply()
    }

    /** The Hike | Bike last chosen for a new route; null until one was chosen. */
    fun lastRouteActivity(): PhoneActivityProfile? {
        val saved = preferences.getString(KEY_ROUTE_ACTIVITY, null)
        return saved?.let(PhoneActivityProfile::fromStorageValue)
    }

    fun saveLastRouteActivity(activity: PhoneActivityProfile) {
        preferences.edit().putString(KEY_ROUTE_ACTIVITY, activity.storageValue).apply()
    }

    private fun presetKey(profile: PhoneActivityProfile): String =
        when (profile) {
            PhoneActivityProfile.BIKE -> KEY_BIKE_PRESET
            else -> KEY_HIKE_PRESET
        }

    private companion object {
        const val KEY_ROUTE_ACTIVITY = "route_activity"
        const val KEY_HIKE_PRESET = "hike_preset"
        const val KEY_BIKE_PRESET = "bike_preset"
        const val KEY_USE_ELEVATION = "use_elevation"
        const val KEY_ALLOW_FERRIES = "allow_ferries"
        const val KEY_HIKING_ROUTES = "hike_routes_preference"
        const val KEY_PATHS = "hike_path_preference"
        const val KEY_SAC_LIMIT = "hike_sac_limit"
        const val KEY_SAC_PREFERRED = "hike_sac_preferred"
        const val KEY_FOREST = "hike_consider_forest"
    }
}

internal const val PHONE_ROUTE_TOOLS_PREFERENCES_NAME = "phone_route_tools"

/** What a new route starts as: the last choice, or until there is one the Hike | Bike Record starts with. */
internal fun phoneNewRouteActivity(
    routes: PhoneGpxToolPreferences,
    general: PhoneGeneralSettingsPreferences,
): PhoneActivityProfile = routes.lastRouteActivity() ?: general.load().recordingActivity

/**
 * Route settings > GPX creation, in the watch's order; hike routing details sit in their own folder. Hike | Bike
 * only picks which of the two sets is shown and edited, starting on the one new routes use.
 */
@Composable
internal fun PhoneGpxToolsSettings(onOpenAdvanced: () -> Unit) {
    val context = LocalContext.current
    val preferences = remember(context) { PhoneGpxToolPreferences(context) }
    var profile by rememberSaveable {
        mutableStateOf(phoneNewRouteActivity(preferences, PhoneGeneralSettingsPreferences(context)))
    }
    var options by remember(profile) { mutableStateOf(preferences.load(profile)) }
    val onChange: (PhoneGpxToolOptions) -> Unit = {
        options = it
        preferences.save(profile, it)
    }
    PhoneActivityProfileSwitch(profile, tagPrefix = "route-creation", onSelect = { profile = it })
    val styles = phoneGpxToolStyles(profile).map { (preset, label) -> preset to stringResource(label) }
    MapToolsMapSettingPicker(
        label = stringResource(R.string.phone_route_type),
        selectedLabel = styles.first { it.first == options.preset }.second,
        options = styles,
        onSelect = { onChange(options.copy(preset = it)) },
    )
    PhoneOnlineRoutingToggle()
    MapToolsMapsToggle(
        label = stringResource(R.string.phone_route_flatter),
        checked = options.useElevation,
        onCheckedChange = { onChange(options.copy(useElevation = it)) },
    )
    if (profile != PhoneActivityProfile.BIKE) {
        MapToolsMapsToggle(
            label = stringResource(R.string.phone_route_forest),
            checked = options.hike.considerForest,
            onCheckedChange = { onChange(options.copy(hike = options.hike.copy(considerForest = it))) },
        )
    }
    MapToolsMapsToggle(
        label = stringResource(R.string.phone_route_ferries),
        checked = options.allowFerries,
        onCheckedChange = { onChange(options.copy(allowFerries = it)) },
    )
    if (profile != PhoneActivityProfile.BIKE) {
        MapToolsSettingsSection(
            title = stringResource(R.string.phone_route_advanced_hike),
            summary = stringResource(R.string.phone_route_advanced_hike_summary),
            onClick = onOpenAdvanced,
        )
    }
}

/** GPX creation > Advanced hike routing, reached from the Hike side only. */
@Composable
internal fun PhoneGpxAdvancedRoutingSettings() {
    val context = LocalContext.current
    val preferences = remember(context) { PhoneGpxToolPreferences(context) }
    var options by remember(preferences) { mutableStateOf(preferences.load(PhoneActivityProfile.HIKE)) }
    PhoneGpxAdvancedHikeSettings(options) {
        options = it
        preferences.save(PhoneActivityProfile.HIKE, it)
    }
}

/** Editing any value switches to the custom hike style, as on the watch. */
@Composable
private fun PhoneGpxAdvancedHikeSettings(
    options: PhoneGpxToolOptions,
    onChange: (PhoneGpxToolOptions) -> Unit,
) {
    val hike = options.effectiveHike()
    val onHike: (BRouterHikeProfileParams) -> Unit = {
        onChange(options.copy(preset = BRouterRoutePreset.CUSTOM_HIKE, hike = it))
    }
    PhoneRouteOptionPicker(R.string.phone_route_marked, hikingRouteOptions, hike.hikingRoutesPreference) {
        onHike(hike.copy(hikingRoutesPreference = it))
    }
    PhoneRouteOptionPicker(R.string.phone_route_paths, pathOptions, hike.pathPreference) {
        onHike(hike.copy(pathPreference = it))
    }
    PhoneRouteOptionPicker(R.string.phone_route_max_difficulty, difficultyOptions, hike.sacScaleLimit) {
        onHike(hike.copy(sacScaleLimit = it, sacScalePreferred = hike.sacScalePreferred.coerceAtMost(it)))
    }
    PhoneRouteOptionPicker(R.string.phone_route_preferred_difficulty, difficultyOptions, hike.sacScalePreferred) {
        onHike(hike.copy(sacScalePreferred = it, sacScaleLimit = hike.sacScaleLimit.coerceAtLeast(it)))
    }
}

@Composable
private fun <T> PhoneRouteOptionPicker(
    label: Int,
    options: List<Pair<T, Int>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    val labelled = options.map { (value, text) -> value to stringResource(text) }
    MapToolsMapSettingPicker(
        label = stringResource(label),
        selectedLabel = labelled.firstOrNull { it.first == selected }?.second ?: selected.toString(),
        options = labelled,
        onSelect = onSelect,
    )
}

/** GPX creation > Online routing: BRouter online, or the routing files on this phone. */
@Composable
private fun PhoneOnlineRoutingToggle() {
    val context = LocalContext.current
    val preferences = remember(context) { PhoneGeneralSettingsPreferences(context) }
    var enabled by remember(preferences) { mutableStateOf(preferences.isOnlineRoutingEnabled()) }
    val detail = if (enabled) R.string.phone_route_online_description else R.string.phone_route_offline_description
    MapToolsMapsToggle(
        label = stringResource(R.string.phone_route_online_title),
        checked = enabled,
        onCheckedChange = {
            enabled = it
            preferences.setOnlineRoutingEnabled(it)
        },
    )
    Text(
        stringResource(detail),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
