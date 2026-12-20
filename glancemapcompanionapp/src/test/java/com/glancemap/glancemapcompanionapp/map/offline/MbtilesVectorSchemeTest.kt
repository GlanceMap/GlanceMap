package com.glancemap.glancemapcompanionapp.map.offline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MbtilesVectorSchemeTest {
    @Test
    fun readsTheLayerIdsOfTheMetadata() {
        val json =
            """{"vector_layers":[{"id":"water","fields":{}},{"id":"place"},{"id":"water"},{"id":""},{"id":7},{}]}"""
        assertEquals(listOf("water", "place"), mbtilesVectorLayers(json))
    }

    @Test
    fun aFileWithoutLayersCannotBeDrawn() {
        listOf(null, "", "not json", "[]", """{"vector_layers":[]}""", """{"vector_layers":"water"}""").forEach {
            assertNull(it, mbtilesVectorLayers(it))
        }
    }

    @Test
    fun tilemakerOpenMapTilesExtractUsesTheOutdoorStyle() {
        val andorra =
            listOf(
                "place",
                "boundary",
                "poi",
                "housenumber",
                "waterway",
                "transportation",
                "transportation_name",
                "building",
                "water",
                "water_name",
                "aeroway",
                "aerodrome_label",
                "park",
                "landuse",
                "landcover",
                "mountain_peak",
            )
        assertEquals(MbtilesVectorScheme.OPEN_MAP_TILES, mbtilesVectorScheme(andorra))
        assertEquals(
            MbtilesVectorScheme.OPEN_MAP_TILES,
            mbtilesVectorScheme(listOf("water", "transportation", "place", "landuse")),
        )
    }

    @Test
    fun otherSchemesUseThePlainStyle() {
        val shortbread = listOf("water_polygons", "streets", "land", "place_labels", "boundaries")
        assertEquals(MbtilesVectorScheme.OTHER, mbtilesVectorScheme(shortbread))
        assertEquals(MbtilesVectorScheme.OTHER, mbtilesVectorScheme(listOf("water", "transportation", "place")))
        assertEquals(MbtilesVectorScheme.OTHER, mbtilesVectorScheme(emptyList()))
    }
}
