package com.glancemap.glancemapcompanionapp.map.poi

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.ui.graphics.toArgb
import com.glancemap.glancemapcompanionapp.discovery.TrailSign
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapDistanceMeasurement
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapMeasurementPalette
import com.glancemap.glancemapcompanionapp.map.measure.createPhoneMapMeasurementMarkerBitmap
import com.glancemap.glancemapcompanionapp.map.overlays.createPhoneMapCheckpointBadgeBitmap
import com.glancemap.glancemapcompanionapp.map.overlays.createPhoneMapCircleMarkerBitmap
import com.glancemap.glancemapcompanionapp.map.overlays.createPhoneMapDotBitmap
import com.glancemap.glancemapcompanionapp.map.overlays.createPhoneMapNightMoonBitmap
import com.glancemap.glancemapcompanionapp.map.overlays.createPhoneMapProfileCursorBitmap
import com.glancemap.glancemapcompanionapp.map.overlays.createPhoneMapSplitMarkerBitmap
import com.glancemap.glancemapcompanionapp.map.overlays.createPhoneMapTrailSignBitmap
import com.glancemap.glancemapcompanionapp.map.routetools.PhoneRouteCreationMode
import com.glancemap.glancemapcompanionapp.map.routetools.PhoneRouteModificationMode
import com.glancemap.glancemapcompanionapp.map.routetools.PhoneRouteToolsUiState
import com.glancemap.glancemapcompanionapp.ui.theme.TrailGreen40
import com.glancemap.trailcore.geo.GeoPoint

/** A temporary, renderer-neutral map marker used while the user is choosing a POI or route point. */
internal data class PhoneMapPointSelectionMarker(
    val kind: PhoneMapPointSelectionMarkerKind,
    val point: PhoneMapCoordinate,
    /** Text drawn on the marker where its kind shows one, such as a checkpoint's route number. */
    val label: String? = null,
    val isDraggedMeasurementEndpoint: Boolean = false,
    /** Replaces the kind's colour, such as a trip night drawn in its day's stage colour. */
    val colorArgb: Int? = null,
    /** The painted sign a [PhoneMapPointSelectionMarkerKind.TRAIL_SIGN] shows; null for a trail without one. */
    val trailSign: TrailSign? = null,
)

internal enum class PhoneMapPointSelectionMarkerKind(
    val label: String,
    val colorArgb: Int,
) {
    POI(label = "POI", colorArgb = 0xFF2563EB.toInt()),
    SEARCH(label = "•", colorArgb = 0xFF7C3AED.toInt()),
    HIKE_INSPECTION(label = "◆", colorArgb = 0xFF7C3AED.toInt()),
    CHECKPOINT(label = "⚑", colorArgb = 0xFF15803D.toInt()),

    /** A trip night stop: a crescent moon, as on the trip profile, and the number of the day it ends. */
    NIGHT(label = "", colorArgb = 0xFF15803D.toInt()),
    POINT_A(label = "A", colorArgb = TrailGreen40.toArgb()),
    POINT_B(label = "B", colorArgb = TrailGreen40.toArgb()),
    DESTINATION(label = "D", colorArgb = TrailGreen40.toArgb()),

    /** A multi-point route's first point, its in-between points, and its numbered last point. */
    ROUTE_START(label = "", colorArgb = TrailGreen40.toArgb()),
    WAYPOINT(label = "", colorArgb = TrailGreen40.toArgb()),
    ROUTE_END(label = "", colorArgb = TrailGreen40.toArgb()),
    MEASUREMENT_FIRST(label = "A", colorArgb = TrailGreen40.toArgb()),
    MEASUREMENT_SECOND(label = "B", colorArgb = TrailGreen40.toArgb()),

    /** The map feature a tap identified, drawn as a pin whose tip marks the spot. */
    SELECTED_PLACE(label = "", colorArgb = 0xFF2D6A4F.toInt()),

    /** A GPX track's first and last point, in the watch's green S and red E. */
    TRACK_START(label = "S", colorArgb = 0xFF4CAF50.toInt()),
    TRACK_END(label = "E", colorArgb = 0xFFF44336.toInt()),

    /** Where a loop both starts and finishes. */
    TRACK_LOOP(label = "S/E", colorArgb = 0xFF4CAF50.toInt()),

    /** A listed trail's start; the label counts the trails when several start there. */
    TRAIL_SIGN(label = "", colorArgb = 0xFFFFFFFF.toInt()),
}

internal enum class PhoneMapPointSelectionPhase {
    DESTINATION,
    POINT_A,
    POINT_B,
    CHAIN_POINT,
    RESHAPE_BEND,
}

internal data class PhoneMapPointSelectionProgress(
    val completed: Int,
    val total: Int?,
) {
    val currentStep: Int
        get() = completed + 1
}

@Suppress(
    "CyclomaticComplexMethod",
    "NestedBlockDepth",
) // The selection phase is a direct map of the route-tool state machine.
internal fun PhoneRouteToolsUiState.pointSelectionPhase(): PhoneMapPointSelectionPhase? =
    when (mode) {
        PhoneRouteCreationMode.CURRENT_TO_DESTINATION ->
            PhoneMapPointSelectionPhase.DESTINATION.takeIf { destination == null && !isRouting }

        PhoneRouteCreationMode.POINT_A_TO_B ->
            when {
                isRouting -> null
                pointA == null -> PhoneMapPointSelectionPhase.POINT_A
                pointB == null -> PhoneMapPointSelectionPhase.POINT_B
                else -> null
            }

        PhoneRouteCreationMode.MULTI_POINT_CHAIN ->
            PhoneMapPointSelectionPhase.CHAIN_POINT.takeIf {
                !isRouting && chainPoints.size < PHONE_ROUTE_TOOLS_MAX_CHAIN_POINTS
            }

        PhoneRouteCreationMode.EXTEND_ROUTE_TO_DESTINATION ->
            PhoneMapPointSelectionPhase.DESTINATION.takeIf {
                !isRouting && selectedRouteId != null && destination == null
            }

        PhoneRouteCreationMode.COORDINATES -> null

        PhoneRouteCreationMode.MODIFY_ROUTE ->
            if (isRouting || selectedRouteId == null) {
                null
            } else {
                when (modificationMode) {
                    PhoneRouteModificationMode.RESHAPE_ROUTE ->
                        when {
                            pointA == null -> PhoneMapPointSelectionPhase.POINT_A
                            destination == null -> PhoneMapPointSelectionPhase.RESHAPE_BEND
                            else -> null
                        }

                    PhoneRouteModificationMode.REPLACE_SECTION_A_TO_B,
                    PhoneRouteModificationMode.KEEP_ONLY_A_TO_B,
                    ->
                        when {
                            pointA == null -> PhoneMapPointSelectionPhase.POINT_A
                            pointB == null -> PhoneMapPointSelectionPhase.POINT_B
                            else -> null
                        }

                    PhoneRouteModificationMode.TRIM_START_TO_HERE ->
                        PhoneMapPointSelectionPhase.POINT_A.takeIf { pointA == null }

                    PhoneRouteModificationMode.TRIM_END_FROM_HERE ->
                        PhoneMapPointSelectionPhase.POINT_B.takeIf { pointB == null }

                    PhoneRouteModificationMode.REVERSE_GPX -> null
                }
            }

        null -> null
    }

internal fun PhoneRouteToolsUiState.pointSelectionProgress(): PhoneMapPointSelectionProgress? {
    val phase = pointSelectionPhase() ?: return null
    return when (phase) {
        PhoneMapPointSelectionPhase.DESTINATION ->
            PhoneMapPointSelectionProgress(completed = 0, total = 1)

        PhoneMapPointSelectionPhase.POINT_A ->
            PhoneMapPointSelectionProgress(
                completed = 0,
                total =
                    if (
                        mode == PhoneRouteCreationMode.MODIFY_ROUTE &&
                        (
                            modificationMode == PhoneRouteModificationMode.TRIM_START_TO_HERE ||
                                modificationMode == PhoneRouteModificationMode.TRIM_END_FROM_HERE
                        )
                    ) {
                        1
                    } else {
                        2
                    },
            )

        PhoneMapPointSelectionPhase.POINT_B ->
            PhoneMapPointSelectionProgress(
                completed =
                    if (
                        mode == PhoneRouteCreationMode.MODIFY_ROUTE &&
                        modificationMode == PhoneRouteModificationMode.TRIM_END_FROM_HERE
                    ) {
                        0
                    } else {
                        1
                    },
                total =
                    if (
                        mode == PhoneRouteCreationMode.MODIFY_ROUTE &&
                        modificationMode == PhoneRouteModificationMode.TRIM_END_FROM_HERE
                    ) {
                        1
                    } else {
                        2
                    },
            )

        PhoneMapPointSelectionPhase.CHAIN_POINT ->
            PhoneMapPointSelectionProgress(completed = chainPoints.size, total = null)

        PhoneMapPointSelectionPhase.RESHAPE_BEND ->
            PhoneMapPointSelectionProgress(completed = 1, total = 2)
    }
}

@Suppress("CyclomaticComplexMethod") // Keeps the existing branch order unchanged.
internal fun PhoneRouteToolsUiState.canUndoLastMapPoint(): Boolean =
    when (mode) {
        PhoneRouteCreationMode.CURRENT_TO_DESTINATION,
        PhoneRouteCreationMode.EXTEND_ROUTE_TO_DESTINATION,
        -> destination != null

        PhoneRouteCreationMode.POINT_A_TO_B -> pointB != null || pointA != null
        PhoneRouteCreationMode.MULTI_POINT_CHAIN -> chainPoints.isNotEmpty()
        PhoneRouteCreationMode.COORDINATES -> coordinateLatitude.isNotBlank() || coordinateLongitude.isNotBlank()
        PhoneRouteCreationMode.MODIFY_ROUTE ->
            when (modificationMode) {
                PhoneRouteModificationMode.RESHAPE_ROUTE -> destination != null || pointA != null
                PhoneRouteModificationMode.REPLACE_SECTION_A_TO_B,
                PhoneRouteModificationMode.KEEP_ONLY_A_TO_B,
                -> pointB != null || pointA != null

                PhoneRouteModificationMode.TRIM_START_TO_HERE -> pointA != null
                PhoneRouteModificationMode.TRIM_END_FROM_HERE -> pointB != null
                PhoneRouteModificationMode.REVERSE_GPX -> false
            }

        null -> false
    }

@Suppress("CyclomaticComplexMethod") // Keeps the existing branch order unchanged.
internal fun PhoneRouteToolsUiState.undoLastMapPoint(): PhoneRouteToolsUiState {
    if (!canUndoLastMapPoint()) return this
    return when (mode) {
        PhoneRouteCreationMode.CURRENT_TO_DESTINATION,
        PhoneRouteCreationMode.EXTEND_ROUTE_TO_DESTINATION,
        -> copy(origin = null, destination = null, message = null)

        PhoneRouteCreationMode.POINT_A_TO_B ->
            when {
                pointB != null -> copy(pointB = null, message = null)
                else -> copy(pointA = null, message = null)
            }

        PhoneRouteCreationMode.MULTI_POINT_CHAIN ->
            copy(chainPoints = chainPoints.dropLast(1), message = null)

        PhoneRouteCreationMode.COORDINATES ->
            copy(coordinateLatitude = "", coordinateLongitude = "", message = null)

        PhoneRouteCreationMode.MODIFY_ROUTE ->
            when (modificationMode) {
                PhoneRouteModificationMode.RESHAPE_ROUTE ->
                    when {
                        destination != null -> copy(destination = null, message = null)
                        else -> copy(pointA = null, message = null)
                    }

                PhoneRouteModificationMode.REPLACE_SECTION_A_TO_B,
                PhoneRouteModificationMode.KEEP_ONLY_A_TO_B,
                ->
                    when {
                        pointB != null -> copy(pointB = null, message = null)
                        else -> copy(pointA = null, message = null)
                    }

                PhoneRouteModificationMode.TRIM_START_TO_HERE -> copy(pointA = null, message = null)
                PhoneRouteModificationMode.TRIM_END_FROM_HERE -> copy(pointB = null, message = null)
                PhoneRouteModificationMode.REVERSE_GPX -> this
            }

        null -> this
    }
}

@Suppress(
    "CyclomaticComplexMethod",
    "LongMethod",
) // All active route markers are derived in one renderer-neutral pass.
internal fun phoneMapPointSelectionMarkers(
    poiPoint: PhoneMapCoordinate?,
    routeTools: PhoneRouteToolsUiState,
): List<PhoneMapPointSelectionMarker> =
    buildList {
        poiPoint?.let { point ->
            add(PhoneMapPointSelectionMarker(PhoneMapPointSelectionMarkerKind.POI, point))
        }
        when (routeTools.mode) {
            PhoneRouteCreationMode.CURRENT_TO_DESTINATION ->
                routeTools.destination?.let { point ->
                    add(
                        PhoneMapPointSelectionMarker(
                            PhoneMapPointSelectionMarkerKind.DESTINATION,
                            point.toCoordinate(),
                        ),
                    )
                }

            PhoneRouteCreationMode.POINT_A_TO_B,
            -> {
                routeTools.pointA?.let { point ->
                    add(
                        PhoneMapPointSelectionMarker(
                            PhoneMapPointSelectionMarkerKind.POINT_A,
                            point.toCoordinate(),
                        ),
                    )
                }
                routeTools.pointB?.let { point ->
                    add(
                        PhoneMapPointSelectionMarker(
                            PhoneMapPointSelectionMarkerKind.POINT_B,
                            point.toCoordinate(),
                        ),
                    )
                }
            }

            PhoneRouteCreationMode.MULTI_POINT_CHAIN ->
                addAll(phoneRouteChainMarkers(routeTools.chainPoints))

            PhoneRouteCreationMode.EXTEND_ROUTE_TO_DESTINATION ->
                routeTools.destination?.let { point ->
                    add(
                        PhoneMapPointSelectionMarker(
                            PhoneMapPointSelectionMarkerKind.DESTINATION,
                            point.toCoordinate(),
                        ),
                    )
                }

            PhoneRouteCreationMode.COORDINATES -> Unit

            PhoneRouteCreationMode.MODIFY_ROUTE -> {
                when (routeTools.modificationMode) {
                    PhoneRouteModificationMode.RESHAPE_ROUTE -> {
                        routeTools.pointA?.let { point ->
                            add(
                                PhoneMapPointSelectionMarker(
                                    PhoneMapPointSelectionMarkerKind.POINT_A,
                                    point.toCoordinate(),
                                ),
                            )
                        }
                        routeTools.destination?.let { point ->
                            add(
                                PhoneMapPointSelectionMarker(
                                    PhoneMapPointSelectionMarkerKind.DESTINATION,
                                    point.toCoordinate(),
                                ),
                            )
                        }
                    }

                    PhoneRouteModificationMode.REPLACE_SECTION_A_TO_B,
                    PhoneRouteModificationMode.KEEP_ONLY_A_TO_B,
                    -> {
                        routeTools.pointA?.let { point ->
                            add(
                                PhoneMapPointSelectionMarker(
                                    PhoneMapPointSelectionMarkerKind.POINT_A,
                                    point.toCoordinate(),
                                ),
                            )
                        }
                        routeTools.pointB?.let { point ->
                            add(
                                PhoneMapPointSelectionMarker(
                                    PhoneMapPointSelectionMarkerKind.POINT_B,
                                    point.toCoordinate(),
                                ),
                            )
                        }
                    }

                    PhoneRouteModificationMode.TRIM_START_TO_HERE ->
                        routeTools.pointA?.let { point ->
                            add(
                                PhoneMapPointSelectionMarker(
                                    PhoneMapPointSelectionMarkerKind.POINT_A,
                                    point.toCoordinate(),
                                ),
                            )
                        }

                    PhoneRouteModificationMode.TRIM_END_FROM_HERE ->
                        routeTools.pointB?.let { point ->
                            add(
                                PhoneMapPointSelectionMarker(
                                    PhoneMapPointSelectionMarkerKind.POINT_B,
                                    point.toCoordinate(),
                                ),
                            )
                        }

                    PhoneRouteModificationMode.REVERSE_GPX -> Unit
                }
            }

            null -> Unit
        }
    }

private fun phoneRouteChainMarkers(points: List<GeoPoint>): List<PhoneMapPointSelectionMarker> =
    points.mapIndexed { index, point ->
        val kind =
            when (index) {
                0 -> PhoneMapPointSelectionMarkerKind.ROUTE_START
                points.lastIndex -> PhoneMapPointSelectionMarkerKind.ROUTE_END
                else -> PhoneMapPointSelectionMarkerKind.WAYPOINT
            }
        PhoneMapPointSelectionMarker(
            kind = kind,
            point = point.toCoordinate(),
            label = (index + 1).toString().takeIf { kind == PhoneMapPointSelectionMarkerKind.ROUTE_END },
        )
    }

internal fun phoneMapDistanceMeasurementMarkers(
    measurement: PhoneMapDistanceMeasurement?,
    draggedEndpoint: Int? = null,
): List<PhoneMapPointSelectionMarker> =
    measurement
        ?.let { value ->
            listOf(
                PhoneMapPointSelectionMarker(
                    kind = PhoneMapPointSelectionMarkerKind.MEASUREMENT_FIRST,
                    point = value.first,
                    isDraggedMeasurementEndpoint = draggedEndpoint == 0,
                ),
                PhoneMapPointSelectionMarker(
                    kind = PhoneMapPointSelectionMarkerKind.MEASUREMENT_SECOND,
                    point = value.second,
                    isDraggedMeasurementEndpoint = draggedEndpoint == 1,
                ),
            )
        }.orEmpty()

/** The marker's picture, the same on the online and the offline map. */
internal fun PhoneMapPointSelectionMarker.createBitmap(measurementPalette: PhoneMapMeasurementPalette): Bitmap =
    if (kind == PhoneMapPointSelectionMarkerKind.TRAIL_SIGN) {
        createPhoneMapTrailSignBitmap(trailSign, label)
    } else {
        createPhoneMapPointSelectionMarkerBitmap(
            kind,
            label,
            measurementPalette,
            isDraggedMeasurementEndpoint,
            colorArgb ?: kind.colorArgb,
        )
    }

internal fun createPhoneMapPointSelectionMarkerBitmap(
    kind: PhoneMapPointSelectionMarkerKind,
    label: String? = null,
    measurementPalette: PhoneMapMeasurementPalette = PhoneMapMeasurementPalette.LIGHT,
    isDraggedMeasurementEndpoint: Boolean = false,
    colorArgb: Int = kind.colorArgb,
): Bitmap =
    when (kind) {
        PhoneMapPointSelectionMarkerKind.SELECTED_PLACE -> createPhoneMapPinBitmap(colorArgb)
        PhoneMapPointSelectionMarkerKind.CHECKPOINT ->
            createPhoneMapCheckpointBadgeBitmap(label.orEmpty(), colorArgb)
        PhoneMapPointSelectionMarkerKind.NIGHT -> createPhoneMapNightMoonBitmap(colorArgb, label.orEmpty())
        PhoneMapPointSelectionMarkerKind.HIKE_INSPECTION -> createPhoneMapProfileCursorBitmap(colorArgb)
        PhoneMapPointSelectionMarkerKind.MEASUREMENT_FIRST,
        PhoneMapPointSelectionMarkerKind.MEASUREMENT_SECOND,
        -> createPhoneMapMeasurementMarkerBitmap(kind.label, measurementPalette, isDraggedMeasurementEndpoint)
        PhoneMapPointSelectionMarkerKind.ROUTE_START ->
            createPhoneMapDotBitmap(fillArgb = colorArgb, strokeArgb = Color.WHITE)
        PhoneMapPointSelectionMarkerKind.WAYPOINT ->
            createPhoneMapDotBitmap(fillArgb = Color.WHITE, strokeArgb = colorArgb)
        PhoneMapPointSelectionMarkerKind.TRACK_LOOP ->
            createPhoneMapSplitMarkerBitmap(
                startArgb = PhoneMapPointSelectionMarkerKind.TRACK_START.colorArgb,
                endArgb = PhoneMapPointSelectionMarkerKind.TRACK_END.colorArgb,
                label = kind.label,
            )
        else -> createPhoneMapCircleMarkerBitmap(colorArgb, label ?: kind.label)
    }

/**
 * A teardrop pin whose tip is the bitmap's centre, so renderers that centre marker bitmaps on
 * their coordinate (Mapsforge and MapLibre here) put the tip exactly on the selected point.
 */
private fun createPhoneMapPinBitmap(
    colorArgb: Int,
    density: Float = Resources.getSystem().displayMetrics.density,
): Bitmap {
    // Drawn at the device density so it is sharp at 1:1; renderers keep it a constant size.
    val width = (PIN_WIDTH_DP * density).toInt()
    val height = (PIN_HALF_HEIGHT_DP * 2 * density).toInt()
    val centerX = width / 2f
    val tipY = height / 2f
    val headRadius = PIN_HEAD_RADIUS_DP * density
    val headCenterY = tipY - PIN_HEAD_CENTER_ABOVE_TIP_DP * density
    val pin =
        android.graphics.Path().apply {
            moveTo(centerX, tipY)
            cubicTo(
                centerX - headRadius * 0.3f,
                tipY - headRadius * 0.6f,
                centerX - headRadius,
                headCenterY + headRadius * 0.7f,
                centerX - headRadius,
                headCenterY,
            )
            arcTo(
                android.graphics.RectF(
                    centerX - headRadius,
                    headCenterY - headRadius,
                    centerX + headRadius,
                    headCenterY + headRadius,
                ),
                180f,
                180f,
            )
            cubicTo(
                centerX + headRadius,
                headCenterY + headRadius * 0.7f,
                centerX + headRadius * 0.3f,
                tipY - headRadius * 0.6f,
                centerX,
                tipY,
            )
            close()
        }
    return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
        Canvas(bitmap).apply {
            drawPath(pin, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colorArgb })
            drawPath(
                pin,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    style = Paint.Style.STROKE
                    strokeWidth = PIN_STROKE_DP * density
                    strokeJoin = Paint.Join.ROUND
                },
            )
            drawCircle(
                centerX,
                headCenterY,
                PIN_DOT_RADIUS_DP * density,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE },
            )
        }
    }
}

// Pin geometry in dp: about 22 dp tall and 16 dp wide on screen.
private const val PIN_WIDTH_DP = 20f
private const val PIN_HALF_HEIGHT_DP = 24f
private const val PIN_HEAD_RADIUS_DP = 7.5f
private const val PIN_HEAD_CENTER_ABOVE_TIP_DP = 13f
private const val PIN_STROKE_DP = 1.75f
private const val PIN_DOT_RADIUS_DP = 2.5f

private fun GeoPoint.toCoordinate(): PhoneMapCoordinate = PhoneMapCoordinate(latitude, longitude)

internal const val PHONE_ROUTE_TOOLS_MAX_CHAIN_POINTS = 100

/** Beyond this many marker images, those of trail signs no longer shown are dropped. */
internal const val PHONE_MAP_KEPT_MARKER_IMAGES = 150
