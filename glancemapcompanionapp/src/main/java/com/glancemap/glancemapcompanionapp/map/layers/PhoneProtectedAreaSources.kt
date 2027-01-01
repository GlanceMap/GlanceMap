package com.glancemap.glancemapcompanionapp.map.layers

// The national services behind the "Parks and reserves" and "Wildlife quiet zones" overlays.

private const val WMS_TILE =
    "SERVICE=WMS&VERSION=1.3.0&REQUEST=GetMap&STYLES=&CRS=EPSG:3857&BBOX=$PHONE_TILE_OVERLAY_BBOX&" +
        "WIDTH=256&HEIGHT=256&FORMAT=image/png&TRANSPARENT=true"

private const val SWISS_WMS = "https://wms.geo.admin.ch/?$WMS_TILE"
private const val SWISS_ATTRIBUTION =
    "<a href=\"https://www.bafu.admin.ch/\">© FOEN</a>, <a href=\"https://www.swisstopo.admin.ch/\">© swisstopo</a>"

/*
 * Bands of latitude, south to north, around each country's outline (Natural Earth, rounded outwards). They decide
 * whether a service is asked at all, so that Innsbruck does not count as Bavaria or Turin as France.
 */
private val FRANCE =
    listOf(
        PhoneMapBox(41.3, 43.1, 8.5, 9.6),
        PhoneMapBox(42.3, 43.0, -1.8, 3.3),
        PhoneMapBox(43.0, 44.0, -1.8, 7.7),
        PhoneMapBox(44.0, 45.0, -1.5, 7.75),
        PhoneMapBox(45.0, 46.0, -1.5, 7.2),
        PhoneMapBox(46.0, 47.0, -2.5, 7.1),
        PhoneMapBox(47.0, 48.0, -4.6, 7.7),
        PhoneMapBox(48.0, 49.0, -5.2, 8.3),
        PhoneMapBox(49.0, 50.0, -2.0, 8.1),
        PhoneMapBox(50.0, 51.1, 1.2, 4.95),
    )
private val SWITZERLAND =
    listOf(
        PhoneMapBox(45.8, 46.0, 6.9, 9.15),
        PhoneMapBox(46.0, 46.5, 5.9, 10.25),
        PhoneMapBox(46.5, 47.0, 6.0, 10.5),
        PhoneMapBox(47.0, 47.5, 6.5, 9.95),
        PhoneMapBox(47.5, 47.85, 7.4, 9.65),
    )
private val BAVARIA =
    listOf(
        PhoneMapBox(47.25, 47.4, 9.9, 10.5),
        PhoneMapBox(47.4, 47.5, 9.9, 13.1),
        PhoneMapBox(47.5, 48.0, 9.5, 13.1),
        PhoneMapBox(48.0, 48.5, 9.9, 13.5),
        PhoneMapBox(48.5, 49.0, 10.1, 13.9),
        PhoneMapBox(49.0, 49.5, 9.8, 13.5),
        PhoneMapBox(49.5, 50.0, 8.95, 12.7),
        PhoneMapBox(50.0, 50.6, 8.9, 12.4),
    )
private val NORWAY =
    listOf(
        PhoneMapBox(57.9, 60.0, 5.0, 12.4),
        PhoneMapBox(60.0, 62.0, 4.5, 12.9),
        PhoneMapBox(62.0, 64.0, 4.9, 12.8),
        PhoneMapBox(64.0, 66.0, 9.7, 14.7),
        PhoneMapBox(66.0, 68.0, 12.2, 18.0),
        PhoneMapBox(68.0, 70.0, 12.8, 31.0),
        PhoneMapBox(70.0, 71.3, 18.6, 31.2),
    )

/** Around the published zones, not all of Tyrol: they come from single regions, East Tyrol among them. */
private val TYROL_ZONES =
    listOf(
        PhoneMapBox(46.65, 46.95, 12.2, 12.9),
        PhoneMapBox(46.95, 47.15, 11.05, 12.75),
        PhoneMapBox(47.15, 47.6, 11.05, 12.6),
    )

/** National and regional parks and nature reserves; every service draws its areas in its own colours. */
internal val PARK_SOURCES =
    listOf(
        // Fills each area, so it is drawn more see-through than the hatched ones.
        PhoneOverlaySource(
            id = "parks_fr",
            url =
                "https://data.geopf.fr/wms-v/ows?$WMS_TILE&LAYERS=Patrinat_PNR_France,Patrinat_PN2_France," +
                    "Patrinat_RNN_France,Patrinat_RNR_France,Patrinat_RNC_France",
            attribution =
                "<a href=\"https://geoservices.ign.fr/\">© IGN - Géoplateforme</a>, " +
                    "<a href=\"https://www.patrinat.fr/\">PatriNat (OFB, MNHN)</a>",
            opacity = 0.35f,
            areas = FRANCE,
        ),
        PhoneOverlaySource(
            id = "parks_ch",
            url = "$SWISS_WMS&LAYERS=ch.bafu.schutzgebiete-paerke_nationaler_bedeutung",
            attribution = SWISS_ATTRIBUTION,
            opacity = 0.5f,
            areas = SWITZERLAND,
        ),
        PhoneOverlaySource(
            id = "parks_by",
            url =
                "https://www.lfu.bayern.de/gdi/wms/natur/schutzgebiete?$WMS_TILE&" +
                    "LAYERS=naturpark,nationalpark,naturschutzgebiet",
            // The licence sets these words.
            attribution =
                "Datenquelle: Bayerisches Landesamt für Umwelt, " +
                    "<a href=\"https://www.lfu.bayern.de\">www.lfu.bayern.de</a> " +
                    "(<a href=\"https://creativecommons.org/licenses/by/4.0/\">CC BY 4.0</a>)",
            opacity = 0.7f,
            areas = BAVARIA,
        ),
        PhoneOverlaySource(
            id = "parks_no",
            url =
                "https://kart.miljodirektoratet.no/arcgis/services/vern/MapServer/WMSServer?$WMS_TILE&" +
                    "LAYERS=naturvern_omrade",
            attribution =
                "<a href=\"https://www.miljodirektoratet.no/\">© Miljødirektoratet</a> " +
                    "(<a href=\"https://data.norge.no/nlod/en/2.0\">NLOD</a>)",
            opacity = 0.7f,
            areas = NORWAY,
        ),
    )

/** Areas to stay out of, or to cross on the trails only, often just in winter. */
internal val QUIET_ZONE_SOURCES =
    listOf(
        PhoneOverlaySource(
            id = "quiet_zones_ch",
            url = "$SWISS_WMS&LAYERS=ch.bafu.wrz-wildruhezonen_portal,ch.bafu.wrz-jagdbanngebiete_select",
            attribution = SWISS_ATTRIBUTION,
            opacity = 0.7f,
            areas = SWITZERLAND,
        ),
        PhoneOverlaySource(
            id = "quiet_zones_tyrol",
            url = TYROL_QUIET_ZONE_TILE_URL,
            attribution = "<a href=\"https://www.tirol.gv.at/data/\">Land Tirol</a> (CC0)",
            opacity = 0.7f,
            areas = TYROL_ZONES,
        ),
    )
