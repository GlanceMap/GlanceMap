package com.glancemap.glancemapcompanionapp.map.terrain

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** A block of ground with a ridge on top, unlike the flat mountains used for elevation and slope. */
internal val phoneTerrain3dIcon: ImageVector by lazy {
    ImageVector
        .Builder(
            name = "PhoneTerrain3d",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).outline {
            moveTo(3f, 12f)
            lineTo(8f, 6f)
            lineTo(11f, 9f)
            lineTo(15f, 3f)
            lineTo(21f, 12f)
        }.outline {
            moveTo(3f, 12f)
            lineTo(12f, 16f)
            lineTo(21f, 12f)
            verticalLineTo(17f)
            lineTo(12f, 21f)
            lineTo(3f, 17f)
            close()
        }.outline {
            moveTo(12f, 16f)
            verticalLineTo(21f)
        }.build()
}

private fun ImageVector.Builder.outline(pathBuilder: PathBuilder.() -> Unit): ImageVector.Builder =
    path(
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.8f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
        pathBuilder = pathBuilder,
    )
