package com.glancemap.glancemapcompanionapp.map.maplibre

import com.glancemap.glancemapcompanionapp.map.gpx.PHONE_GPX_ARROW_MAX_WIDTH_DP
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxOverlay
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxRenderSegment
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.phoneGpxArrowStyle
import com.glancemap.glancemapcompanionapp.map.gpx.phoneGpxDirectionArrowRuns
import com.glancemap.glancemapcompanionapp.map.gpx.splitLiveRecording
import com.glancemap.glancemapcompanionapp.map.gpx.toPhoneMapGpxRenderSegments
import com.glancemap.trailcore.geo.GeoPoint
import org.maplibre.geojson.Feature
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import java.util.Collections
import java.util.WeakHashMap

private val renderedPoints = Collections.synchronizedMap(WeakHashMap<GeoPoint, Point>())

/** Map features of the GPX overlays, rebuilt only for the overlays that changed. */
internal class MapLibreGpxFeatureCache {
    private data class Entry(
        val overlay: PhoneMapGpxOverlay,
        val settings: PhoneMapGpxSettings,
        val features: List<Feature>,
        val arrowFeatures: List<Feature>,
    )

    private var entries = emptyList<Entry>()
    private var tail: Entry? = null
    private var recordingRevision: Long? = null

    /** Everything but the newest points of a live recording. */
    val features: List<Feature> get() = entries.flatMap { it.features }
    val arrowFeatures: List<Feature> get() = entries.flatMap { it.arrowFeatures }

    /** The newest points of a live recording, sent for every position. */
    val tailFeatures: List<Feature> get() = tail?.features.orEmpty()
    val tailArrowFeatures: List<Feature> get() = tail?.arrowFeatures.orEmpty()

    /** Whether the last [update] changed [features] or [arrowFeatures], and the same for the tail. */
    var changed = false
        private set
    var tailChanged = false
        private set

    fun update(
        overlays: List<PhoneMapGpxOverlay>,
        settings: PhoneMapGpxSettings,
    ) {
        val previous = entries
        val live = overlays.lastOrNull { it.renderRevision != null }
        val split = live?.splitLiveRecording()
        // After a skipped revision, points this one calls unchanged may differ from the ones last sent.
        val followsLastSent = live?.renderRevision == recordingRevision || live?.renderBaseRevision == recordingRevision
        recordingRevision = live?.renderRevision
        entries =
            overlays.map { overlay ->
                val wanted = if (split != null && overlay === live) split.settled else overlay
                val effective = overlay.settings ?: settings
                previous
                    .firstOrNull { it.overlay == wanted && it.settings == effective }
                    ?.takeIf { followsLastSent || overlay !== live }
                    ?: wanted.toEntry(effective)
            }
        changed = entries.size != previous.size || entries.indices.any { entries[it] !== previous[it] }
        val wantedTail = split?.tail
        val tailSettings = wantedTail?.settings ?: settings
        tailChanged = wantedTail != tail?.overlay || (wantedTail != null && tailSettings != tail?.settings)
        if (tailChanged) tail = wantedTail?.toEntry(tailSettings)
    }

    private fun PhoneMapGpxOverlay.toEntry(effective: PhoneMapGpxSettings) =
        Entry(
            this,
            effective,
            segments.toPhoneMapGpxRenderSegments(effective).map { segment ->
                segment.toGeoJsonFeature(effective, renderRevision != null).also {
                    it.addBooleanProperty(GPX_TRACK_DASHED_PROPERTY, trailLook?.dashed == true)
                }
            },
            segments.phoneGpxDirectionArrowRuns(effective).map { segment ->
                segment.points.toArrowRunFeature(effective, renderRevision != null)
            },
        )
}

private fun PhoneMapGpxRenderSegment.toGeoJsonFeature(
    settings: PhoneMapGpxSettings,
    isRecording: Boolean,
): Feature =
    Feature
        .fromGeometry(
            LineString.fromLngLats(
                if (isRecording) {
                    mapLibreRecordingPointView(points)
                } else {
                    points.map { point -> point.toMapLibrePoint() }
                },
            ),
        ).also { feature ->
            feature.addStringProperty(GPX_TRACK_COLOR_PROPERTY, colorToMapLibre(colorArgb))
            feature.addNumberProperty(GPX_TRACK_WIDTH_PROPERTY, settings.trackWidth)
            feature.addNumberProperty(GPX_TRACK_OPACITY_PROPERTY, settings.trackOpacityPercent / 100f)
        }

/** One arrowed run in GPX order, so the map turns each chevron along increasing distance. */
private fun List<GeoPoint>.toArrowRunFeature(
    settings: PhoneMapGpxSettings,
    isRecording: Boolean,
): Feature =
    Feature
        .fromGeometry(
            LineString.fromLngLats(
                if (isRecording) mapLibreRecordingPointView(this) else map { point -> point.toMapLibrePoint() },
            ),
        ).also { feature ->
            // MapLibre line widths are in dp, as is the arrow style.
            feature.addNumberProperty(
                GPX_ARROW_SIZE_PROPERTY,
                phoneGpxArrowStyle(settings.trackWidth).widthDp / PHONE_GPX_ARROW_MAX_WIDTH_DP,
            )
            feature.addNumberProperty(GPX_ARROW_OPACITY_PROPERTY, settings.trackOpacityPercent / 100f)
        }

private fun GeoPoint.toMapLibrePoint(): Point = renderedPoints.getOrPut(this) { Point.fromLngLat(longitude, latitude) }

internal fun mapLibreRecordingPointView(points: List<GeoPoint>): List<Point> =
    object : AbstractList<Point>() {
        override val size: Int get() = points.size

        override fun get(index: Int): Point = points[index].toMapLibrePoint()
    }

private fun colorToMapLibre(colorArgb: Int): String =
    "#%02X%02X%02X".format(
        colorArgb shr 16 and 0xff,
        colorArgb shr 8 and 0xff,
        colorArgb and 0xff,
    )
