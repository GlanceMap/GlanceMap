package com.glancemap.glancemapcompanionapp.map

import android.content.res.Resources
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapMeasurementPalette
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarkerKind
import com.glancemap.glancemapcompanionapp.map.poi.createPhoneMapPointSelectionMarkerBitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.ceil
import kotlin.math.roundToInt

@RunWith(AndroidJUnit4::class)
class PhoneMapMeasurementMarkerAppearanceTest {
    @Test
    fun draggingAddsAHaloWithoutMovingTheDarkThemeAnchor() {
        val kind = PhoneMapPointSelectionMarkerKind.MEASUREMENT_SECOND
        val bitmap =
            createPhoneMapPointSelectionMarkerBitmap(
                kind,
                measurementPalette = PhoneMapMeasurementPalette.DARK,
                isDraggedMeasurementEndpoint = true,
            )
        try {
            val x = bitmap.width / 2
            val y = bitmap.height / 2
            val density = Resources.getSystem().displayMetrics.density
            val insideRing = (4.5f * density).roundToInt()
            val haloOffset = ceil(12f * density).toInt()
            assertEquals(Color.rgb(143, 216, 179), bitmap.getPixel(x, y))
            assertEquals(Color.TRANSPARENT, bitmap.getPixel(x, y + insideRing))
            assertTrue(Color.alpha(bitmap.getPixel(x + haloOffset, y)) in 1..254)
        } finally {
            bitmap.recycle()
        }
    }

    @Test
    fun endpointsHaveHollowRingsWithClearAnchorsAndLabels() {
        val density = Resources.getSystem().displayMetrics.density
        val insideRing = (4.5f * density).roundToInt()
        val onRing = (7.5f * density).roundToInt()
        val beyondRing = ceil(11f * density).toInt()
        val insideLabel = ceil(16f * density).toInt()
        val trailGreen = Color.rgb(45, 106, 79)
        listOf(PhoneMapPointSelectionMarkerKind.MEASUREMENT_FIRST, PhoneMapPointSelectionMarkerKind.MEASUREMENT_SECOND)
            .forEach { kind ->
                val bitmap = createPhoneMapPointSelectionMarkerBitmap(kind)
                try {
                    val x = bitmap.width / 2
                    val y = bitmap.height / 2
                    assertEquals(trailGreen, bitmap.getPixel(x, y))
                    assertEquals(Color.TRANSPARENT, bitmap.getPixel(x, y + insideRing))
                    assertTrue(Color.alpha(bitmap.getPixel(x, y + onRing)) > 0)
                    assertEquals(Color.TRANSPARENT, bitmap.getPixel(x + beyondRing, y))
                    assertEquals(Color.TRANSPARENT, bitmap.getPixel(x, y + beyondRing))
                    assertTrue(Color.alpha(bitmap.getPixel(x, y - insideLabel)) > 0)
                } finally {
                    bitmap.recycle()
                }
            }
    }
}
