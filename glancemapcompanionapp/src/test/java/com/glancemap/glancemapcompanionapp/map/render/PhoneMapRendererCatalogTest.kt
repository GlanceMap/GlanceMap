package com.glancemap.glancemapcompanionapp.map.render

import com.glancemap.glancemapcompanionapp.map.diagnostics.diagnosticProviderId
import com.glancemap.trailcore.map.MapMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapRendererCatalogTest {
    @Test
    fun onlineModeUsesTheFutureMainMapProviderWithoutChangingUtilityPickers() {
        val renderer = PhoneMapRendererCatalog.rendererFor(MapMode.ONLINE)

        assertTrue(renderer.isAvailable)
        assertEquals(MapMode.ONLINE, renderer.mode)
        assertEquals("open_topo_map", renderer.rasterOnlineProvider?.id)
        assertEquals("OpenTopoMap", renderer.rasterOnlineProvider?.displayName)
        assertEquals(17, renderer.rasterOnlineProvider?.maximumZoom)
        assertEquals(renderer.rasterOnlineProvider, PhoneMapRendererCatalog.mainOnlineRasterProvider)
        assertEquals("open_street_map", PhoneMapRendererCatalog.utilityPickerRasterProvider.id)
        assertEquals("OpenStreetMap", PhoneMapRendererCatalog.utilityPickerRasterProvider.displayName)
    }

    @Test
    fun offlineModeIsAvailableWithoutAdvertisingUnsupportedCapabilities() {
        val renderer = PhoneMapRendererCatalog.rendererFor(MapMode.OFFLINE)

        assertTrue(renderer.isAvailable)
        assertTrue(!renderer.capabilities.hillshade)
        assertTrue(!renderer.capabilities.slopeOverlay)
        assertTrue(!renderer.capabilities.contoursToggle)
        assertTrue(renderer.capabilities.themes)
    }

    @Test
    fun standardOsmIsAvailableAsAnOnlineComparisonSource() {
        val sources = PhoneMapRendererCatalog.availableComparisonOnlineSources()

        assertTrue(sources.contains(PhoneOnlineMapSource.OPEN_TOPO))
        assertTrue(sources.contains(PhoneOnlineMapSource.OPEN_STREET_MAP))
        assertEquals(
            "open_street_map",
            PhoneMapRendererCatalog
                .providerForOnlineSource(PhoneOnlineMapSource.OPEN_STREET_MAP)
                ?.id,
        )
    }

    @Test
    fun planIgnV2IsAFreeRasterComparisonSource() {
        val sources = PhoneMapRendererCatalog.availableComparisonOnlineSources()
        val provider =
            requireNotNull(
                PhoneMapRendererCatalog.providerForOnlineSource(PhoneOnlineMapSource.PLAN_IGN_V2),
            )

        assertTrue(sources.contains(PhoneOnlineMapSource.PLAN_IGN_V2))
        assertEquals("plan_ign_v2", provider.id)
        assertEquals("Plan IGN V2", provider.displayName)
        assertEquals(19, provider.maximumZoom)
        assertEquals(
            "https://data.geopf.fr/wmts?SERVICE=WMTS&VERSION=1.0.0&REQUEST=GetTile&" +
                "LAYER=GEOGRAPHICALGRIDSYSTEMS.PLANIGNV2&STYLE=normal&TILEMATRIXSET=PM_0_19&" +
                "TILEMATRIX={z}&TILEROW={y}&TILECOL={x}&FORMAT=image/png",
            provider.rasterTileUrlTemplate,
        )
    }

    @Test
    fun seamapIsAnOnlineStyleAvailableForComparisonWithCreditsAndWarning() {
        val source = PhoneOnlineMapSource.OPEN_WATERS_SEAMAP
        val provider = requireNotNull(PhoneMapRendererCatalog.providerForOnlineSource(source))
        assertEquals("https://tiles.openwaters.io/seamap/style.json", provider.styleUrl)
        assertTrue(PhoneMapRendererCatalog.availableComparisonOnlineSources().contains(source))
        assertEquals(source, PhoneOnlineMapSource.fromStorageValue(source.name))
        assertTrue(provider.attribution.contains("openwaters.io/charts/seamap"))
        assertTrue(provider.attribution.contains("openstreetmap.org/copyright"))
        assertTrue(provider.attribution.contains("Not for navigational use"))
    }

    @Test
    fun storedOnlineSourceDefaultsToOpenTopoWhenItIsMissingOrUnknown() {
        assertEquals(PhoneOnlineMapSource.OPEN_TOPO, PhoneOnlineMapSource.fromStorageValue(null))
        assertEquals(PhoneOnlineMapSource.OPEN_TOPO, PhoneOnlineMapSource.fromStorageValue("removed_source"))
        assertEquals(
            PhoneOnlineMapSource.PLAN_IGN_V2,
            PhoneOnlineMapSource.fromStorageValue(PhoneOnlineMapSource.PLAN_IGN_V2.name),
        )
    }

    @Test
    fun supportedOnlineSourcesUseTheStableUserFacingOrder() {
        assertEquals(
            listOf(
                PhoneOnlineMapSource.OPEN_TOPO,
                PhoneOnlineMapSource.OPEN_STREET_MAP,
                PhoneOnlineMapSource.OPEN_FREE_MAP,
                PhoneOnlineMapSource.CYCLOSM,
                PhoneOnlineMapSource.ESRI_WORLD_IMAGERY,
                PhoneOnlineMapSource.BKG_TOPPLUS_OPEN,
                PhoneOnlineMapSource.TRACESTRACK_TOPO,
                PhoneOnlineMapSource.SATELLITE,
                PhoneOnlineMapSource.OPEN_WATERS_SEAMAP,
                PhoneOnlineMapSource.NSW_TOPO,
                PhoneOnlineMapSource.BASEMAP_AT,
                PhoneOnlineMapSource.BASEMAP_AT_ORTHOPHOTO,
                PhoneOnlineMapSource.CUZK_ORTHOPHOTO,
                PhoneOnlineMapSource.CUZK_TOPO,
                PhoneOnlineMapSource.IGN_ORTHOPHOTO,
                PhoneOnlineMapSource.IGN_TOPO_1950,
                PhoneOnlineMapSource.PLAN_IGN_V2,
                PhoneOnlineMapSource.BAYERN_ORTHOPHOTO,
                PhoneOnlineMapSource.BAYERN_TOPO,
                PhoneOnlineMapSource.PIEDMONT_TOPO,
                PhoneOnlineMapSource.SOUTH_TYROL_TOPO,
                PhoneOnlineMapSource.GSI_ORTHOPHOTO,
                PhoneOnlineMapSource.GSI_TOPO,
                PhoneOnlineMapSource.KARTVERKET_TOPO,
                PhoneOnlineMapSource.ICGC_TOPO,
                PhoneOnlineMapSource.IGN_SPAIN_TOPO,
                PhoneOnlineMapSource.IGN_SPAIN_ORTHOPHOTO,
                PhoneOnlineMapSource.SWISS_IMAGE,
                PhoneOnlineMapSource.SWISS_TOPO,
                PhoneOnlineMapSource.SWISS_TOPO_10K,
                PhoneOnlineMapSource.SWISS_TOPO_WINTER,
                PhoneOnlineMapSource.USGS_IMAGERY,
                PhoneOnlineMapSource.USGS_TOPO,
            ),
            PhoneMapRendererCatalog.supportedOnlineSources(),
        )
        assertEquals("CyclOSM", PhoneMapRendererCatalog.onlineSourceLabel(PhoneOnlineMapSource.CYCLOSM))
        assertEquals(
            "Tracestrack Topo",
            PhoneMapRendererCatalog.onlineSourceLabel(PhoneOnlineMapSource.TRACESTRACK_TOPO),
        )
        assertEquals("Satellite", PhoneMapRendererCatalog.onlineSourceLabel(PhoneOnlineMapSource.SATELLITE))
    }

    @Test
    fun availableSourcesAreTheConfiguredSubsetInSupportedOrder() {
        assertEquals(
            PhoneMapRendererCatalog
                .supportedOnlineSources()
                .filter(PhoneMapRendererCatalog::isOnlineSourceAvailable),
            PhoneMapRendererCatalog.availableOnlineSources(),
        )
        PhoneMapRendererCatalog.supportedOnlineSources().forEach { source ->
            assertEquals(
                PhoneMapRendererCatalog.providerForOnlineSource(source) != null,
                PhoneMapRendererCatalog.isOnlineSourceAvailable(source),
            )
        }
    }

    @Test
    fun availableMapPickersFollowTheSavedProviderOrder() {
        val reordered = PhoneOnlineMapSource.entries.reversed()
        val expected = PhoneMapRendererCatalog.availableOnlineSources().reversed()

        assertEquals(expected, PhoneMapRendererCatalog.availableOnlineSources(sourceOrder = reordered))
        assertEquals(expected, PhoneMapRendererCatalog.availableComparisonOnlineSources(sourceOrder = reordered))
    }

    @Test
    fun hiddenProvidersAreExcludedFromBothDropdownsWithoutChangingAvailability() {
        val hidden = setOf(PhoneOnlineMapSource.OPEN_TOPO, PhoneOnlineMapSource.ESRI_WORLD_IMAGERY)
        val expected = PhoneMapRendererCatalog.availableOnlineSources().filterNot { it in hidden }

        assertEquals(expected, PhoneMapRendererCatalog.availableOnlineSources(hidden))
        assertEquals(expected, PhoneMapRendererCatalog.availableComparisonOnlineSources(hidden))
        hidden.forEach { assertTrue(PhoneMapRendererCatalog.isOnlineSourceAvailable(it)) }
    }

    @Test
    fun everyProviderCanBeHiddenAndEnabledAgain() {
        val all = PhoneMapRendererCatalog.supportedOnlineSources().toSet()

        assertTrue(PhoneMapRendererCatalog.availableOnlineSources(all).isEmpty())
        assertTrue(PhoneMapRendererCatalog.availableComparisonOnlineSources(all).isEmpty())
        val restored = PhoneMapRendererCatalog.availableOnlineSources(all - PhoneOnlineMapSource.CYCLOSM)
        assertEquals(listOf(PhoneOnlineMapSource.CYCLOSM), restored)
    }

    @Test
    fun cyclOsmUsesTheOfficialKeylessRasterProvider() {
        val provider = requireNotNull(PhoneMapRendererCatalog.providerForOnlineSource(PhoneOnlineMapSource.CYCLOSM))

        assertEquals("cyclosm", provider.id)
        assertEquals("CyclOSM", provider.displayName)
        assertEquals(20, provider.maximumZoom)
        assertEquals(
            "<a href=\"https://www.cyclosm.org/\">CyclOSM</a> | Map data: " +
                "<a href=\"https://www.openstreetmap.org/copyright\">© OpenStreetMap contributors</a>",
            provider.attribution,
        )
        assertEquals(
            "https://a.tile-cyclosm.openstreetmap.fr/cyclosm/{z}/{x}/{y}.png",
            provider.rasterTileUrlTemplate,
        )
        assertTrue(PhoneMapRendererCatalog.isOnlineSourceAvailable(PhoneOnlineMapSource.CYCLOSM))
    }

    @Test
    fun newProvidersAreAvailableWithoutKeysAndRoundTripTheirSavedSelection() {
        val sources =
            listOf(
                PhoneOnlineMapSource.OPEN_FREE_MAP,
                PhoneOnlineMapSource.IGN_ORTHOPHOTO,
                PhoneOnlineMapSource.SWISS_TOPO,
                PhoneOnlineMapSource.SWISS_IMAGE,
                PhoneOnlineMapSource.USGS_TOPO,
                PhoneOnlineMapSource.USGS_IMAGERY,
                PhoneOnlineMapSource.ESRI_WORLD_IMAGERY,
                PhoneOnlineMapSource.BKG_TOPPLUS_OPEN,
                PhoneOnlineMapSource.SWISS_TOPO_WINTER,
                PhoneOnlineMapSource.SWISS_TOPO_10K,
                PhoneOnlineMapSource.IGN_TOPO_1950,
            ) + nationalSources
        sources.forEach { source ->
            val provider = requireNotNull(PhoneMapRendererCatalog.providerForOnlineSource(source))
            assertTrue(PhoneMapRendererCatalog.availableComparisonOnlineSources().contains(source))
            assertEquals(source, PhoneOnlineMapSource.fromStorageValue(source.name))
            assertEquals(provider.id, source.diagnosticProviderId())
            assertTrue(provider.attribution.contains("https://"))
            assertTrue(!provider.rasterTileUrlTemplate.contains("key="))
        }
        val vector = requireNotNull(PhoneMapRendererCatalog.providerForOnlineSource(PhoneOnlineMapSource.OPEN_FREE_MAP))
        assertEquals("https://tiles.openfreemap.org/styles/liberty", vector.styleUrl)
        val esri =
            requireNotNull(PhoneMapRendererCatalog.providerForOnlineSource(PhoneOnlineMapSource.ESRI_WORLD_IMAGERY))
        assertTrue(esri.rasterTileUrlTemplate.endsWith("/tile/{z}/{y}/{x}"))
        val bkg = requireNotNull(PhoneMapRendererCatalog.providerForOnlineSource(PhoneOnlineMapSource.BKG_TOPPLUS_OPEN))
        assertTrue(bkg.rasterTileUrlTemplate.contains("/web_scale/default/WEBMERCATOR/{z}/{y}/{x}.png"))
        assertTrue(bkg.attribution.contains("dl-de/by-2-0"))
        assertEquals(18, bkg.maximumZoom)
    }

    @Test
    fun nationalProvidersStayInsideTheirCoverageAndCreditTheirAgency() {
        nationalSources.forEach { source ->
            val provider = requireNotNull(PhoneMapRendererCatalog.providerForOnlineSource(source))
            assertTrue("${source.name} needs bounds", provider.bounds != null)
            assertTrue(provider.attribution.contains("©") || provider.attribution.contains("basemap.at"))
            assertTrue(provider.rasterTileUrlTemplate.startsWith("https://"))
            listOf("{z}", "{x}", "{y}").forEach { assertTrue(provider.rasterTileUrlTemplate.contains(it)) }
        }
        val aerial =
            setOf(
                PhoneOnlineMapSource.BASEMAP_AT_ORTHOPHOTO,
                PhoneOnlineMapSource.CUZK_ORTHOPHOTO,
                PhoneOnlineMapSource.BAYERN_ORTHOPHOTO,
                PhoneOnlineMapSource.GSI_ORTHOPHOTO,
                PhoneOnlineMapSource.IGN_SPAIN_ORTHOPHOTO,
            )
        nationalSources.forEach { assertEquals(it in aerial, it.isAerialImagery()) }
        // Services that serve rows before columns.
        listOf(
            PhoneOnlineMapSource.BASEMAP_AT,
            PhoneOnlineMapSource.CUZK_TOPO,
            PhoneOnlineMapSource.KARTVERKET_TOPO,
            PhoneOnlineMapSource.NSW_TOPO,
        ).forEach { source ->
            val template = requireNotNull(PhoneMapRendererCatalog.providerForOnlineSource(source)).rasterTileUrlTemplate
            assertTrue(template.contains("{z}/{y}/{x}"))
        }
    }

    @Test
    fun mapsStopAtTheDeepestZoomTheirServiceDraws() {
        val zooms =
            mapOf(
                PhoneOnlineMapSource.IGN_TOPO_1950 to 3..15,
                PhoneOnlineMapSource.NSW_TOPO to 5..16,
                PhoneOnlineMapSource.PIEDMONT_TOPO to 0..17,
                PhoneOnlineMapSource.SOUTH_TYROL_TOPO to 0..20,
                PhoneOnlineMapSource.SWISS_TOPO_10K to 0..19,
            )
        zooms.forEach { (source, range) ->
            val provider = requireNotNull(PhoneMapRendererCatalog.providerForOnlineSource(source))
            assertEquals(source.name, range, provider.minimumZoom..provider.maximumZoom)
        }
    }

    @Test
    fun theDefaultMapIsStillOpenTopoMap() {
        assertEquals(PhoneOnlineMapSource.OPEN_TOPO, PhoneOnlineMapSource.fromStorageValue(null))
    }

    @Test
    fun satelliteProviderFactoryRequiresAConfiguredKey() {
        assertEquals(null, mapTilerSatelliteProvider(""))
        val provider = requireNotNull(mapTilerSatelliteProvider("test-maptiler-key"))

        assertEquals("maptiler_satellite", provider.id)
        assertEquals("Satellite", provider.displayName)
        assertEquals(22, provider.maximumZoom)
        assertTrue(provider.rasterTileUrlTemplate.contains("satellite-v4/{z}/{x}/{y}.jpg"))
    }

    @Test
    fun unavailablePersistedSatelliteFallsBackWithoutChangingPreferenceValue() {
        assertEquals(
            PhoneOnlineMapSource.OPEN_TOPO,
            effectiveOnlineMapSource(PhoneOnlineMapSource.SATELLITE) { source ->
                source != PhoneOnlineMapSource.SATELLITE
            },
        )
        assertEquals(
            PhoneOnlineMapSource.SATELLITE,
            PhoneOnlineMapSource.fromStorageValue(PhoneOnlineMapSource.SATELLITE.name),
        )
    }

    @Test
    fun tracestrackProviderRequiresAConfiguredKey() {
        assertEquals(null, tracestrackTopoProvider(""))
        val provider = requireNotNull(tracestrackTopoProvider("test-tracestrack-key"))

        assertEquals("tracestrack_topo", provider.id)
        assertEquals("Tracestrack Topo", provider.displayName)
        assertEquals(19, provider.maximumZoom)
        assertEquals(
            "Data: <a href=\"https://www.openstreetmap.org/copyright\">© OpenStreetMap contributors</a>, " +
                "SRTM, GEBCO, SONNY's LiDAR DTM, NASADEM, ESA WorldCover; " +
                "<a href=\"https://tracestrack.com/\">Maps © Tracestrack</a>",
            provider.attribution,
        )
        assertEquals(
            "https://tile.tracestrack.com/topo__/{z}/{x}/{y}.webp?key=test-tracestrack-key",
            provider.rasterTileUrlTemplate,
        )
    }

    @Test
    fun unavailablePersistedTracestrackFallsBackWithoutChangingPreferenceValue() {
        assertEquals(
            PhoneOnlineMapSource.OPEN_TOPO,
            effectiveOnlineMapSource(PhoneOnlineMapSource.TRACESTRACK_TOPO) { source ->
                source != PhoneOnlineMapSource.TRACESTRACK_TOPO
            },
        )
        assertEquals(
            PhoneOnlineMapSource.TRACESTRACK_TOPO,
            PhoneOnlineMapSource.fromStorageValue(PhoneOnlineMapSource.TRACESTRACK_TOPO.name),
        )
    }

    @Test
    fun bavariaTopoIsTheOfficialTopographicMapAndStopsBeforeTheLandRegisterPlan() {
        val topo = PhoneNationalOnlineProviders.bayernTopo

        assertTrue(topo.rasterTileUrlTemplate.orEmpty().contains("/by_amtl_karte/"))
        assertEquals(17, topo.maximumZoom)
        assertEquals(19, PhoneNationalOnlineProviders.bayernOrthophoto.maximumZoom)
    }

    private val nationalSources =
        listOf(
            PhoneOnlineMapSource.BASEMAP_AT,
            PhoneOnlineMapSource.BASEMAP_AT_ORTHOPHOTO,
            PhoneOnlineMapSource.CUZK_TOPO,
            PhoneOnlineMapSource.CUZK_ORTHOPHOTO,
            PhoneOnlineMapSource.BAYERN_TOPO,
            PhoneOnlineMapSource.BAYERN_ORTHOPHOTO,
            PhoneOnlineMapSource.GSI_TOPO,
            PhoneOnlineMapSource.GSI_ORTHOPHOTO,
            PhoneOnlineMapSource.KARTVERKET_TOPO,
            PhoneOnlineMapSource.IGN_SPAIN_TOPO,
            PhoneOnlineMapSource.IGN_SPAIN_ORTHOPHOTO,
            PhoneOnlineMapSource.ICGC_TOPO,
            PhoneOnlineMapSource.PIEDMONT_TOPO,
            PhoneOnlineMapSource.SOUTH_TYROL_TOPO,
            PhoneOnlineMapSource.NSW_TOPO,
        )
}
