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

private const val WMS_TILE =
    "STYLES=&CRS=EPSG:3857&BBOX=$PHONE_TILE_OVERLAY_BBOX&WIDTH=256&HEIGHT=256&FORMAT=image/png&TRANSPARENT=true"

/**
 * Transparent online layers drawn over the base map, online or offline, under the app's own tracks and POIs.
 * Each is either an XYZ template or a WMS request for [PHONE_TILE_OVERLAY_BBOX]. [maxZoom] is the deepest
 * level the service draws; closer in, its tiles are enlarged. [bounds] (west, south, east, north) keeps
 * requests inside a national service's coverage.
 */
internal enum class PhoneTileOverlay(
    val id: String,
    @param:StringRes val label: Int,
    @param:StringRes val note: Int,
    val tiles: PhoneOverlayTiles,
    val attribution: String,
    val diagnosticKind: PhoneOverlayKind,
) {
    HIKING_ROUTES(
        id = "hiking_routes",
        label = R.string.map_layer_overlay_hiking_routes,
        note = R.string.map_layer_overlay_hiking_routes_note,
        tiles =
            PhoneOverlayTiles(
                url = "https://tile.waymarkedtrails.org/hiking/{z}/{x}/{y}.png",
                maxZoom = 18,
            ),
        attribution = WAYMARKED_ATTRIBUTION,
        diagnosticKind = PhoneOverlayKind.HIKING_ROUTES,
    ),

    /** Waymarked Trails' winter layer: ski touring, snowshoe, Nordic and sledding routes. */
    WINTER_ROUTES(
        id = "winter_routes",
        label = R.string.map_layer_overlay_winter_routes,
        note = R.string.map_layer_overlay_winter_routes_note,
        tiles =
            PhoneOverlayTiles(
                url = "https://tile.waymarkedtrails.org/slopes/{z}/{x}/{y}.png",
                maxZoom = 18,
            ),
        attribution = WAYMARKED_ATTRIBUTION,
        diagnosticKind = PhoneOverlayKind.WINTER_ROUTES,
    ),
    SKI_PISTES(
        id = "ski_pistes",
        label = R.string.map_layer_overlay_ski_pistes,
        note = R.string.map_layer_overlay_ski_pistes_note,
        tiles =
            PhoneOverlayTiles(
                url = "https://tiles.opensnowmap.org/pistes/{z}/{x}/{y}.png",
                maxZoom = 18,
            ),
        attribution =
            "<a href=\"https://www.opensnowmap.org/\">© OpenSnowMap</a> " +
                "(<a href=\"https://creativecommons.org/licenses/by-sa/2.0/\">CC BY-SA 2.0</a>) | " +
                OPEN_STREET_MAP_ATTRIBUTION,
        diagnosticKind = PhoneOverlayKind.SKI_PISTES,
    ),

    /** Public GPS traces uploaded to OpenStreetMap: shows where people actually walk. */
    GPS_TRACES(
        id = "gps_traces",
        label = R.string.map_layer_overlay_gps_traces,
        note = R.string.map_layer_overlay_gps_traces_note,
        tiles =
            PhoneOverlayTiles(
                url = "https://gps.tile.openstreetmap.org/lines/{z}/{x}/{y}.png",
                maxZoom = 20,
            ),
        attribution = "<a href=\"https://www.openstreetmap.org/traces\">GPS traces © OpenStreetMap contributors</a>",
        diagnosticKind = PhoneOverlayKind.GPS_TRACES,
    ),

    /** National and regional parks and nature reserves; the service fills each area, so it is drawn see-through. */
    PROTECTED_AREAS_FR(
        id = "protected_areas_fr",
        label = R.string.map_layer_overlay_protected_areas_fr,
        note = R.string.map_layer_overlay_protected_areas_fr_note,
        tiles =
            PhoneOverlayTiles(
                url =
                    "https://data.geopf.fr/wms-v/ows?SERVICE=WMS&VERSION=1.3.0&REQUEST=GetMap&LAYERS=" +
                        "Patrinat_PNR_France,Patrinat_PN2_France,Patrinat_RNN_France,Patrinat_RNR_France," +
                        "Patrinat_RNC_France&$WMS_TILE",
                maxZoom = 18,
                opacity = 0.35f,
                bounds = listOf(-5.5, 41.2, 10.0, 51.2),
            ),
        attribution =
            "<a href=\"https://geoservices.ign.fr/\">© IGN - Géoplateforme</a>, " +
                "<a href=\"https://www.patrinat.fr/\">PatriNat (OFB, MNHN)</a>",
        diagnosticKind = PhoneOverlayKind.PROTECTED_AREAS_FR,
    ),
    WILDLIFE_ZONES_CH(
        id = "wildlife_zones_ch",
        label = R.string.map_layer_overlay_wildlife_zones_ch,
        note = R.string.map_layer_overlay_wildlife_zones_ch_note,
        tiles =
            PhoneOverlayTiles(
                url =
                    "https://wms.geo.admin.ch/?SERVICE=WMS&VERSION=1.3.0&REQUEST=GetMap&LAYERS=" +
                        "ch.bafu.wrz-wildruhezonen_portal,ch.bafu.wrz-jagdbanngebiete_select&$WMS_TILE",
                maxZoom = 18,
                opacity = 0.7f,
                bounds = listOf(5.140242, 45.398181, 11.47757, 48.230651),
            ),
        attribution =
            "<a href=\"https://www.bafu.admin.ch/\">© FOEN</a>, " +
                "<a href=\"https://www.swisstopo.admin.ch/\">© swisstopo</a>",
        diagnosticKind = PhoneOverlayKind.WILDLIFE_ZONES_CH,
    ),
    SEAMARKS(
        id = "seamarks",
        label = R.string.map_layer_overlay_seamarks,
        note = R.string.map_layer_overlay_seamarks_note,
        tiles =
            PhoneOverlayTiles(
                url = PHONE_SEAMARK_TILE_URL,
                maxZoom = 18,
            ),
        attribution = PHONE_SEAMARK_ATTRIBUTION,
        diagnosticKind = PhoneOverlayKind.SEAMARKS,
    ),
    ;

    val tileUrl: String get() = tiles.url
    val maxZoom: Int get() = tiles.maxZoom
    val opacity: Float get() = tiles.opacity
    val bounds: List<Double>? get() = tiles.bounds
}

/** Where an overlay's tiles come from and how they are drawn; see [PhoneTileOverlay]. */
internal data class PhoneOverlayTiles(
    val url: String,
    val maxZoom: Int,
    val opacity: Float = 1f,
    val bounds: List<Double>? = null,
)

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
        val chosen = PhoneTileOverlay.entries.filter { storeFor(it).getBoolean(keyFor(it), false) }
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

/** The chosen overlays, in drawing order from the bottom. */
@Composable
internal fun rememberEnabledPhoneTileOverlays(): List<PhoneTileOverlay> {
    val enabled = rememberPhoneTileOverlayPreferences().enabled
    return PhoneTileOverlay.entries.filter { it in enabled }
}

@Composable
internal fun phoneTileOverlayAttributions(available: Boolean): List<String> {
    val shown = rememberEnabledPhoneTileOverlays()
    return if (available) shown.map { it.attribution }.distinct() else emptyList()
}
