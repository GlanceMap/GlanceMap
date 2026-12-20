package com.glancemap.glancemapcompanionapp.map

import androidx.compose.runtime.mutableStateOf
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapFeature
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapFeatureKind
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapFeatureType
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoi
import com.glancemap.glancemapcompanionapp.map.poi.phoneMapPoiStacks
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPlaceCardSlots
import com.glancemap.glancemapcompanionapp.map.popups.phoneMapPlaceCardActions
import com.glancemap.glancemapcompanionapp.map.popups.position
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.poi.PoiType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneMapPlaceCardActionsTest {
    private val poi = PhoneMapPoi("poi", "source", GeoPoint(46.0, 6.0), PoiType.GENERIC, "POI", null)
    private val feature =
        PhoneOfflineMapFeature(
            kind = PhoneOfflineMapFeatureKind.POINT,
            type = PhoneOfflineMapFeatureType.PEAK,
            name = "Summit",
            location = GeoPoint(46.2, 6.3),
            elevationMeters = 1_000,
        )

    @Test
    fun savingFeatureSetsNameAndPointBeforeDismissingIt() {
        val selected = mutableStateOf<PhoneMapPoi?>(poi)
        val identified = mutableStateOf<PhoneOfflineMapFeature?>(feature)
        val name = mutableStateOf("")
        val ui = mutableStateOf(PhoneMapUiState())
        val events = mutableListOf<String>()
        val actions =
            phoneMapPlaceCardActions(
                PhoneMapPlaceCardSlots(selected, identified, name, ui),
                navigate = { events.add("navigate:${it.name}") },
                selectPoint = { point ->
                    events.add("${name.value}:${point.latitude},${point.longitude}:${identified.value?.name}")
                },
            )

        actions.onNavigateFeature(feature)
        actions.onSaveFeature(feature)

        assertEquals(listOf("navigate:Summit", "Summit:46.2,6.3:Summit"), events)
        assertNull(identified.value)
        assertEquals(poi, selected.value)
    }

    @Test
    fun checkpointAndDismissActionsUpdateOnlyTheSelectedCardAndUseCurrentUi() {
        val selected = mutableStateOf<PhoneMapPoi?>(poi)
        val identified = mutableStateOf<PhoneOfflineMapFeature?>(feature)
        val ui = mutableStateOf(PhoneMapUiState())
        val actions =
            phoneMapPlaceCardActions(
                PhoneMapPlaceCardSlots(selected, identified, mutableStateOf(""), ui),
                navigate = {},
                selectPoint = {},
            )

        actions.onDismissPoi()
        assertNull(selected.value)
        assertEquals(feature, identified.value)
        selected.value = poi
        ui.value = ui.value.copy(toolLauncherExpanded = true)
        val expected = ui.value.openToolPage(MapTool.HIKE, featureSettings = false)
        actions.onPoiCheckpointAdded()
        assertNull(selected.value)
        assertEquals(feature, identified.value)
        assertEquals(expected, ui.value)
        actions.onFeatureCheckpointAdded()
        assertNull(identified.value)
        assertEquals(expected, ui.value)
        identified.value = feature
        actions.onDismissFeature()
        assertNull(identified.value)
    }

    @Test
    fun stackArrowsShowTheOtherPoisAtThePlaceAndWrapRound() {
        val spring = poi.copy(id = "spring", label = "Spring")
        val shelter = poi.copy(id = "shelter", label = "Shelter")
        val selected = mutableStateOf<PhoneMapPoi?>(spring)
        val identified = mutableStateOf<PhoneOfflineMapFeature?>(null)
        val actions =
            phoneMapPlaceCardActions(
                PhoneMapPlaceCardSlots(selected, identified, mutableStateOf(""), mutableStateOf(PhoneMapUiState())),
                navigate = {},
                selectPoint = {},
            )
        val stack = listOf(spring, shelter, poi).phoneMapPoiStacks().single()

        // Ids sort poi, shelter, spring.
        val last = requireNotNull(stack.position(requireNotNull(selected.value), actions.onSelectPoi))
        assertEquals(2 to 3, last.index to last.count)
        last.onPrevious()
        assertEquals(shelter, selected.value)
        last.onNext()
        assertEquals(poi, selected.value)
        val first = requireNotNull(stack.position(poi, actions.onSelectPoi))
        assertEquals(0, first.index)
        first.onNext()
        assertEquals(shelter, selected.value)
    }

    @Test
    fun aLonePoiHasNoStackPosition() {
        val stack = listOf(poi).phoneMapPoiStacks().single()

        assertNull(stack.position(poi) {})
    }
}
