package com.glancemap.glancemapcompanionapp.map.render

/**
 * Keyless national and regional base maps published by mapping agencies under open licences
 * (CC0, CC BY 4.0 or equivalent) that require at most attribution. Bounds keep tile requests inside each
 * agency's published coverage; maximum zooms are the deepest level each service returns tiles for.
 */
internal object PhoneNationalOnlineProviders {
    private const val CC_BY_4 = "<a href=\"https://creativecommons.org/licenses/by/4.0/\">CC BY 4.0</a>"

    private val austriaBounds = listOf(9.4, 46.3, 17.2, 49.1)
    private val czechiaBounds = listOf(12.05, 48.5, 18.9, 51.1)
    private val bavariaBounds = listOf(8.9, 47.2, 13.9, 50.6)
    private val japanBounds = listOf(122.0, 24.0, 146.0, 46.0)
    private val norwayBounds = listOf(3.0, 57.5, 32.0, 81.5)
    private val spainBounds = listOf(-18.5, 27.5, 4.5, 44.0)
    private val cataloniaBounds = listOf(0.1, 40.5, 3.4, 42.9)
    private val piedmontBounds = listOf(6.6, 44.0, 9.3, 46.5)
    private val southTyrolBounds = listOf(10.36, 46.2, 12.52, 47.13)
    private val newSouthWalesBounds = listOf(140.9, -37.6, 153.7, -28.1)

    /** basemap.at serves `{z}/{y}/{x}`. */
    val basemapAt =
        OnlineMapProvider(
            id = "basemap_at",
            displayName = "basemap.at (Austria)",
            attribution = "<a href=\"https://basemap.at/\">Datenquelle: basemap.at</a> ($CC_BY_4)",
            rasterTileUrlTemplate =
                "https://mapsneu.wien.gv.at/basemap/geolandbasemap/normal/google3857/{z}/{y}/{x}.png",
            bounds = austriaBounds,
            maximumZoom = 19,
        )

    val basemapAtOrthophoto =
        basemapAt.copy(
            id = "basemap_at_orthophoto",
            displayName = "basemap.at aerial (Austria)",
            rasterTileUrlTemplate =
                "https://mapsneu.wien.gv.at/basemap/bmaporthofoto30cm/normal/google3857/{z}/{y}/{x}.jpeg",
        )

    /** ČÚZK's Web Mercator ArcGIS caches (`_WM`), not its national S-JTSK services. */
    val cuzkTopo =
        OnlineMapProvider(
            id = "cuzk_topo",
            displayName = "ČÚZK topo (Czechia)",
            attribution = "<a href=\"https://www.cuzk.gov.cz/\">© ČÚZK</a> ($CC_BY_4)",
            rasterTileUrlTemplate = "https://ags.cuzk.gov.cz/arcgis1/rest/services/ZTM_WM/MapServer/tile/{z}/{y}/{x}",
            bounds = czechiaBounds,
            maximumZoom = 19,
        )

    val cuzkOrthophoto =
        cuzkTopo.copy(
            id = "cuzk_orthophoto",
            displayName = "ČÚZK aerial (Czechia)",
            rasterTileUrlTemplate =
                "https://ags.cuzk.gov.cz/arcgis1/rest/services/ORTOFOTO_WM/MapServer/tile/{z}/{y}/{x}",
            maximumZoom = 20,
        )

    /** The official topographic maps; past zoom 17 the service switches to a land register plan without relief. */
    val bayernTopo =
        OnlineMapProvider(
            id = "bayern_topo",
            displayName = "Bavaria topo (Germany)",
            attribution =
                "<a href=\"https://geodaten.bayern.de/\">© Datenquellen: Bayerische Vermessungsverwaltung, " +
                    "GeoBasis-DE / BKG 2021/2023 – Daten verändert</a> ($CC_BY_4)",
            rasterTileUrlTemplate = "https://wmtsod1.bayernwolke.de/wmts/by_amtl_karte/smerc/{z}/{x}/{y}",
            bounds = bavariaBounds,
            maximumZoom = 17,
        )

    val bayernOrthophoto =
        bayernTopo.copy(
            id = "bayern_orthophoto",
            displayName = "Bavaria aerial (Germany)",
            attribution =
                "<a href=\"https://geodaten.bayern.de/\">© Datenquellen: Bayerische Vermessungsverwaltung, " +
                    "Europäische Union, enthält Copernicus Sentinel-2 Daten 2018, verarbeitet durch das " +
                    "Bundesamt für Kartographie und Geodäsie (BKG)</a> ($CC_BY_4)",
            rasterTileUrlTemplate = "https://wmtsod1.bayernwolke.de/wmts/by_dop/smerc/{z}/{x}/{y}",
            maximumZoom = 19,
        )

    val gsiTopo =
        OnlineMapProvider(
            id = "gsi_topo",
            displayName = "GSI topo (Japan)",
            attribution =
                "<a href=\"https://maps.gsi.go.jp/development/ichiran.html\">" +
                    "© Geospatial Information Authority of Japan (地理院タイル)</a>",
            rasterTileUrlTemplate = "https://cyberjapandata.gsi.go.jp/xyz/std/{z}/{x}/{y}.png",
            bounds = japanBounds,
            maximumZoom = 18,
        )

    val gsiOrthophoto =
        gsiTopo.copy(
            id = "gsi_orthophoto",
            displayName = "GSI aerial (Japan)",
            rasterTileUrlTemplate = "https://cyberjapandata.gsi.go.jp/xyz/seamlessphoto/{z}/{x}/{y}.jpg",
        )

    /** Kartverket's open cache serves `{z}/{y}/{x}`. */
    val kartverketTopo =
        OnlineMapProvider(
            id = "kartverket_topo",
            displayName = "Kartverket topo (Norway)",
            attribution = "<a href=\"https://www.kartverket.no/\">© Kartverket</a> ($CC_BY_4)",
            rasterTileUrlTemplate =
                "https://cache.kartverket.no/v1/wmts/1.0.0/topo/default/webmercator/{z}/{y}/{x}.png",
            bounds = norwayBounds,
            maximumZoom = 18,
        )

    private const val IGN_SPAIN_ATTRIBUTION =
        "<a href=\"https://www.ign.es/\">© Instituto Geográfico Nacional de España</a> ($CC_BY_4)"

    /** The MTN raster series is drawn for 1:25,000; deeper zooms only upscale it, so MapLibre overzooms instead. */
    val ignSpainTopo =
        OnlineMapProvider(
            id = "ign_spain_topo",
            displayName = "IGN MTN (Spain)",
            attribution = IGN_SPAIN_ATTRIBUTION,
            rasterTileUrlTemplate =
                "https://www.ign.es/wmts/mapa-raster?SERVICE=WMTS&VERSION=1.0.0&REQUEST=GetTile&" +
                    "LAYER=MTN&STYLE=default&TILEMATRIXSET=GoogleMapsCompatible&" +
                    "TILEMATRIX={z}&TILEROW={y}&TILECOL={x}&FORMAT=image/jpeg",
            bounds = spainBounds,
            maximumZoom = 17,
        )

    val ignSpainOrthophoto =
        ignSpainTopo.copy(
            id = "ign_spain_orthophoto",
            displayName = "PNOA aerial (Spain)",
            attribution = "PNOA cedido por $IGN_SPAIN_ATTRIBUTION",
            rasterTileUrlTemplate =
                "https://www.ign.es/wmts/pnoa-ma?SERVICE=WMTS&VERSION=1.0.0&REQUEST=GetTile&" +
                    "LAYER=OI.OrthoimageCoverage&STYLE=default&TILEMATRIXSET=GoogleMapsCompatible&" +
                    "TILEMATRIX={z}&TILEROW={y}&TILECOL={x}&FORMAT=image/jpeg",
            maximumZoom = 19,
        )

    val icgcTopo =
        OnlineMapProvider(
            id = "icgc_topo",
            displayName = "ICGC topo (Catalonia)",
            attribution =
                "<a href=\"https://www.icgc.cat/\">© Institut Cartogràfic i Geològic de Catalunya</a> ($CC_BY_4)",
            rasterTileUrlTemplate =
                "https://geoserveis.icgc.cat/servei/catalunya/mapa-base/wmts/topografic/MON3857NW/{z}/{x}/{y}.png",
            bounds = cataloniaBounds,
            maximumZoom = 19,
        )

    /** The region's background map, white outside Piedmont. Zooms 18 and 19 are advertised but blank. */
    val piedmontTopo =
        OnlineMapProvider(
            id = "piedmont_topo",
            displayName = "Piedmont topo (Italy)",
            attribution = "<a href=\"https://www.geoportale.piemonte.it/\">© Regione Piemonte - BDTRE</a> ($CC_BY_4)",
            rasterTileUrlTemplate =
                "https://geomap.reteunitaria.piemonte.it/mapproxy/wmts/regp_sfondo_bdtre_epsg3857_wmts/" +
                    "grid_global_mercator_3857_nw/{z}/{x}/{y}.png",
            bounds = piedmontBounds,
            maximumZoom = 17,
        )

    /** Published under CC0; the credit is a courtesy. */
    val southTyrolTopo =
        OnlineMapProvider(
            id = "south_tyrol_topo",
            displayName = "South Tyrol topo (Italy)",
            attribution =
                "<a href=\"https://geoportal.buergernetz.bz.it/\">" +
                    "© Autonome Provinz Bozen - Provincia autonoma di Bolzano</a>",
            rasterTileUrlTemplate =
                "https://geoservices.buergernetz.bz.it/mapproxy/root/wmts/p_bz-BaseMap:Basemap-Standard/" +
                    "EPSG_3857/{z}/{x}/{y}.jpeg",
            bounds = southTyrolBounds,
            maximumZoom = 20,
        )

    /** Spatial Services' terms ask for this credit, with a date. Its ArcGIS cache serves `{z}/{y}/{x}`. */
    val nswTopo =
        OnlineMapProvider(
            id = "nsw_topo",
            displayName = "NSW topo (Australia)",
            attribution =
                "<a href=\"https://www.spatial.nsw.gov.au/\">NSW Spatial Services " +
                    "© Department of Customer Service ${java.time.Year.now()}</a> ($CC_BY_4)",
            rasterTileUrlTemplate =
                "https://maps.six.nsw.gov.au/arcgis/rest/services/public/NSW_Topo_Map/MapServer/tile/{z}/{y}/{x}",
            bounds = newSouthWalesBounds,
            minimumZoom = 5,
            maximumZoom = 16,
        )
}
