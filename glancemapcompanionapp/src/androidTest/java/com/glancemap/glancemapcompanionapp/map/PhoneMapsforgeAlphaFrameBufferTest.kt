package com.glancemap.glancemapcompanionapp.map

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneMapsforgeAlphaBitmapFactory
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapsforgeMapView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.mapsforge.core.util.Parameters
import org.mapsforge.map.android.graphics.AndroidGraphicFactory

@RunWith(AndroidJUnit4::class)
class PhoneMapsforgeAlphaFrameBufferTest {
    @Test
    fun alphaBitmapsNeverReuseAPooledSixteenBitBitmapOfTheSameSize() {
        AndroidGraphicFactory.createInstance(InstrumentationRegistry.getInstrumentation().targetContext)
        val factory = AndroidGraphicFactory.INSTANCE
        // Releasing it puts a 16-bit bitmap of this size in Mapsforge's reuse pool.
        factory.createBitmap(POOLED_SIZE, POOLED_SIZE, false).decrementRefCount()

        val bitmap = PhoneMapsforgeAlphaBitmapFactory(factory).createBitmap(POOLED_SIZE, POOLED_SIZE, false)

        assertEquals(Bitmap.Config.ARGB_8888, AndroidGraphicFactory.getBitmap(bitmap).config)
    }

    @Test
    fun aComparisonViewLeavesTheProcessWideTileFormatUnchanged() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val context = instrumentation.targetContext
            AndroidGraphicFactory.createInstance(context.applicationContext)
            val comparison = PhoneOfflineMapsforgeMapView(context, transparentBackground = true) {}
            try {
                assertFalse(Parameters.ANDROID_32BIT_COLOR)
                assertEquals(Bitmap.Config.RGB_565, AndroidGraphicFactory.INSTANCE.nonTransparentBitmapConfig)
            } finally {
                comparison.destroyAll()
            }
        }
    }

    private companion object {
        const val POOLED_SIZE = 37
    }
}
