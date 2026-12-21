package com.glancemap.glancemapcompanionapp.map.layers

import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMbtilesKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneLayerShortcutReasonTest {
    @Test
    fun only3dOnVectorMbtilesIsGreyedWithItsReason() {
        assertEquals(
            R.string.map_layer_terrain_unavailable_vector_mbtiles,
            terrain3dUnavailableReason(PhoneMbtilesKind.VECTOR),
        )
        assertNull(terrain3dUnavailableReason(PhoneMbtilesKind.RASTER))
        // Mapsforge, online and No map bases, and an MBTiles file not read yet.
        assertNull(terrain3dUnavailableReason(null))
    }
}
