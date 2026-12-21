package com.glancemap.glancemapcompanionapp.map.settings

import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapOrientation
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineDemSource
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.tools.phoneOnlineSourceDragShift
import com.glancemap.glancemapcompanionapp.map.tools.phoneOnlineSourceDragTargetIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapSettingsTest {
    @Test
    fun markerStylesRoundTripThroughStorage() {
        PhoneMapMarkerStyle.entries.forEach { style ->
            assertEquals(style, PhoneMapMarkerStyle.fromStorageValue(style.storageValue))
        }
        // Same stored value as the watch's dot-only style.
        assertEquals("DOT_ONLY", PhoneMapMarkerStyle.DOT_ONLY.storageValue)
        assertEquals(PhoneMapMarkerStyle.DOT, PhoneMapMarkerStyle.fromStorageValue(null))
        assertEquals(PhoneMapMarkerStyle.DOT, PhoneMapMarkerStyle.fromStorageValue("UNKNOWN"))
    }

    @Test
    fun zoomButtonsModesRoundTripThroughStorage() {
        PhoneMapZoomButtonsMode.entries.forEach { mode ->
            assertEquals(mode, PhoneMapZoomButtonsMode.fromStorageValue(mode.storageValue))
        }
        assertEquals("HIDE_MINUS", PhoneMapZoomButtonsMode.HIDE_MINUS.storageValue)
        assertEquals(PhoneMapZoomButtonsMode.BOTH, PhoneMapZoomButtonsMode.fromStorageValue(null))
    }

    @Test
    fun defaultsMirrorWatchMapDisplayAndZoomDefaults() {
        val settings = PhoneMapSettings()

        assertEquals(PhoneMapMarkerAnchor.CENTER, settings.markerAnchor)
        assertFalse(settings.autoRecenterEnabled)
        assertEquals(5, settings.autoRecenterDelaySeconds)
        assertEquals(PhoneMapNorthIndicatorMode.ALWAYS, settings.northIndicatorMode)
        assertEquals(PhoneMapMarkerStyle.DOT, settings.markerStyle)
        assertEquals(PhoneMapZoomButtonsMode.BOTH, settings.zoomButtonsMode)
        assertFalse(settings.gpsAccuracyCircleEnabled)
        assertFalse(settings.liveElevationEnabled)
        assertFalse(settings.liveDistanceEnabled)
        assertFalse(settings.distanceMeasurementEnabled)
        assertFalse(settings.hillShadingEnabled)
        assertFalse(settings.tiltedViewEnabled)
        assertTrue(settings.onlineElevationEnabled)
        assertFalse(settings.reliefOverlayEnabled)
        assertFalse(settings.nightModeEnabled)
        assertEquals(PhoneMapNorthReferenceMode.TRUE, settings.northReferenceMode)
        assertEquals(PhoneOfflineDemSource.STANDARD, settings.demSource)
        assertTrue(settings.hiddenOnlineSources.isEmpty())
        assertEquals(PhoneOnlineMapSource.entries, settings.onlineSourceOrder)
    }

    @Test
    fun onlineSourceOrderRepairsMissingEntriesAndMovesVisibleMapsWithoutReorderingUnavailableMaps() {
        val allSources = PhoneOnlineMapSource.entries
        val normalized =
            normalizePhoneOnlineSourceOrder(
                listOf(PhoneOnlineMapSource.CYCLOSM, PhoneOnlineMapSource.CYCLOSM),
            )
        assertEquals(
            listOf(PhoneOnlineMapSource.CYCLOSM) + allSources.filterNot { it == PhoneOnlineMapSource.CYCLOSM },
            normalized,
        )

        val visible =
            listOf(PhoneOnlineMapSource.OPEN_TOPO, PhoneOnlineMapSource.CYCLOSM, PhoneOnlineMapSource.OPEN_STREET_MAP)
        val reordered =
            reorderPhoneOnlineSourceOrder(
                allSources,
                visible,
                PhoneOnlineMapSource.OPEN_TOPO,
                targetIndex = 1,
            )

        assertEquals(
            listOf(PhoneOnlineMapSource.OPEN_STREET_MAP, PhoneOnlineMapSource.OPEN_TOPO, PhoneOnlineMapSource.CYCLOSM),
            reordered.filter { it in visible },
        )
        assertEquals(allSources.filterNot { it in visible }, reordered.filterNot { it in visible })
    }

    @Test
    fun anUntouchedLegacyOrderMovesToTheGroupedDefaultAndACustomOrderIsKept() {
        val legacy = LEGACY_DEFAULT_ONLINE_SOURCE_ORDER.joinToString(",")
        assertEquals(PhoneOnlineMapSource.entries, normalizePhoneOnlineSourceOrder(parsePhoneOnlineSourceOrder(legacy)))

        val custom = listOf("CYCLOSM") + LEGACY_DEFAULT_ONLINE_SOURCE_ORDER.filterNot { it == "CYCLOSM" }
        val restored = normalizePhoneOnlineSourceOrder(parsePhoneOnlineSourceOrder(custom.joinToString(",")))
        assertEquals(custom, restored.take(custom.size).map { it.name })
        assertEquals(PhoneOnlineMapSource.BASEMAP_AT, restored[custom.size])

        assertTrue(parsePhoneOnlineSourceOrder(null).isEmpty())
        assertEquals(listOf(PhoneOnlineMapSource.CYCLOSM), parsePhoneOnlineSourceOrder("CYCLOSM,REMOVED_MAP"))
    }

    @Test
    fun distanceMeasurementIsOptInFromMapSettings() {
        assertFalse(PhoneMapSettings().distanceMeasurementEnabled)
        assertTrue(PhoneMapSettings().copy(distanceMeasurementEnabled = true).distanceMeasurementEnabled)
    }

    @Test
    fun normalizationClampsTheRecenterDelay() {
        val normalized = PhoneMapSettings(autoRecenterDelaySeconds = 100).normalized()

        assertEquals(MAX_PHONE_MAP_AUTO_RECENTER_DELAY_SECONDS, normalized.autoRecenterDelaySeconds)
    }

    @Test
    fun terrain3dOptionsUseDefaultsAndReliefStrengthIsClamped() {
        val settings = PhoneMapSettings()
        assertFalse(settings.terrain3dHikingThemeEnabled)
        assertEquals(50, settings.terrain3dReliefStrengthPercent)
        assertFalse(
            "Elevation colours were removed from the 3D settings",
            PhoneMapSettings::class.java.declaredFields.any { it.name.contains("ElevationColors", ignoreCase = true) },
        )
        val tooStrong = PhoneMapSettings(terrain3dReliefStrengthPercent = 150).normalized()
        val negative = PhoneMapSettings(terrain3dReliefStrengthPercent = -5).normalized()
        assertEquals(100, tooStrong.terrain3dReliefStrengthPercent)
        assertEquals(0, negative.terrain3dReliefStrengthPercent)
    }

    @Test
    fun reliefStrengthDefaultsToHalfUntilChosenAndKeepsAChosenValue() {
        // Never saved: the new default.
        assertEquals(50, phoneTerrain3dReliefPercent(stored = null, legacy = null))
        // Saved under the current key, including off.
        assertEquals(0, phoneTerrain3dReliefPercent(stored = 0, legacy = null))
        assertEquals(80, phoneTerrain3dReliefPercent(stored = 80, legacy = 30))
        assertEquals(0, phoneTerrain3dReliefPercent(stored = 0, legacy = 70))
        // The first key always held 0 until the slider moved, so only a raised value is kept.
        assertEquals(30, phoneTerrain3dReliefPercent(stored = null, legacy = 30))
        assertEquals(50, phoneTerrain3dReliefPercent(stored = null, legacy = 0))
    }

    @Test
    fun northIndicatorModesOnlyShowInTheirConfiguredOrientation() {
        val northUp = PhoneMapMode(orientation = PhoneMapOrientation.NORTH_UP)
        val headingUp = PhoneMapMode(orientation = PhoneMapOrientation.HEADING_UP)

        assertEquals(true, PhoneMapNorthIndicatorMode.ALWAYS.isVisibleFor(northUp, false))
        assertEquals(true, PhoneMapNorthIndicatorMode.ALWAYS.isVisibleFor(headingUp, true))
        assertEquals(true, PhoneMapNorthIndicatorMode.NORTH_UP_ONLY.isVisibleFor(northUp, true))
        assertEquals(false, PhoneMapNorthIndicatorMode.NORTH_UP_ONLY.isVisibleFor(headingUp, true))
        assertEquals(true, PhoneMapNorthIndicatorMode.COMPASS_ONLY.isVisibleFor(headingUp, true))
        assertEquals(false, PhoneMapNorthIndicatorMode.COMPASS_ONLY.isVisibleFor(northUp, true))
        assertEquals(false, PhoneMapNorthIndicatorMode.COMPASS_ONLY.isVisibleFor(headingUp, false))
        assertEquals(false, PhoneMapNorthIndicatorMode.NEVER.isVisibleFor(northUp, true))
    }

    @Test
    fun draggedSourceTargetsTheSlotItPassesHalfwayAndStaysInTheList() {
        assertEquals(2, phoneOnlineSourceDragTargetIndex(2, dragOffsetPx = 49f, rowPitchPx = 100, count = 5))
        assertEquals(3, phoneOnlineSourceDragTargetIndex(2, dragOffsetPx = 51f, rowPitchPx = 100, count = 5))
        assertEquals(0, phoneOnlineSourceDragTargetIndex(2, dragOffsetPx = -260f, rowPitchPx = 100, count = 5))
        assertEquals(4, phoneOnlineSourceDragTargetIndex(2, dragOffsetPx = 900f, rowPitchPx = 100, count = 5))
        assertEquals(-1, phoneOnlineSourceDragTargetIndex(-1, dragOffsetPx = 300f, rowPitchPx = 100, count = 5))
    }

    @Test
    fun rowsBetweenTheDraggedRowAndItsTargetSlideTowardTheOldSlot() {
        // Dragging row 1 down to slot 3: rows 2 and 3 move up, the others stay.
        assertEquals(listOf(0, 0, -1, -1, 0), (0..4).map { phoneOnlineSourceDragShift(it, 1, 3) })
        // Dragging row 3 up to slot 1: rows 1 and 2 move down.
        assertEquals(listOf(0, 1, 1, 0, 0), (0..4).map { phoneOnlineSourceDragShift(it, 3, 1) })
        assertEquals(listOf(0, 0, 0), (0..2).map { phoneOnlineSourceDragShift(it, -1, -1) })
    }
}
