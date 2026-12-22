package com.glancemap.glancemapcompanionapp.map.mapsforge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mapsforge.core.graphics.Canvas
import org.mapsforge.core.graphics.Display
import org.mapsforge.core.graphics.GraphicFactory
import org.mapsforge.core.graphics.Matrix
import org.mapsforge.core.mapelements.MapElementContainer
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Rectangle
import org.mapsforge.core.model.Rotation
import org.mapsforge.core.model.Tile
import org.mapsforge.map.layer.labels.LabelStore
import org.mapsforge.map.model.DisplayModel
import java.lang.reflect.Proxy

class PhoneUprightLabelLayerTest {
    private val name = FakeName()
    private val store = FakeStore(name)
    private val layer =
        PhoneUprightLabelLayer(fake<GraphicFactory>(), store).apply { displayModel = DisplayModel() }

    @Test
    fun smallTurnsKeepTheChosenNamesButDrawThemForTheNewBearing() {
        listOf(0f, 1f, 3f, 5f, -4f).forEach(::draw)

        assertEquals(1, store.choices)
        assertEquals(listOf(0f, 1f, 3f, 5f, -4f), name.drawnAt)
    }

    @Test
    fun aSlowTurnStillChoosesAgainEveryFewDegrees() {
        (0..12).forEach { draw(it.toFloat()) }

        // At 0, 6 and 12 degrees: small steps add up from the last choice, not from the last frame.
        assertEquals(3, store.choices)
    }

    @Test
    fun newNamesAndOtherTilesChooseAgainWithoutATurn() {
        draw(0f)
        store.changes++
        draw(0f)
        assertEquals(2, store.choices)
        draw(0f, BoundingBox(10.0, 10.0, 10.1, 10.1))
        assertEquals(3, store.choices)
    }

    @Test
    fun turnsAreMeasuredAcrossNorth() {
        assertTrue(phoneLabelChoiceFits(358f, 2f))
        assertTrue(phoneLabelChoiceFits(-2f, 358f))
        assertFalse(phoneLabelChoiceFits(358f, 4f))
        assertFalse(phoneLabelChoiceFits(0f, 180f))
        assertFalse(phoneLabelChoiceFits(null, 0f))
    }

    private fun draw(
        degrees: Float,
        box: BoundingBox = BoundingBox(46.0, 7.0, 46.1, 7.1),
    ) = layer.draw(box, 12, fake<Canvas>(), Point(0.0, 0.0), Rotation(degrees, 100f, 100f))

    private class FakeStore(
        private val name: MapElementContainer,
    ) : LabelStore {
        var choices = 0
        var changes = 0

        override fun clear() = Unit

        override fun getVersion() = changes

        override fun getVisibleItems(
            upperLeft: Tile,
            lowerRight: Tile,
        ): List<MapElementContainer> {
            choices++
            return mutableListOf(name)
        }
    }

    private class FakeName : MapElementContainer(Point(0.0, 0.0), Display.ALWAYS, 0) {
        val drawnAt = mutableListOf<Float>()

        override fun getBoundary() = Rectangle(0.0, 0.0, 1.0, 1.0)

        override fun draw(
            canvas: Canvas,
            origin: Point,
            matrix: Matrix?,
            rotation: Rotation,
        ) {
            drawnAt += rotation.degrees
        }
    }

    private inline fun <reified T> fake(): T {
        val type = T::class.java
        return Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, _, _ -> null } as T
    }
}
