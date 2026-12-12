package com.glancemap.glancemapcompanionapp.map.mapsforge

import org.mapsforge.core.graphics.Bitmap
import org.mapsforge.core.graphics.GraphicFactory
import org.mapsforge.core.model.Rotation
import org.mapsforge.map.android.graphics.AndroidBitmap
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.android.view.MapView
import org.mapsforge.map.controller.FrameBufferController
import org.mapsforge.map.view.FrameBuffer
import org.mapsforge.map.view.FrameBufferHA3
import android.graphics.Bitmap as PlatformBitmap
import android.graphics.Canvas as PlatformCanvas

/**
 * Frame buffer with an alpha channel for the comparison map.
 *
 * Mapsforge only offers a process-wide 32-bit switch, which also doubles every tile of both maps
 * and mixes two formats in its shared bitmap pools: a 16-bit tile cannot be reused to decode a
 * 32-bit one, so Mapsforge drops that stored tile and renders it again. Tiles are opaque and stay
 * 16-bit; only this buffer needs alpha.
 */
internal class PhoneMapsforgeAlphaFrameBuffer(
    mapView: MapView,
) {
    val frameBuffer: FrameBuffer =
        FrameBufferHA3(
            mapView.model.frameBufferModel,
            mapView.model.displayModel,
            PhoneMapsforgeAlphaBitmapFactory(AndroidGraphicFactory.INSTANCE),
        )
    private val controller = FrameBufferController.create(frameBuffer, mapView.model)

    fun draw(
        canvas: PlatformCanvas,
        rotation: Rotation,
    ) {
        val graphics = AndroidGraphicFactory.createGraphicContext(canvas)
        try {
            frameBuffer.draw(graphics, rotation)
        } finally {
            graphics.destroy()
        }
    }

    fun destroy() {
        controller.destroy()
        frameBuffer.destroy()
    }
}

/** Bypasses Mapsforge's bitmap pool, which matches on size only and can return a 16-bit bitmap. */
internal class PhoneMapsforgeAlphaBitmapFactory(
    private val factory: GraphicFactory,
) : GraphicFactory by factory {
    override fun createBitmap(
        width: Int,
        height: Int,
        isTransparent: Boolean,
    ): Bitmap = AndroidBitmap(PlatformBitmap.createBitmap(width, height, PlatformBitmap.Config.ARGB_8888))
}
