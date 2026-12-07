package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * What the whole-trip profile's fingers do: select a day, drag a night, zoom and pan. Positions arrive as
 * fractions of the profile's width, so this holds no pixels; the composable refreshes the plan and callbacks.
 */
@Stable
internal class TripProfileInteraction(
    private val totalMeters: Double,
) {
    var window by mutableStateOf(MissionProfileWindow.whole(totalMeters))
        private set
    var drag by mutableStateOf<MissionNightDrag?>(null)
        private set
    private var panning = false

    /** Holding a dragged night near an edge pans the zoomed view, and the night with it. */
    val edge = ProfileEdgeAutoScroll().also { it.onScroll = ::autoScroll }

    var profile: List<MissionTripProfileStage> = emptyList()
    var handles: List<MissionNightHandle> = emptyList()
    var selectedDayId: String? = null
    var onSelectDay: (String) -> Unit = {}
    var onMoveNight: (MissionNightDrag) -> Unit = {}
    var onDragNight: (MissionNightDrag?) -> Unit = {}
    var onGrab: () -> Unit = {}

    fun tap(fraction: Float) {
        val tripMeters = window.metersAt(fraction)
        profile.dayAtFraction((tripMeters / totalMeters).toFloat())?.let(onSelectDay)
    }

    /** A pinch drops any night being dragged and zooms around the point between the fingers. */
    fun pinch(
        fraction: Float,
        zoom: Double,
    ) {
        if (drag != null) show(null)
        panning = false
        edge.stop()
        window = window.zoomedBy(zoom, window.metersAt(fraction), totalMeters)
    }

    /** The zoom buttons focus on the selected day when it is on screen, else on the middle of the view. */
    fun zoomBy(factor: Double) {
        val focus =
            profile
                .firstOrNull { it.dayId == selectedDayId }
                ?.let { (it.startMeters + it.endMeters) / 2.0 }
                ?.takeIf { it in window.startMeters..window.endMeters }
                ?: (window.startMeters + window.lengthMeters / 2.0)
        window = window.zoomedBy(factor, focus, totalMeters)
    }

    fun reveal(
        stages: List<MissionTripProfileStage>,
        dayId: String?,
    ) {
        stages.firstOrNull { it.dayId == dayId }?.let { stage ->
            window = window.showing(stage.startMeters, stage.endMeters, totalMeters)
        }
    }

    /** A drag grabs the nearest night within [reachFraction] of the width, or pans when zoomed in. */
    fun dragStart(
        fraction: Float,
        reachFraction: Float,
    ) {
        val handle = handles.grabbedAt(window.metersAt(fraction), reachFraction * window.lengthMeters)
        if (handle != null) {
            onGrab()
            show(MissionNightDrag(handle, handle.tripMeters))
        } else {
            panning = window.isZoomed(totalMeters)
        }
    }

    /** Moves the grabbed night, or the view, by [fraction] of the width; true when the drag was used. */
    fun dragBy(fraction: Float): Boolean {
        val meters = fraction * window.lengthMeters
        val current = drag
        return when {
            current != null -> {
                show(current.copy(draggedTripMeters = current.draggedTripMeters + meters))
                true
            }
            panning -> {
                window = window.pannedBy(-meters, totalMeters)
                true
            }
            else -> false
        }
    }

    fun dragEnd() {
        drag?.takeIf(MissionNightDrag::moved)?.let(onMoveNight)
        dragCancel()
    }

    fun dragCancel() {
        show(null)
        panning = false
        edge.stop()
    }

    /** Slides the view by [windows] widths and moves the held night as far, so it stays under the finger. */
    private fun autoScroll(windows: Double) {
        val current = drag ?: return
        val before = window.startMeters
        window = window.pannedBy(windows * window.lengthMeters, totalMeters)
        val moved = window.startMeters - before
        if (moved != 0.0) show(current.copy(draggedTripMeters = current.draggedTripMeters + moved))
    }

    // The map follows the 50 m snapped target, not every pixel of the finger, and hears when the drag ends.
    private fun show(next: MissionNightDrag?) {
        if (next?.targetTripMeters != drag?.targetTripMeters) onDragNight(next)
        drag = next
    }
}
