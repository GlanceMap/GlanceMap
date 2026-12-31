package com.glancemap.glancemapcompanionapp.map.maplibre

import com.glancemap.glancemapcompanionapp.map.render.PhoneMapRendererCatalog
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneNameLayersTest {
    private val layers = phoneNameLayers(language = "fr", metric = true)

    private fun layer(id: String) = layers.single { it.id == id }

    @Test
    fun everyLayerHasValidExpressionsAndItsOwnId() {
        assertEquals(layers.size, layers.map { it.layerId }.toSet().size)
        layers.forEach { layer ->
            assertTrue(layer.layerId.startsWith(PHONE_NAMES_LAYER_PREFIX))
            assertEquals("all", JsonParser.parseString(layer.filter).asJsonArray[0].asString)
            assertTrue(JsonParser.parseString(layer.text).isJsonArray)
        }
    }

    @Test
    fun namesPreferTheAppsLanguageThenTheLocalName() {
        assertEquals("""["coalesce",["get","name:fr"],["get","name:latin"],["get","name"]]""", layer("villages").text)
    }

    @Test
    fun onlyPeaksAndPassesCarryAHeightInTheAppsUnits() {
        assertEquals(listOf("peaks", "passes"), layers.filter { it.text.contains("\"ele\"") }.map { it.id })
        assertTrue(layer("peaks").text.contains("\" m\""))

        val feet = phoneNameLayers(language = "en", metric = false).single { it.id == "peaks" }.text
        assertTrue(feet.contains("\"ele_ft\"") && feet.contains("\" ft\""))
        assertFalse(feet.contains("\"ele\""))
    }

    @Test
    fun aLayerTakesTheNamedFeaturesOfItsKind() {
        assertEquals(
            """["all",["has","name"],["match",["get","class"],["peak","volcano"],true,false]]""",
            layer("peaks").filter,
        )
        assertEquals(
            """["all",["has","name"],["match",["geometry-type"],["Point","MultiPoint"],true,false]]""",
            layer("lakes").filter,
        )
        assertEquals(
            """["all",["has","name"],["match",["geometry-type"],["LineString","MultiLineString"],true,false]]""",
            layer("rivers").filter,
        )
    }

    /** The 3D view reads the names without MapLibre, so both ways have to give the same text. */
    @Test
    fun theTextReadIn3dFollowsTheExpression() {
        val peak = layer("peaks")
        assertEquals(
            """["concat",["coalesce",["get","name:fr"],["get","name:latin"],["get","name"]],""" +
                """["case",["has","ele"],["concat","\n",["to-string",["round",["get","ele"]]]," m"],""]]""",
            peak.text,
        )
        val named = mapOf("name" to "Σπιτζ", "name:latin" to "Spitz", "ele" to 2758L, "ele_ft" to 9048L)
        assertEquals("Spitz\n2758 m", peak.label.of(named))
        assertEquals("Pointe\n2758 m", peak.label.of(named + ("name:fr" to "Pointe")))
        assertEquals("Spitz", peak.label.of(named - "ele"))
        assertEquals("Spitz", layer("towns").label.of(named))
        val feet = phoneNameLayers(language = "en", metric = false).single { it.id == "peaks" }
        assertEquals("Spitz\n9048 ft", feet.label.of(named))
        assertEquals(null, peak.label.of(mapOf("name:de" to "Spitze")))
    }

    @Test
    fun textGrowsOverTheFirstFiveZooms() {
        val towns = layer("towns")
        assertEquals(listOf(12.0, 12.0, 13.5, 15.0, 15.0), listOf(2.0, 4.0, 6.5, 9.0, 17.0).map(towns::sizeAt))
        assertEquals(towns.fullSize.toDouble(), towns.sizeAt(towns.fullSizeZoom.toDouble()), 0.0)
    }

    @Test
    fun peaksComeBeforeVillagesAndAfterTowns() {
        val order = layers.map { it.id }
        assertTrue(order.indexOf("towns") < order.indexOf("peaks"))
        assertTrue(order.indexOf("peaks") < order.indexOf("villages"))
    }

    @Test
    fun imageMapStylesNameTheFontsForTheNames() {
        val style = PhoneMapRendererCatalog.mainOnlineRasterProvider.mapLibreRasterStyleJson()
        val glyphs = JsonParser.parseString(style).asJsonObject["glyphs"].asString
        assertEquals("https://tiles.openfreemap.org/fonts/{fontstack}/{range}.pbf", glyphs)
    }
}
