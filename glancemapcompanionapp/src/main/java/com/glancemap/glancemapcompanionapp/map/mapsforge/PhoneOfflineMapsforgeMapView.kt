package com.glancemap.glancemapcompanionapp.map.mapsforge

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import androidx.core.graphics.withMatrix
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapSideInsets
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapVisibleArea
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.MapPosition
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Rotation
import org.mapsforge.core.util.Parameters
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.android.view.MapView
import org.mapsforge.map.model.common.Observer
import org.mapsforge.map.util.MapPositionUtil
import org.mapsforge.map.view.FrameBuffer
import java.util.concurrent.atomic.AtomicBoolean

private data class PhoneMapsforgeMarkerFrame(
    val zoomLevel: Byte,
    val bounds: BoundingBox,
    val topLeft: Point,
    val rotation: Rotation,
    val matrixValues: FloatArray,
)

/** Captures Android traversal separately from Mapsforge base-layer drawing. */
internal class PhoneOfflineMapsforgeMapView(
    context: Context,
    transparentBackground: Boolean,
    private val onAndroidDrawObserved: () -> Unit,
) : MapView(context) {
    private val androidDrawObserved = AtomicBoolean(false)
    private val displayFrameObserver = Observer { updateDisplayFrameTransform() }
    private val markerMatrix = Matrix()

    /** Read by Mapsforge's layer thread, which MapView starts before this class is built. */
    @Volatile
    private var alphaFrameBuffer: PhoneMapsforgeAlphaFrameBuffer? =
        if (transparentBackground) PhoneMapsforgeAlphaFrameBuffer(this) else null

    override fun getFrameBuffer(): FrameBuffer = alphaFrameBuffer?.frameBuffer ?: super.getFrameBuffer()

    @Volatile private var displayFrame: PhoneMapsforgeMarkerFrame? = null

    var locationMarker: PhoneOfflineLocationMarker? = null
        set(value) {
            field = value
            postInvalidateOnAnimation()
        }

    /** Bottom part of this full-height view covered by the docked tool panel (see [PhoneMapVisibleArea]). */
    var visibleBottomInsetPx = 0

    /** Side of this window-wide view covered by a half-screen tool panel (see [PhoneMapVisibleArea]). */
    var visibleSideInsets = PhoneMapSideInsets.NONE

    /** Constant-size markers (tap pin, hike markers), drawn on the displayed frame like the location marker. */
    private val screenMarkers = mutableListOf<PhoneOfflineScreenMarker>()

    fun addScreenMarker(marker: PhoneOfflineScreenMarker) {
        if (marker !in screenMarkers) screenMarkers += marker
        postInvalidateOnAnimation()
    }

    fun removeScreenMarker(marker: PhoneOfflineScreenMarker) {
        screenMarkers -= marker
        postInvalidateOnAnimation()
    }

    init {
        Parameters.FRACTIONAL_ZOOM = true
        // Read when a tile layer starts its workers, so it is set before any layer is added.
        Parameters.NUMBER_OF_THREADS = phoneMapsforgeRenderThreads(Runtime.getRuntime().availableProcessors())
        // Set before the first layout and before observers, so the first frame buffer uses it.
        model.frameBufferModel.overdrawFactor = PHONE_MAPSFORGE_OVERDRAW_FACTOR
        if (transparentBackground) {
            model.displayModel.setBackgroundColor(Color.TRANSPARENT)
            setBackgroundColor(Color.TRANSPARENT)
        }
        // Run after Mapsforge's controllers, including when it swaps in an older layer frame.
        model.mapViewPosition.addObserver(displayFrameObserver)
        model.frameBufferModel.addObserver(displayFrameObserver)
        model.mapViewDimension.addObserver(displayFrameObserver)
        model.displayModel.addObserver(displayFrameObserver)
    }

    private fun updateDisplayFrameTransform() {
        if (!Parameters.ROTATION_MATRIX) return
        // Preserve the watch and Mapsforge FrameBufferController's lock order.
        synchronized(model.mapViewPosition) {
            synchronized(frameBuffer) {
                val bufferPosition = model.frameBufferModel.mapPosition
                val viewDimension = model.mapViewDimension.dimension
                if (bufferPosition != null && viewDimension != null && frameBuffer.dimension != null) {
                    val position = model.mapViewPosition
                    val camera =
                        PhoneMapsforgeDisplayFrameCamera(
                            position.mapPosition,
                            viewDimension,
                            if (model.frameBufferModel.isScaleEnabled) {
                                position.scaleFactor
                            } else {
                                Math.pow(2.0, bufferPosition.zoomLevel.toDouble())
                            },
                            position.pivot,
                            Point(position.mapViewCenterX.toDouble(), position.mapViewCenterY.toDouble()),
                        )
                    val transform =
                        PhoneMapsforgeDisplayFrameTransform(bufferPosition, camera, model.displayModel.tileSize)
                    transform.applyTo(frameBuffer)
                    val dimension = frameBuffer.dimension
                    val tileSize = model.displayModel.tileSize
                    val projection =
                        MapPosition(bufferPosition.latLong, bufferPosition.zoomLevel.toDouble(), Rotation.NULL_ROTATION)
                    displayFrame =
                        PhoneMapsforgeMarkerFrame(
                            bufferPosition.zoomLevel,
                            MapPositionUtil.getBoundingBox(
                                projection,
                                Rotation.NULL_ROTATION,
                                tileSize,
                                dimension,
                                0.5f,
                                0.5f,
                            ),
                            MapPositionUtil.getTopLeftPoint(projection, dimension, tileSize),
                            transform.rotation,
                            transform.matrixValues(dimension),
                        )
                }
            }
        }
    }

    val hasAndroidDrawObserved: Boolean
        get() = androidDrawObserved.get()

    override fun onDraw(canvas: Canvas) {
        if (androidDrawObserved.compareAndSet(false, true)) post(onAndroidDrawObserved)
        val alphaBuffer = alphaFrameBuffer
        if (alphaBuffer == null) {
            super.onDraw(canvas)
        } else {
            // super.onDraw would allocate and draw Mapsforge's own buffer, which has no alpha channel.
            alphaBuffer.draw(canvas, mapRotation)
        }
        // Match the image actually displayed, including a buffer swap while drawing it.
        val frame = displayFrame.takeIf { Parameters.ROTATION_MATRIX } ?: return
        val marker = locationMarker
        val markers = screenMarkers.toList()
        if (marker == null && markers.isEmpty()) return
        markerMatrix.setValues(frame.matrixValues)
        canvas.withMatrix(markerMatrix) {
            val graphics = AndroidGraphicFactory.createGraphicContext(canvas)
            try {
                markers.forEach { screenMarker ->
                    screenMarker.drawDisplayFrame(
                        frame.bounds,
                        frame.zoomLevel,
                        graphics,
                        frame.topLeft,
                        frame.rotation,
                    )
                }
                marker?.drawDisplayFrame(frame.bounds, frame.zoomLevel, graphics, frame.topLeft, frame.rotation)
            } finally {
                graphics.destroy()
            }
        }
    }

    override fun destroy() {
        locationMarker = null
        screenMarkers.clear()
        displayFrame = null
        model.mapViewPosition.removeObserver(displayFrameObserver)
        model.frameBufferModel.removeObserver(displayFrameObserver)
        model.mapViewDimension.removeObserver(displayFrameObserver)
        model.displayModel.removeObserver(displayFrameObserver)
        super.destroy()
        alphaFrameBuffer?.destroy()
    }
}

/**
 * Tile render workers per offline layer. Mapsforge renders on one thread by default; a December 2026 capture on a
 * Galaxy S8 Active (8 cores) filled a screen at 2–8 tiles per second after big zoom changes. Two workers on phones
 * with at least four cores; a compared map has its own two.
 */
internal fun phoneMapsforgeRenderThreads(cores: Int): Int = if (cores >= PHONE_MAPSFORGE_TWO_THREAD_CORES) 2 else 1

private const val PHONE_MAPSFORGE_TWO_THREAD_CORES = 4
