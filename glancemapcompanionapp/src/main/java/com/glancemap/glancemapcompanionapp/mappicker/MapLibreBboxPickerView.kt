package com.glancemap.glancemapcompanionapp.mappicker

import android.content.Context
import com.glancemap.glancemapcompanionapp.map.maplibre.requestLastKnownLocation
import com.glancemap.glancemapcompanionapp.mappicker.WatchInstalledCoverageOverlay
import com.glancemap.glancemapcompanionapp.transfer.WatchInstalledCoverageArea
import org.maplibre.android.maps.MapLibreMap

internal class MapLibreBboxPickerView(
    context: Context,
    initialBounds: MapPickerBounds,
    private val useLocationDefault: Boolean,
    watchInstalledCoverageAreas: List<WatchInstalledCoverageArea>,
    private val onBoundsChanged: (String) -> Unit,
    onReady: () -> Unit,
) : BaseMapLibrePickerView(context, onReady) {
    private var selectedBounds = initialBounds
    private var watchInstalledCoverageAreas = watchInstalledCoverageAreas
    private val watchCoverageOverlay =
        WatchInstalledCoverageOverlay(
            context = context,
            areasProvider = { this.watchInstalledCoverageAreas },
            mapProvider = { map },
        )
    private val overlay =
        BboxSelectionOverlay(
            context = context,
            boundsProvider = { selectedBounds },
            mapProvider = { map },
            onBoundsChanged = { bounds ->
                setSelectedBounds(bounds)
            },
        )

    init {
        addView(
            watchCoverageOverlay,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
        )
        addView(
            overlay,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
        )
    }

    fun setWatchInstalledCoverageAreas(areas: List<WatchInstalledCoverageArea>) {
        watchInstalledCoverageAreas = areas
        watchCoverageOverlay.invalidate()
    }

    fun setFineControlEnabled(enabled: Boolean) {
        overlay.fineControlEnabled = enabled
        overlay.invalidate()
    }

    override fun onStyleReady(map: MapLibreMap) {
        map.addOnMapClickListener(
            MapLibreMap.OnMapClickListener { point ->
                setSelectedBounds(selectedBounds.movedTo(point.latitude, point.longitude))
                true
            },
        )
        setSelectedBounds(selectedBounds)
        moveCameraToBounds(selectedBounds, paddingDp = 44)
        if (useLocationDefault) {
            centerOnLastKnownLocation()
        }
    }

    private fun centerOnLastKnownLocation() {
        requestLastKnownLocation(context) { location ->
            val bounds = MapPickerBounds.defaultAround(location.latitude, location.longitude)
            setSelectedBounds(bounds)
            moveCameraToBounds(bounds, paddingDp = 44)
        }
    }

    private fun setSelectedBounds(bounds: MapPickerBounds) {
        selectedBounds = bounds
        overlay.invalidate()
        onBoundsChanged(bounds.toBboxString())
    }
}
