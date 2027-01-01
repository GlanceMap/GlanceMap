package com.glancemap.glancemapcompanionapp.map.render

import com.glancemap.glancemapcompanionapp.BuildConfig
import com.glancemap.glancemapcompanionapp.map.settings.normalizePhoneOnlineSourceOrder
import com.glancemap.trailcore.map.MapMode
import com.glancemap.trailcore.map.MapRendererCapabilities

internal const val OPEN_STREET_MAP_ATTRIBUTION =
    "<a href=\"https://www.openstreetmap.org/copyright\">© OpenStreetMap contributors</a>"

/**
 * The supported internet map datasets, separate from the online/offline renderer choice.
 * Declaration order is the default picker order: worldwide maps first, the most useful on top, then national
 * and regional maps by country ([countryCode]), in alphabetical order of their labels. Saved preferences store
 * names, not ordinals.
 */
internal enum class PhoneOnlineMapSource {
    // Worldwide
    OPEN_TOPO,
    OPEN_STREET_MAP,
    OPEN_FREE_MAP,
    CYCLOSM,
    ESRI_WORLD_IMAGERY,

    // Germany's agency, but the whole world is on it.
    BKG_TOPPLUS_OPEN,
    TRACESTRACK_TOPO,
    SATELLITE,
    OPEN_WATERS_SEAMAP,

    // Australia (New South Wales)
    NSW_TOPO,

    // Austria
    BASEMAP_AT,
    BASEMAP_AT_ORTHOPHOTO,

    // Czechia
    CUZK_ORTHOPHOTO,
    CUZK_TOPO,

    // France
    IGN_ORTHOPHOTO,
    IGN_TOPO_1950,
    PLAN_IGN_V2,

    // Germany (Bavaria)
    BAYERN_ORTHOPHOTO,
    BAYERN_TOPO,

    // Italy (Piedmont, South Tyrol)
    PIEDMONT_TOPO,
    SOUTH_TYROL_TOPO,

    // Japan
    GSI_ORTHOPHOTO,
    GSI_TOPO,

    // Norway
    KARTVERKET_TOPO,

    // Spain, with Catalonia
    ICGC_TOPO,
    IGN_SPAIN_TOPO,
    IGN_SPAIN_ORTHOPHOTO,

    // Switzerland
    SWISS_IMAGE,
    SWISS_TOPO,
    SWISS_TOPO_10K,
    SWISS_TOPO_WINTER,

    // USA
    USGS_IMAGERY,
    USGS_TOPO,

    ;

    companion object {
        @Suppress("MaxLineLength") // The fallback parser is a small, self-contained preference lookup.
        fun fromStorageValue(value: String?): PhoneOnlineMapSource = entries.firstOrNull { source -> source.name == value } ?: OPEN_TOPO
    }
}

internal fun PhoneOnlineMapSource.isAerialImagery(): Boolean =
    when (this) {
        PhoneOnlineMapSource.SATELLITE,
        PhoneOnlineMapSource.IGN_ORTHOPHOTO,
        PhoneOnlineMapSource.SWISS_IMAGE,
        PhoneOnlineMapSource.USGS_IMAGERY,
        PhoneOnlineMapSource.ESRI_WORLD_IMAGERY,
        PhoneOnlineMapSource.BASEMAP_AT_ORTHOPHOTO,
        PhoneOnlineMapSource.CUZK_ORTHOPHOTO,
        PhoneOnlineMapSource.BAYERN_ORTHOPHOTO,
        PhoneOnlineMapSource.GSI_ORTHOPHOTO,
        PhoneOnlineMapSource.IGN_SPAIN_ORTHOPHOTO,
        -> true
        else -> false
    }

/** An online dataset supplied as raster tiles or a complete vector style. */
internal data class OnlineMapProvider(
    val id: String,
    val displayName: String,
    val attribution: String,
    val rasterTileUrlTemplate: String = "",
    val styleUrl: String? = null,
    val bounds: List<Double>? = null,
    val minimumZoom: Int = 0,
    val maximumZoom: Int = 19,
) {
    init {
        require(id.isNotBlank())
        require(displayName.isNotBlank())
        require(attribution.isNotBlank())
        require(rasterTileUrlTemplate.isNotBlank() xor !styleUrl.isNullOrBlank()) {
            "An online provider must define either raster tiles or a style URL."
        }
        require(bounds == null || (bounds.size == 4 && bounds.all(Double::isFinite)))
        bounds?.let {
            val west = it[0]
            val south = it[1]
            val east = it[2]
            val north = it[3]
            require(west in -180.0..180.0 && east in west..180.0)
            require(south in -90.0..90.0 && north in south..90.0)
        }
        require(minimumZoom >= 0 && maximumZoom >= minimumZoom)
    }
}

/** Describes a phone renderer without leaking its SDK details into map state or UI. */
internal data class PhoneMapRenderer(
    val mode: MapMode,
    val isAvailable: Boolean,
    val capabilities: MapRendererCapabilities,
    val rasterOnlineProvider: OnlineMapProvider? = null,
) {
    init {
        require((mode == MapMode.ONLINE) == (rasterOnlineProvider != null)) {
            "Only an online renderer may define an online provider."
        }
    }
}

/** Pure provider factory used by both the catalog and tests without reading BuildConfig. */
internal fun mapTilerSatelliteProvider(apiKey: String): OnlineMapProvider? =
    apiKey
        .takeIf(String::isNotBlank)
        ?.let { configuredKey ->
            OnlineMapProvider(
                id = "maptiler_satellite",
                displayName = "Satellite",
                attribution =
                    "<a href=\"https://www.maptiler.com/copyright/\">© MapTiler</a> " +
                        OPEN_STREET_MAP_ATTRIBUTION,
                rasterTileUrlTemplate =
                    "https://api.maptiler.com/tiles/satellite-v4/{z}/{x}/{y}.jpg?key=$configuredKey",
                maximumZoom = 22,
            )
        }

internal fun tracestrackTopoProvider(apiKey: String): OnlineMapProvider? =
    apiKey
        .takeIf(String::isNotBlank)
        ?.let { configuredKey ->
            OnlineMapProvider(
                id = "tracestrack_topo",
                displayName = "Tracestrack Topo",
                attribution =
                    "Data: $OPEN_STREET_MAP_ATTRIBUTION, SRTM, GEBCO, SONNY's LiDAR DTM, " +
                        "NASADEM, ESA WorldCover; " +
                        "<a href=\"https://tracestrack.com/\">Maps © Tracestrack</a>",
                rasterTileUrlTemplate =
                    "https://tile.tracestrack.com/topo__/{z}/{x}/{y}.webp?key=$configuredKey",
                maximumZoom = 19,
            )
        }

internal fun effectiveOnlineMapSource(
    preferred: PhoneOnlineMapSource,
    isAvailable: (PhoneOnlineMapSource) -> Boolean,
): PhoneOnlineMapSource = preferred.takeIf(isAvailable) ?: PhoneOnlineMapSource.OPEN_TOPO

/**
 * The single source of renderer/provider choices for the companion.
 *
 * Utility pickers intentionally remain on OpenStreetMap. The future full-screen online map uses
 * its own topographic provider, without making either provider the global map mode.
 */
internal object PhoneMapRendererCatalog {
    private val openStreetMapPickerProvider =
        OnlineMapProvider(
            id = "open_street_map",
            displayName = "OpenStreetMap",
            attribution = OPEN_STREET_MAP_ATTRIBUTION,
            rasterTileUrlTemplate = "https://tile.openstreetmap.org/{z}/{x}/{y}.png",
        )

    val utilityPickerRasterProvider: OnlineMapProvider
        get() = openStreetMapPickerProvider

    val mainOnlineRasterProvider =
        OnlineMapProvider(
            id = "open_topo_map",
            displayName = "OpenTopoMap",
            attribution =
                "$OPEN_STREET_MAP_ATTRIBUTION, SRTM | Map style: " +
                    "<a href=\"https://opentopomap.org/about\">© OpenTopoMap</a> (CC-BY-SA)",
            rasterTileUrlTemplate = "https://a.tile.opentopomap.org/{z}/{x}/{y}.png",
            maximumZoom = 17,
        )

    private val planIgnV2Provider =
        OnlineMapProvider(
            id = "plan_ign_v2",
            displayName = "Plan IGN V2",
            attribution =
                "<a href=\"https://geoservices.ign.fr/\">© IGN - Géoplateforme</a>",
            rasterTileUrlTemplate =
                "https://data.geopf.fr/wmts?SERVICE=WMTS&VERSION=1.0.0&REQUEST=GetTile&" +
                    "LAYER=GEOGRAPHICALGRIDSYSTEMS.PLANIGNV2&STYLE=normal&TILEMATRIXSET=PM_0_19&" +
                    "TILEMATRIX={z}&TILEROW={y}&TILECOL={x}&FORMAT=image/png",
            maximumZoom = 19,
        )

    private val cyclOsmProvider =
        OnlineMapProvider(
            id = "cyclosm",
            displayName = "CyclOSM",
            attribution =
                "<a href=\"https://www.cyclosm.org/\">CyclOSM</a> | Map data: " +
                    OPEN_STREET_MAP_ATTRIBUTION,
            rasterTileUrlTemplate =
                "https://a.tile-cyclosm.openstreetmap.fr/cyclosm/{z}/{x}/{y}.png",
            maximumZoom = 20,
        )

    private val openFreeMapProvider =
        OnlineMapProvider(
            id = "open_free_map",
            displayName = "OpenFreeMap",
            attribution =
                "<a href=\"https://openfreemap.org/\">OpenFreeMap</a> | " +
                    "<a href=\"https://openmaptiles.org/\">© OpenMapTiles</a> | " +
                    OPEN_STREET_MAP_ATTRIBUTION,
            styleUrl = "https://tiles.openfreemap.org/styles/liberty",
        )

    private val openWatersSeamapProvider =
        OnlineMapProvider(
            id = "open_waters_seamap",
            displayName = "Open Waters: Seamap",
            attribution =
                "<a href=\"https://openwaters.io/charts/seamap/\">© Open Waters: Seamap</a> | " +
                    "$OPEN_STREET_MAP_ATTRIBUTION | Not for navigational use",
            styleUrl = "https://tiles.openwaters.io/seamap/style.json",
        )

    private val ignOrthophotoProvider =
        OnlineMapProvider(
            id = "ign_orthophoto",
            displayName = "IGN aerial (France)",
            attribution = planIgnV2Provider.attribution,
            rasterTileUrlTemplate =
                "https://data.geopf.fr/wmts?SERVICE=WMTS&VERSION=1.0.0&REQUEST=GetTile&" +
                    "LAYER=ORTHOIMAGERY.ORTHOPHOTOS&STYLE=normal&TILEMATRIXSET=PM_0_19&" +
                    "TILEMATRIX={z}&TILEROW={y}&TILECOL={x}&FORMAT=image/jpeg",
        )

    /**
     * IGN's 1:50,000 map of around 1950, for old paths. Without bounds, like Plan IGN: it also covers the overseas
     * departments.
     */
    private val ignTopo1950Provider =
        planIgnV2Provider.copy(
            id = "ign_topo_1950",
            displayName = "IGN topo 1950 (France)",
            rasterTileUrlTemplate =
                "https://data.geopf.fr/wmts?SERVICE=WMTS&VERSION=1.0.0&REQUEST=GetTile&" +
                    "LAYER=GEOGRAPHICALGRIDSYSTEMS.MAPS.SCAN50.1950&STYLE=SCAN50_1950&TILEMATRIXSET=PM_3_15&" +
                    "TILEMATRIX={z}&TILEROW={y}&TILECOL={x}&FORMAT=image/jpeg",
            minimumZoom = 3,
            maximumZoom = 15,
        )

    private val swissTopoProvider =
        OnlineMapProvider(
            id = "swiss_topo",
            displayName = "swisstopo (Switzerland)",
            attribution = "<a href=\"https://www.swisstopo.admin.ch/\">© swisstopo</a>",
            rasterTileUrlTemplate =
                "https://wmts.geo.admin.ch/1.0.0/ch.swisstopo.pixelkarte-farbe/" +
                    "default/current/3857/{z}/{x}/{y}.jpeg",
            bounds = listOf(5.140242, 45.398181, 11.47757, 48.230651),
            maximumZoom = 18,
        )

    /** The most detailed national map, with single buildings and trees. */
    private val swissTopo10kProvider =
        swissTopoProvider.copy(
            id = "swiss_topo_10k",
            displayName = "swisstopo 1:10 000 (Switzerland)",
            rasterTileUrlTemplate =
                "https://wmts.geo.admin.ch/1.0.0/ch.swisstopo.landeskarte-farbe-10/" +
                    "default/current/3857/{z}/{x}/{y}.png",
            maximumZoom = 19,
        )

    /** swisstopo's winter edition: ski and snowshoe routes and avalanche-prone slopes on the national map. */
    private val swissTopoWinterProvider =
        swissTopoProvider.copy(
            id = "swiss_topo_winter",
            displayName = "swisstopo winter (Switzerland)",
            rasterTileUrlTemplate =
                "https://wmts.geo.admin.ch/1.0.0/ch.swisstopo.pixelkarte-farbe-winter/" +
                    "default/current/3857/{z}/{x}/{y}.jpeg",
        )

    private val swissImageProvider =
        swissTopoProvider.copy(
            id = "swiss_image",
            displayName = "SWISSIMAGE (Switzerland)",
            rasterTileUrlTemplate =
                "https://wmts.geo.admin.ch/1.0.0/ch.swisstopo.swissimage/" +
                    "default/current/3857/{z}/{x}/{y}.jpeg",
            maximumZoom = 20,
        )

    private val usgsTopoProvider =
        OnlineMapProvider(
            id = "usgs_topo",
            displayName = "USGS Topo (USA)",
            attribution = "<a href=\"https://www.usgs.gov/the-national-map-data-delivery\">USGS The National Map</a>",
            rasterTileUrlTemplate =
                "https://basemap.nationalmap.gov/arcgis/rest/services/USGSTopo/MapServer/tile/{z}/{y}/{x}",
            maximumZoom = 16,
        )

    private val usgsImageryProvider =
        usgsTopoProvider.copy(
            id = "usgs_imagery",
            displayName = "USGS imagery (USA)",
            attribution =
                "<a href=\"https://www.usgs.gov/the-national-map-data-delivery\">USDA / USGS The National Map</a>",
            rasterTileUrlTemplate =
                "https://basemap.nationalmap.gov/arcgis/rest/services/USGSImageryOnly/MapServer/tile/{z}/{y}/{x}",
        )

    private val esriWorldImageryProvider =
        OnlineMapProvider(
            id = "esri_world_imagery",
            displayName = "Esri World Imagery",
            attribution =
                "<a href=\"https://www.arcgis.com/home/item.html?id=10df2279f9684e4a9f6a7f08febac2a9\">" +
                    "Esri, Vantor, Earthstar Geographics, and the GIS User Community</a>",
            rasterTileUrlTemplate =
                "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}",
        )

    /**
     * BKG TopPlusOpen: detailed in Germany, coarser across Europe and the world. The `web_scale`
     * layer upscales smaller-scale imagery where detailed tiles are missing instead of returning
     * blank tiles. Licence dl-de/by-2-0 requires the year of the last data retrieval.
     */
    private val bkgTopPlusOpenProvider =
        OnlineMapProvider(
            id = "bkg_topplus_open",
            displayName = "TopPlusOpen (BKG)",
            attribution =
                "<a href=\"https://gdz.bkg.bund.de/\">© BKG (${java.time.Year.now()})</a> " +
                    "<a href=\"https://www.govdata.de/dl-de/by-2-0\">dl-de/by-2-0</a> | " +
                    "<a href=\"https://sgx.geodatenzentrum.de/web_public/gdz/datenquellen/" +
                    "datenquellen_topplusopen.html\">Data sources</a>",
            rasterTileUrlTemplate =
                "https://sgx.geodatenzentrum.de/wmts_topplus_open/tile/1.0.0/web_scale/" +
                    "default/WEBMERCATOR/{z}/{y}/{x}.png",
            maximumZoom = 18,
        )

    private val tracestrackTopoProvider = tracestrackTopoProvider(BuildConfig.TRACESTRACK_API_KEY)
    private val mapTilerSatelliteProvider = mapTilerSatelliteProvider(BuildConfig.MAPTILER_API_KEY)

    val online =
        PhoneMapRenderer(
            mode = MapMode.ONLINE,
            isAvailable = true,
            capabilities = MapRendererCapabilities(),
            rasterOnlineProvider = mainOnlineRasterProvider,
        )

    /** All online datasets GlanceMap supports, including providers missing local configuration. */
    fun supportedOnlineSources(): List<PhoneOnlineMapSource> = PhoneOnlineMapSource.entries

    /** Configured providers, excluding any the user has hidden from the dropdowns. */
    fun availableOnlineSources(
        hiddenSources: Set<PhoneOnlineMapSource> = emptySet(),
        sourceOrder: List<PhoneOnlineMapSource> = PhoneOnlineMapSource.entries,
    ): List<PhoneOnlineMapSource> =
        normalizePhoneOnlineSourceOrder(sourceOrder)
            .filter { it !in hiddenSources && isOnlineSourceAvailable(it) }

    /** Layer uses the same configured provider catalog and visibility as the normal online map. */
    fun availableComparisonOnlineSources(
        hiddenSources: Set<PhoneOnlineMapSource> = emptySet(),
        sourceOrder: List<PhoneOnlineMapSource> = PhoneOnlineMapSource.entries,
    ): List<PhoneOnlineMapSource> = availableOnlineSources(hiddenSources, sourceOrder)

    fun isOnlineSourceAvailable(source: PhoneOnlineMapSource): Boolean = providerForOnlineSource(source) != null

    private val onlineProviders =
        mapOf(
            PhoneOnlineMapSource.PLAN_IGN_V2 to planIgnV2Provider,
            PhoneOnlineMapSource.OPEN_TOPO to mainOnlineRasterProvider,
            PhoneOnlineMapSource.OPEN_STREET_MAP to openStreetMapPickerProvider,
            PhoneOnlineMapSource.CYCLOSM to cyclOsmProvider,
            PhoneOnlineMapSource.TRACESTRACK_TOPO to tracestrackTopoProvider,
            PhoneOnlineMapSource.SATELLITE to mapTilerSatelliteProvider,
            PhoneOnlineMapSource.OPEN_FREE_MAP to openFreeMapProvider,
            PhoneOnlineMapSource.OPEN_WATERS_SEAMAP to openWatersSeamapProvider,
            PhoneOnlineMapSource.IGN_ORTHOPHOTO to ignOrthophotoProvider,
            PhoneOnlineMapSource.IGN_TOPO_1950 to ignTopo1950Provider,
            PhoneOnlineMapSource.SWISS_TOPO to swissTopoProvider,
            PhoneOnlineMapSource.SWISS_TOPO_10K to swissTopo10kProvider,
            PhoneOnlineMapSource.SWISS_TOPO_WINTER to swissTopoWinterProvider,
            PhoneOnlineMapSource.SWISS_IMAGE to swissImageProvider,
            PhoneOnlineMapSource.USGS_TOPO to usgsTopoProvider,
            PhoneOnlineMapSource.USGS_IMAGERY to usgsImageryProvider,
            PhoneOnlineMapSource.ESRI_WORLD_IMAGERY to esriWorldImageryProvider,
            PhoneOnlineMapSource.BKG_TOPPLUS_OPEN to bkgTopPlusOpenProvider,
            PhoneOnlineMapSource.BASEMAP_AT to PhoneNationalOnlineProviders.basemapAt,
            PhoneOnlineMapSource.BASEMAP_AT_ORTHOPHOTO to PhoneNationalOnlineProviders.basemapAtOrthophoto,
            PhoneOnlineMapSource.CUZK_TOPO to PhoneNationalOnlineProviders.cuzkTopo,
            PhoneOnlineMapSource.CUZK_ORTHOPHOTO to PhoneNationalOnlineProviders.cuzkOrthophoto,
            PhoneOnlineMapSource.BAYERN_TOPO to PhoneNationalOnlineProviders.bayernTopo,
            PhoneOnlineMapSource.BAYERN_ORTHOPHOTO to PhoneNationalOnlineProviders.bayernOrthophoto,
            PhoneOnlineMapSource.GSI_TOPO to PhoneNationalOnlineProviders.gsiTopo,
            PhoneOnlineMapSource.GSI_ORTHOPHOTO to PhoneNationalOnlineProviders.gsiOrthophoto,
            PhoneOnlineMapSource.KARTVERKET_TOPO to PhoneNationalOnlineProviders.kartverketTopo,
            PhoneOnlineMapSource.IGN_SPAIN_TOPO to PhoneNationalOnlineProviders.ignSpainTopo,
            PhoneOnlineMapSource.IGN_SPAIN_ORTHOPHOTO to PhoneNationalOnlineProviders.ignSpainOrthophoto,
            PhoneOnlineMapSource.ICGC_TOPO to PhoneNationalOnlineProviders.icgcTopo,
            PhoneOnlineMapSource.PIEDMONT_TOPO to PhoneNationalOnlineProviders.piedmontTopo,
            PhoneOnlineMapSource.SOUTH_TYROL_TOPO to PhoneNationalOnlineProviders.southTyrolTopo,
            PhoneOnlineMapSource.NSW_TOPO to PhoneNationalOnlineProviders.nswTopo,
        )

    fun providerForOnlineSource(source: PhoneOnlineMapSource): OnlineMapProvider? = onlineProviders[source]

    fun onlineSourceLabel(source: PhoneOnlineMapSource): String =
        when (source) {
            PhoneOnlineMapSource.TRACESTRACK_TOPO -> "Tracestrack Topo"
            PhoneOnlineMapSource.SATELLITE -> "Satellite"
            else -> requireNotNull(providerForOnlineSource(source)).displayName
        }

    val offline =
        PhoneMapRenderer(
            mode = MapMode.OFFLINE,
            isAvailable = true,
            capabilities = MapRendererCapabilities(themes = true),
        )

    fun rendererFor(mode: MapMode): PhoneMapRenderer =
        when (mode) {
            MapMode.ONLINE -> online
            MapMode.OFFLINE -> offline
        }
}
