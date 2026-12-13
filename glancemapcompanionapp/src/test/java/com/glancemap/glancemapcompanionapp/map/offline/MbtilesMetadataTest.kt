package com.glancemap.glancemapcompanionapp.map.offline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MbtilesMetadataTest {
    @Test
    fun recognizesSupportedTileFormats() {
        assertEquals(MbtilesFormat.RASTER, mbtilesFormat("PNG"))
        assertEquals(MbtilesFormat.RASTER, mbtilesFormat("jpg"))
        assertEquals(MbtilesFormat.RASTER, mbtilesFormat("webp"))
        assertEquals(MbtilesFormat.VECTOR, mbtilesFormat("pbf"))
        assertNull(mbtilesFormat("terrain-rgb"))
        assertNull(mbtilesFormat(null))
    }

    @Test
    fun rejectsInvalidNativeSourceMetadata() {
        assertNull(mbtilesMetadata(mapOf("format" to "png", "minzoom" to "NaN")))
        assertNull(mbtilesMetadata(mapOf("format" to "pbf", "minzoom" to "10", "maxzoom" to "4")))
        assertNull(mbtilesMetadata(mapOf("format" to "png", "bounds" to "0,0,Infinity,20")))
        assertNull(mbtilesMetadata(mapOf("format" to "png", "scale" to "0")))
        assertEquals(
            MbtilesMetadata(MbtilesFormat.VECTOR, "© Map maker", bounds = MbtilesBounds(-5.0, -10.0, 5.0, 10.0)),
            mbtilesMetadata(mapOf("format" to "pbf", "bounds" to "-5,-10,5,10", "attribution" to "© Map maker")),
        )
    }

    @Test
    fun vectorStyleCenterMustBeAValidCoordinate() {
        assertEquals(MbtilesBounds(7.0, 46.0, 7.0, 46.0), mbtilesStyleCenter("""{"center":[7,46]}"""))
        assertNull(mbtilesStyleCenter("""{"center":[181,46]}"""))
        assertNull(mbtilesStyleCenter("{}"))
    }
}
