@file:Suppress("ComplexMethod", "LargeClass", "LongMethod", "MagicNumber", "TooManyFunctions")

package com.glancemap.glancemapcompanionapp.mappicker

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import androidx.core.content.ContextCompat
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.maplibre.ensureMapLibreConfigured
import com.glancemap.glancemapcompanionapp.map.maplibre.mapLibreRasterStyleJson
import com.glancemap.glancemapcompanionapp.map.maplibre.requestLastKnownLocation
import com.glancemap.glancemapcompanionapp.map.render.PhoneMapRendererCatalog
import com.glancemap.glancemapcompanionapp.mappicker.RoutingTileOverlay
import com.glancemap.glancemapcompanionapp.mappicker.WatchInstalledCoverageOverlay
import com.glancemap.glancemapcompanionapp.transfer.WatchInstalledCoverageArea
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

private const val MAP_PICKER_MIN_ZOOM = 2.0
private const val MAP_PICKER_MAX_ZOOM = 18.0
private const val MAP_PICKER_ZOOM_STEP = 1.0

private val MAP_PICKER_FALLBACK_COLOR = 0xffeef1f5.toInt()

internal class MapLibreRoutingTilePickerView(
    context: Context,
    private val initialBounds: MapPickerBounds,
    private val useLocationDefault: Boolean,
    watchInstalledCoverageAreas: List<WatchInstalledCoverageArea>,
    private val onSelectionChanged: (bbox: String, tiles: List<String>) -> Unit,
    onReady: () -> Unit,
) : BaseMapLibrePickerView(context, onReady) {
    private val selectedTiles = linkedSetOf<RoutingTile>()
    private var watchInstalledCoverageAreas = watchInstalledCoverageAreas
    private val watchCoverageOverlay =
        WatchInstalledCoverageOverlay(
            context = context,
            areasProvider = { this.watchInstalledCoverageAreas },
            mapProvider = { map },
        )
    private val overlay =
        RoutingTileOverlay(
            context = context,
            selectedTilesProvider = { selectedTiles.toSet() },
            mapProvider = { map },
        )

    init {
        selectedTiles += routingTilesForBounds(initialBounds)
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

    override fun onStyleReady(map: MapLibreMap) {
        map.addOnMapClickListener(
            MapLibreMap.OnMapClickListener { point ->
                toggleTileAt(point)
                true
            },
        )
        notifySelection()
        moveCameraToBounds(selectedBounds() ?: initialBounds, paddingDp = 36)
        if (useLocationDefault) {
            centerOnLastKnownLocation()
        }
    }

    private fun centerOnLastKnownLocation() {
        requestLastKnownLocation(context) { location ->
            val tile = RoutingTile.containing(location.latitude, location.longitude)
            selectedTiles.clear()
            selectedTiles += tile
            overlay.invalidate()
            notifySelection()
            moveCameraToBounds(tile.bounds, paddingDp = 36)
        }
    }

    private fun toggleTileAt(point: LatLng) {
        val tile = RoutingTile.containing(point.latitude, point.longitude)
        if (selectedTiles.contains(tile)) {
            selectedTiles -= tile
        } else {
            selectedTiles += tile
        }
        overlay.invalidate()
        notifySelection()
    }

    private fun selectedBounds(): MapPickerBounds? {
        if (selectedTiles.isEmpty()) return null
        val west = selectedTiles.minOf { it.west }.toDouble()
        val south = selectedTiles.minOf { it.south }.toDouble()
        val east = selectedTiles.maxOf { it.east }.toDouble()
        val north = selectedTiles.maxOf { it.north }.toDouble()
        return MapPickerBounds(west, south, east, north)
    }

    private fun notifySelection() {
        val bounds = selectedBounds()
        if (bounds == null) {
            onSelectionChanged("", emptyList())
            return
        }
        onSelectionChanged(
            bounds.toBboxString(),
            selectedTiles.map { it.fileName }.sorted(),
        )
    }
}

internal abstract class BaseMapLibrePickerView(
    context: Context,
    private val onReady: () -> Unit,
) : FrameLayout(context) {
    protected val mapView: MapView
    protected var map: MapLibreMap? = null
    private var destroyed = false
    private var started = false
    private var readyNotified = false

    init {
        ensureMapLibreConfigured(context)
        setBackgroundColor(MAP_PICKER_FALLBACK_COLOR)
        mapView =
            MapView(
                context,
                MapLibreMapOptions
                    .createFromAttributes(context)
                    .textureMode(true)
                    .translucentTextureSurface(false)
                    .setPrefetchZoomDelta(0)
                    .foregroundLoadColor(MAP_PICKER_FALLBACK_COLOR),
            )
        mapView.setBackgroundColor(MAP_PICKER_FALLBACK_COLOR)
        mapView.onCreate(null)
        addView(
            mapView,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
        )
        mapView.getMapAsync { loadedMap ->
            if (destroyed) return@getMapAsync
            map = loadedMap
            configureMapCallbacks(loadedMap)
            loadedMap.setStyle(
                Style.Builder().fromJson(
                    PhoneMapRendererCatalog.utilityPickerRasterProvider.mapLibreRasterStyleJson(),
                ),
            ) {
                onStyleReady(loadedMap)
                notifyReady()
            }
        }
    }

    abstract fun onStyleReady(map: MapLibreMap)

    fun zoomIn() {
        zoomBy(MAP_PICKER_ZOOM_STEP)
    }

    fun zoomOut() {
        zoomBy(-MAP_PICKER_ZOOM_STEP)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!destroyed && !started) {
            mapView.onStart()
            mapView.onResume()
            started = true
        }
    }

    override fun onDetachedFromWindow() {
        if (!destroyed) {
            if (started) {
                mapView.onPause()
                mapView.onStop()
                started = false
            }
            mapView.onDestroy()
            destroyed = true
        }
        super.onDetachedFromWindow()
    }

    protected fun moveCameraToBounds(
        bounds: MapPickerBounds,
        paddingDp: Int,
    ) {
        val activeMap = map ?: return
        mapView.post {
            if (mapView.width == 0 || mapView.height == 0) {
                moveCameraToBounds(bounds, paddingDp)
                return@post
            }
            activeMap.moveCamera(
                CameraUpdateFactory.newLatLngBounds(
                    bounds.toMapLibreBounds(),
                    dp(paddingDp),
                ),
            )
        }
    }

    private fun configureMapCallbacks(activeMap: MapLibreMap) {
        activeMap.setMinZoomPreference(MAP_PICKER_MIN_ZOOM)
        activeMap.setMaxZoomPreference(MAP_PICKER_MAX_ZOOM)
        activeMap.addOnCameraMoveListener(
            MapLibreMap.OnCameraMoveListener {
                invalidateOverlays()
            },
        )
        activeMap.addOnCameraIdleListener(
            MapLibreMap.OnCameraIdleListener {
                invalidateOverlays()
            },
        )
    }

    private fun zoomBy(delta: Double) {
        val activeMap = map ?: return
        val nextZoom =
            (activeMap.cameraPosition.zoom + delta)
                .coerceIn(MAP_PICKER_MIN_ZOOM, MAP_PICKER_MAX_ZOOM)
        activeMap.animateCamera(CameraUpdateFactory.zoomTo(nextZoom))
    }

    private fun invalidateOverlays() {
        for (index in 0 until childCount) {
            getChildAt(index).invalidate()
        }
    }

    private fun notifyReady() {
        if (!readyNotified) {
            readyNotified = true
            onReady()
        }
    }

    protected fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}

internal class BboxSelectionOverlay(
    context: Context,
    private val boundsProvider: () -> MapPickerBounds,
    private val mapProvider: () -> MapLibreMap?,
    private val onBoundsChanged: (MapPickerBounds) -> Unit,
) : View(context) {
    var fineControlEnabled: Boolean = false
    private var activeHandle: BboxHandle? = null
    private var moveDragPending = false
    private var moveDragActive = false
    private var downX = 0f
    private var downY = 0f
    private var moveStartPoint: LatLng? = null
    private var moveStartBounds: MapPickerBounds? = null
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val moveDragRunnable =
        Runnable {
            if (moveDragPending) {
                moveDragActive = true
                parent?.requestDisallowInterceptTouchEvent(true)
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            }
        }
    private val strokePaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xff0b7285.toInt()
            style = Paint.Style.STROKE
            strokeWidth = dpFloat(3)
        }
    private val fillPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x330b7285
            style = Paint.Style.FILL
        }
    private val shadePaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x1f0a0f14
            style = Paint.Style.FILL
        }
    private val handleFillPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xff0b7285.toInt()
            style = Paint.Style.FILL
        }
    private val handleStrokePaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xffffffff.toInt()
            style = Paint.Style.STROKE
            strokeWidth = dpFloat(3)
        }
    private val moveHandleFillPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xe6ffffff.toInt()
            style = Paint.Style.FILL
        }
    private val moveHandleIcon = ContextCompat.getDrawable(context, R.drawable.ic_drag_pan)?.mutate()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val rect = selectionRect()
        drawOutsideShade(canvas, rect)
        canvas.drawRect(rect, fillPaint)
        canvas.drawRect(rect, strokePaint)
        handlesForRect(rect).forEach { point ->
            val radius = if (fineControlEnabled) dpFloat(9) else dpFloat(12)
            drawHandle(canvas, point, radius)
        }
        drawMoveHandle(canvas, PointF(rect.centerX(), rect.centerY()))
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val currentHandle = activeHandle
        return when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                activeHandle = handleAt(event.x, event.y)
                if (activeHandle != null) {
                    true
                } else {
                    prepareMoveDrag(event.x, event.y)
                }
            }

            MotionEvent.ACTION_MOVE -> {
                when {
                    currentHandle != null -> {
                        updateBoundsFromHandle(currentHandle, event.x, event.y)
                        true
                    }

                    moveDragPending -> {
                        if (moveDragActive) {
                            updateBoundsFromMoveDrag(event.x, event.y)
                        } else if (movedBeyondSlop(event.x, event.y)) {
                            cancelMoveDrag()
                        }
                        true
                    }

                    else -> false
                }
            }

            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL,
            -> {
                val consumed = activeHandle != null || moveDragPending
                activeHandle = null
                cancelMoveDrag()
                consumed
            }

            else -> false
        }
    }

    private fun prepareMoveDrag(
        x: Float,
        y: Float,
    ): Boolean {
        val point =
            mapProvider()
                ?.projection
                ?.fromScreenLocation(PointF(x, y))
        val canMove = moveHandleHitAt(x, y) && point != null
        if (canMove) {
            downX = x
            downY = y
            moveStartPoint = point
            moveStartBounds = boundsProvider()
            moveDragPending = true
            moveDragActive = false
            postDelayed(moveDragRunnable, ViewConfiguration.getLongPressTimeout().toLong())
        }
        return canMove
    }

    private fun updateBoundsFromHandle(
        handle: BboxHandle,
        x: Float,
        y: Float,
    ) {
        val latLng =
            mapProvider()
                ?.projection
                ?.fromScreenLocation(PointF(x, y))
                ?: return
        val current = boundsProvider()
        val nextBounds =
            if (handle == BboxHandle.Scale) {
                current.scaledTo(latLng)
            } else {
                current.resizedTo(handle, latLng)
            }
        onBoundsChanged(nextBounds)
    }

    private fun updateBoundsFromMoveDrag(
        x: Float,
        y: Float,
    ) {
        val startPoint = moveStartPoint
        val startBounds = moveStartBounds
        val point =
            mapProvider()
                ?.projection
                ?.fromScreenLocation(PointF(x, y))
        if (startPoint != null && startBounds != null && point != null) {
            onBoundsChanged(
                startBounds.translatedBy(
                    latitudeDelta = point.latitude - startPoint.latitude,
                    longitudeDelta = point.longitude - startPoint.longitude,
                ),
            )
        }
    }

    private fun MapPickerBounds.translatedBy(
        latitudeDelta: Double,
        longitudeDelta: Double,
    ): MapPickerBounds =
        MapPickerBounds.safe(
            west = west + longitudeDelta,
            south = south + latitudeDelta,
            east = east + longitudeDelta,
            north = north + latitudeDelta,
        )

    private fun MapPickerBounds.scaledTo(point: LatLng): MapPickerBounds {
        val center = center()
        val lonScale = abs(point.longitude - center.longitude) / max(lonSpan / 2.0, MIN_PICKER_SPAN / 2.0)
        val latScale = abs(point.latitude - center.latitude) / max(latSpan / 2.0, MIN_PICKER_SPAN / 2.0)
        val scale = max(max(lonScale, latScale), 0.1)
        return MapPickerBounds.safe(
            west = center.longitude - lonSpan * scale / 2.0,
            south = center.latitude - latSpan * scale / 2.0,
            east = center.longitude + lonSpan * scale / 2.0,
            north = center.latitude + latSpan * scale / 2.0,
        )
    }

    private fun MapPickerBounds.resizedTo(
        handle: BboxHandle,
        point: LatLng,
    ): MapPickerBounds =
        MapPickerBounds.safe(
            west = if (handle.movesWest) point.longitude else west,
            south = if (handle.movesSouth) point.latitude else south,
            east = if (handle.movesEast) point.longitude else east,
            north = if (handle.movesNorth) point.latitude else north,
        )

    private fun handleAt(
        x: Float,
        y: Float,
    ): BboxHandle? {
        val rect = selectionRect()
        val points = handlesForRect(rect)
        val handles = visibleHandles()
        val threshold = dpFloat(34)
        return handles
            .zip(points)
            .minByOrNull { (_, point) -> hypot((x - point.x).toDouble(), (y - point.y).toDouble()) }
            ?.takeIf { (_, point) -> hypot((x - point.x).toDouble(), (y - point.y).toDouble()) <= threshold }
            ?.first
    }

    private fun moveHandleHitAt(
        x: Float,
        y: Float,
    ): Boolean {
        val rect = selectionRect()
        val center = PointF(rect.centerX(), rect.centerY())
        return hypot((x - center.x).toDouble(), (y - center.y).toDouble()) <= dpFloat(34)
    }

    private fun movedBeyondSlop(
        x: Float,
        y: Float,
    ): Boolean = hypot((x - downX).toDouble(), (y - downY).toDouble()) > touchSlop

    private fun cancelMoveDrag() {
        removeCallbacks(moveDragRunnable)
        moveDragPending = false
        moveDragActive = false
        moveStartPoint = null
        moveStartBounds = null
        parent?.requestDisallowInterceptTouchEvent(false)
    }

    private fun handlesForRect(rect: RectF): List<PointF> =
        visibleHandles().map { handle ->
            PointF(
                when (handle) {
                    BboxHandle.NorthWest,
                    BboxHandle.SouthWest,
                    -> rect.left

                    BboxHandle.NorthEast,
                    BboxHandle.SouthEast,
                    BboxHandle.Scale,
                    -> rect.right
                },
                when (handle) {
                    BboxHandle.NorthWest,
                    BboxHandle.NorthEast,
                    -> rect.top

                    BboxHandle.SouthEast,
                    BboxHandle.SouthWest,
                    BboxHandle.Scale,
                    -> rect.bottom
                },
            )
        }

    private fun visibleHandles(): List<BboxHandle> =
        if (fineControlEnabled) {
            BBOX_VERTEX_HANDLES
        } else {
            listOf(BboxHandle.Scale)
        }

    private fun selectionRect(): RectF {
        val bounds = boundsProvider()
        val activeMap = mapProvider()
        if (activeMap != null) {
            val northWest = activeMap.projection.toScreenLocation(LatLng(bounds.north, bounds.west))
            val southEast = activeMap.projection.toScreenLocation(LatLng(bounds.south, bounds.east))
            return RectF(
                min(northWest.x, southEast.x),
                min(northWest.y, southEast.y),
                max(northWest.x, southEast.x),
                max(northWest.y, southEast.y),
            )
        }
        return RectF(width * 0.22f, height * 0.26f, width * 0.78f, height * 0.74f)
    }

    private fun drawOutsideShade(
        canvas: Canvas,
        rect: RectF,
    ) {
        canvas.drawRect(0f, 0f, width.toFloat(), rect.top, shadePaint)
        canvas.drawRect(0f, rect.bottom, width.toFloat(), height.toFloat(), shadePaint)
        canvas.drawRect(0f, rect.top, rect.left, rect.bottom, shadePaint)
        canvas.drawRect(rect.right, rect.top, width.toFloat(), rect.bottom, shadePaint)
    }

    private fun drawHandle(
        canvas: Canvas,
        point: PointF,
        radius: Float,
    ) {
        canvas.drawCircle(point.x, point.y, radius, handleFillPaint)
        canvas.drawCircle(point.x, point.y, radius, handleStrokePaint)
    }

    private fun drawMoveHandle(
        canvas: Canvas,
        point: PointF,
    ) {
        val radius = dpFloat(13)
        canvas.drawCircle(point.x, point.y, radius, moveHandleFillPaint)
        canvas.drawCircle(point.x, point.y, radius, strokePaint)
        moveHandleIcon?.let { icon ->
            val halfSize = dpFloat(9).toInt()
            icon.setBounds(
                (point.x - halfSize).toInt(),
                (point.y - halfSize).toInt(),
                (point.x + halfSize).toInt(),
                (point.y + halfSize).toInt(),
            )
            icon.draw(canvas)
        }
    }

    private fun dpFloat(value: Int): Float = value * resources.displayMetrics.density
}

private enum class BboxHandle(
    val movesWest: Boolean = false,
    val movesSouth: Boolean = false,
    val movesEast: Boolean = false,
    val movesNorth: Boolean = false,
) {
    Scale,
    NorthWest(movesWest = true, movesNorth = true),
    NorthEast(movesEast = true, movesNorth = true),
    SouthEast(movesEast = true, movesSouth = true),
    SouthWest(movesWest = true, movesSouth = true),
}

private val BBOX_VERTEX_HANDLES =
    listOf(
        BboxHandle.NorthWest,
        BboxHandle.NorthEast,
        BboxHandle.SouthEast,
        BboxHandle.SouthWest,
    )
