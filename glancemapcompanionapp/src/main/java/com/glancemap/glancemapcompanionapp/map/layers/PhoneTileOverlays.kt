package com.glancemap.glancemapcompanionapp.map.layers

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.conditions.PhoneOverlayDiagnostics
import com.glancemap.glancemapcompanionapp.map.conditions.PhoneOverlayKind
import com.glancemap.glancemapcompanionapp.map.render.OPEN_STREET_MAP_ATTRIBUTION

internal const val PHONE_SEAMARK_TILE_URL = "https://tiles.openseamap.org/seamark/{z}/{x}/{y}.png"
internal const val PHONE_SEAMARK_ATTRIBUTION =
    "<a href=\"https://www.openseamap.org/\">© OpenSeaMap contributors</a> " +
        "(<a href=\"https://creativecommons.org/licenses/by-sa/2.0/\">CC BY-SA 2.0</a>) | " +
        "$OPEN_STREET_MAP_ATTRIBUTION | " +
        "Not for navigational use"

/** The Web Mercator box of the requested tile, filled in for WMS services that draw any area on request. */
internal const val PHONE_TILE_OVERLAY_BBOX = "{bbox-epsg-3857}"

private const val WAYMARKED_ATTRIBUTION =
    "<a href=\"https://waymarkedtrails.org/\">© Waymarked Trails</a> " +
        "(<a href=\"https://creativecommons.org/licenses/by-sa/3.0/\">CC BY-SA 3.0</a>) | " +
        OPEN_STREET_MAP_ATTRIBUTION

/**
 * Transparent online layers drawn over the base map, online or offline, under the app's own tracks and POIs.
 * An overlay shows every one of its [sources] that covers a part of the visible map.
 */
internal enum class PhoneTileOverlay(
    val id: String,
    @param:StringRes val label: Int,
    @param:StringRes val note: Int,
    val sources: List<PhoneOverlaySource>,
    val diagnosticKind: PhoneOverlayKind,
    /** Why the overlay cannot be shown where none of its [sources] has data; null when one covers the world. */
    val outsideBlock: LayerOverlayBlock? = null,
) {
    HIKING_ROUTES(
        id = "hiking_routes",
        label = R.string.map_layer_overlay_hiking_routes,
        note = R.string.map_layer_overlay_hiking_routes_note,
        sources =
            listOf(
                PhoneOverlaySource(
                    id = "hiking_routes",
                    url = "https://tile.waymarkedtrails.org/hiking/{z}/{x}/{y}.png",
                    attribution = WAYMARKED_ATTRIBUTION,
                ),
            ),
        diagnosticKind = PhoneOverlayKind.HIKING_ROUTES,
    ),

    /** Waymarked Trails' winter layer: ski touring, snowshoe, Nordic and sledding routes. */
    WINTER_ROUTES(
        id = "winter_routes",
        label = R.string.map_layer_overlay_winter_routes,
        note = R.string.map_layer_overlay_winter_routes_note,
        sources =
            listOf(
                PhoneOverlaySource(
                    id = "winter_routes",
                    url = "https://tile.waymarkedtrails.org/slopes/{z}/{x}/{y}.png",
                    attribution = WAYMARKED_ATTRIBUTION,
                ),
            ),
        diagnosticKind = PhoneOverlayKind.WINTER_ROUTES,
    ),
    SKI_PISTES(
        id = "ski_pistes",
        label = R.string.map_layer_overlay_ski_pistes,
        note = R.string.map_layer_overlay_ski_pistes_note,
        sources =
            listOf(
                PhoneOverlaySource(
                    id = "ski_pistes",
                    url = "https://tiles.opensnowmap.org/pistes/{z}/{x}/{y}.png",
                    attribution =
                        "<a href=\"https://www.opensnowmap.org/\">© OpenSnowMap</a> " +
                            "(<a href=\"https://creativecommons.org/licenses/by-sa/2.0/\">CC BY-SA 2.0</a>) | " +
                            OPEN_STREET_MAP_ATTRIBUTION,
                ),
            ),
        diagnosticKind = PhoneOverlayKind.SKI_PISTES,
    ),

    /** Public GPS traces uploaded to OpenStreetMap: shows where people actually walk. */
    GPS_TRACES(
        id = "gps_traces",
        label = R.string.map_layer_overlay_gps_traces,
        note = R.string.map_layer_overlay_gps_traces_note,
        sources =
            listOf(
                PhoneOverlaySource(
                    id = "gps_traces",
                    url = "https://gps.tile.openstreetmap.org/lines/{z}/{x}/{y}.png",
                    maxZoom = 20,
                    attribution =
                        "<a href=\"https://www.openstreetmap.org/traces\">GPS traces © OpenStreetMap contributors</a>",
                ),
            ),
        diagnosticKind = PhoneOverlayKind.GPS_TRACES,
    ),

    /** Usually open to walkers, with rules of their own. */
    PARKS(
        id = "parks",
        label = R.string.map_layer_overlay_parks,
        note = R.string.map_layer_overlay_parks_note,
        sources = PARK_SOURCES,
        diagnosticKind = PhoneOverlayKind.PARKS,
        outsideBlock = LayerOverlayBlock.PARKS_AREA,
    ),

    /** Stay out or keep to the trails: the opposite of a park for a walker, so an overlay of its own. */
    QUIET_ZONES(
        id = "quiet_zones",
        label = R.string.map_layer_overlay_quiet_zones,
        note = R.string.map_layer_overlay_quiet_zones_note,
        sources = QUIET_ZONE_SOURCES,
        diagnosticKind = PhoneOverlayKind.QUIET_ZONES,
        outsideBlock = LayerOverlayBlock.QUIET_ZONES_AREA,
    ),
    SEAMARKS(
        id = "seamarks",
        label = R.string.map_layer_overlay_seamarks,
        note = R.string.map_layer_overlay_seamarks_note,
        sources =
            listOf(
                PhoneOverlaySource(
                    id = "seamarks",
                    url = PHONE_SEAMARK_TILE_URL,
                    attribution = PHONE_SEAMARK_ATTRIBUTION,
                ),
            ),
        diagnosticKind = PhoneOverlayKind.SEAMARKS,
    ),
}

/**
 * The saved choice of tile overlays. A choice is kept while the overlay cannot be shown. Sea marks keep their
 * original preference file and key, so a choice saved before the other overlays existed carries over.
 */
@Stable
internal class PhoneTileOverlayPreferences(
    private val preferences: SharedPreferences,
    private val seamarkPreferences: SharedPreferences = preferences,
) {
    var enabled by mutableStateOf(load())
        private set

    /** Names are text layers, not tile images, so they are not a [PhoneTileOverlay]; see [namesOverlaySpec]. */
    var namesEnabled by mutableStateOf(preferences.getBoolean(NAMES_KEY, false))
        private set

    fun updateNames(value: Boolean) {
        if (value == namesEnabled) return
        PhoneOverlayDiagnostics.layer(PhoneOverlayKind.NAMES, on = value)
        namesEnabled = value
        preferences.edit().putBoolean(NAMES_KEY, value).apply()
    }

    fun isEnabled(overlay: PhoneTileOverlay): Boolean = overlay in enabled

    fun update(
        overlay: PhoneTileOverlay,
        value: Boolean,
    ) {
        if (value == isEnabled(overlay)) return
        PhoneOverlayDiagnostics.layer(overlay.diagnosticKind, on = value)
        enabled = if (value) enabled + overlay else enabled - overlay
        storeFor(overlay).edit().putBoolean(keyFor(overlay), value).apply()
    }

    private fun load(): Set<PhoneTileOverlay> {
        val chosen =
            PhoneTileOverlay.entries.filter { overlay ->
                val formerChoice = formerKeys[overlay]?.let { preferences.getBoolean(it, false) } ?: false
                storeFor(overlay).getBoolean(keyFor(overlay), formerChoice)
            }
        return chosen.toSet()
    }

    private fun storeFor(overlay: PhoneTileOverlay): SharedPreferences {
        val legacy = overlay == PhoneTileOverlay.SEAMARKS
        return if (legacy) seamarkPreferences else preferences
    }

    private fun keyFor(overlay: PhoneTileOverlay): String {
        val legacy = overlay == PhoneTileOverlay.SEAMARKS
        return if (legacy) SEAMARK_KEY else overlay.id
    }

    companion object {
        private const val SEAMARK_KEY = "enabled"
        private const val NAMES_KEY = "names"

        /** The overlays these replaced, whose saved choice counts until a new one is made. */
        private val formerKeys =
            mapOf(
                PhoneTileOverlay.PARKS to "protected_areas_fr",
                PhoneTileOverlay.QUIET_ZONES to "wildlife_zones_ch",
            )

        @Volatile private var instance: PhoneTileOverlayPreferences? = null

        fun get(context: Context): PhoneTileOverlayPreferences =
            instance ?: synchronized(this) {
                instance ?: create(context.applicationContext).also { instance = it }
            }

        private fun create(app: Context): PhoneTileOverlayPreferences {
            val overlays = app.getSharedPreferences("phone_tile_overlays", Context.MODE_PRIVATE)
            val seamarks = app.getSharedPreferences("phone_seamark_overlay", Context.MODE_PRIVATE)
            return PhoneTileOverlayPreferences(preferences = overlays, seamarkPreferences = seamarks)
        }
    }
}

@Composable
internal fun rememberPhoneTileOverlayPreferences(): PhoneTileOverlayPreferences {
    val context = LocalContext.current
    return remember(context) { PhoneTileOverlayPreferences.get(context) }
}

/** The sources to draw for the chosen overlays and the visible map, in drawing order from the bottom. */
@Composable
internal fun rememberShownPhoneOverlaySources(): List<PhoneOverlaySource> {
    val enabled = rememberPhoneTileOverlayPreferences().enabled
    return shownPhoneOverlaySources(enabled)
}

internal fun shownPhoneOverlaySources(enabled: Set<PhoneTileOverlay>): List<PhoneOverlaySource> {
    val chosen = PhoneTileOverlay.entries.filter { it in enabled }
    return chosen.flatMap { it.sources }.filter(PhoneOverlayCoverage::covers)
}

@Composable
internal fun phoneTileOverlayAttributions(available: Boolean): List<String> {
    val shown = rememberShownPhoneOverlaySources()
    return if (available) shown.map { it.attribution }.distinct() else emptyList()
}
