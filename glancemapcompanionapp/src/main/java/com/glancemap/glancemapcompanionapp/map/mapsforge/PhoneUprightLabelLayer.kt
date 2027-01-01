package com.glancemap.glancemapcompanionapp.map.mapsforge

import org.mapsforge.core.graphics.Canvas
import org.mapsforge.core.graphics.GraphicFactory
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Rotation
import org.mapsforge.map.layer.labels.LabelLayer
import org.mapsforge.map.layer.labels.LabelStore
import kotlin.math.IEEErem
import kotlin.math.abs

/**
 * Mapsforge's label layer, without choosing the names again for every small turn. Which names fit is worked out by
 * comparing them with each other on the drawing thread, and Mapsforge repeats that whenever the bearing changes at
 * all, so at almost every compass update. Here the choice is kept until the map has turned by more than
 * [MAX_REUSED_TURN_DEGREES]; each name is still drawn upright for the bearing of its frame. New tiles, moving to
 * other tiles and zooming choose again as before.
 */
internal class PhoneUprightLabelLayer(
    graphicFactory: GraphicFactory,
    labelStore: LabelStore,
) : LabelLayer(graphicFactory, labelStore) {
    private var chosenAtDegrees: Float? = null

    override fun draw(
        boundingBox: BoundingBox,
        zoomLevel: Byte,
        canvas: Canvas,
        topLeftPoint: Point,
        rotation: Rotation,
    ) {
        val previous = elementsToDraw
        if (phoneLabelChoiceFits(chosenAtDegrees, rotation.degrees)) {
            // The parent chooses again only for a rotation other than the one it remembers.
            this.rotation = rotation
        }
        super.draw(boundingBox, zoomLevel, canvas, topLeftPoint, rotation)
        if (elementsToDraw !== previous) chosenAtDegrees = rotation.degrees
    }
}

/** Whether names chosen at [chosenAtDegrees] can still be used at [degrees], also across north. */
internal fun phoneLabelChoiceFits(
    chosenAtDegrees: Float?,
    degrees: Float,
): Boolean =
    chosenAtDegrees != null &&
        abs((degrees - chosenAtDegrees).IEEErem(360f)) <= MAX_REUSED_TURN_DEGREES

/** Small enough that names chosen before the turn barely touch after it. */
private const val MAX_REUSED_TURN_DEGREES = 5f
