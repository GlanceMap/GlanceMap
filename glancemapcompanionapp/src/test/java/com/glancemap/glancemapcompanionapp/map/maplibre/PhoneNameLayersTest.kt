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
