package com.glancemap.glancemapcompanionapp.map.worldwind

import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.glancemap.glancemapcompanionapp.map.layers.PhoneNamesOverlayState
import com.glancemap.glancemapcompanionapp.map.maplibre.PHONE_NAMES_PEAK_ICON
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneNameLayer
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOverlayTileHttp
import com.glancemap.glancemapcompanionapp.weather.rememberValidatedInternet
import earth.worldwind.WorldWind
import earth.worldwind.geom.AltitudeMode
import earth.worldwind.geom.Angle.Companion.degrees
import earth.worldwind.geom.Offset
import earth.worldwind.geom.OffsetMode
import earth.worldwind.geom.Position
import earth.worldwind.geom.Sector
import earth.worldwind.geom.Vec3
import earth.worldwind.layer.mercator.MercatorTiledVectorLayer
import earth.worldwind.render.Color
import earth.worldwind.render.Font
import earth.worldwind.render.RenderContext
import earth.worldwind.shape.Label
import earth.worldwind.shape.TextAttributes
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

/**
 * The Names overlay in the 3D view: the same names as on the 2D maps, upright on the screen and standing on the relief.
 *
 * WorldWind chooses, loads and keeps the tiles. This layer decides a few times per second which of their names to
 * show: the most important first, only where there is room, and none that a mountain hides. In between it only draws
 * the chosen ones.
 */
internal class PhoneWorldWindNamesLayer(
    private val names: List<PhoneNameLayer>,
    private val tiles: PhoneWorldWindNameTiles,
    private val density: Float,
) : MercatorTiledVectorLayer<List<PhoneWorldWindPlacedName>>(
        levelOffset = names.minOf { it.minZoom }.toInt(),
        numLevels = PHONE_WORLDWIND_NAMES_MAX_ZOOM + 1,
        maxLoadedTiles = NAME_TILES_KEPT,
        displayName = "Names",
    ) {
    private val unloaded = ConcurrentHashMap.newKeySet<Triple<Int, Int, Int>>()
    private val styles = mutableMapOf<Pair<Int, Int>, TextAttributes>()

    private var inView = ArrayList<List<PhoneWorldWindPlacedName>>()
    private var chosen = emptyList<PhoneWorldWindPlacedName>()
    private var chosenFrom = ArrayList<List<PhoneWorldWindPlacedName>>()
    private var chosenView = DoubleArray(0)
    private var chosenElevation = 0L
    private var chosenAtNanos = 0L

    @Volatile private var redrawPlanned = false

    init {
        isPickEnabled = false
        detailControl = MAP_TILE_DETAIL
    }

    override fun clone() = PhoneWorldWindNamesLayer(names, tiles, density)

    override suspend fun loadTileContent(
        z: Int,
        x: Int,
        y: Int,
        sector: Sector,
    ): List<PhoneWorldWindPlacedName>? {
        // WorldWind counts rows from the south, the tile service from the north.
        val tile = PhoneWorldWindTile(z, x, (1 shl z) - 1 - y)
        val bytes = semaphore.withPermit { tiles.load(tile) }
        if (bytes == null) {
            unloaded += Triple(z, x, y)
            return null
        }
        return phoneWorldWindNamesInTile(bytes, tile, names).map { PhoneWorldWindPlacedName(it, names[it.layer]) }
    }

    /** WorldWind gives up on a tile after some minutes of failures; with internet back they are asked for again. */
    fun retryUnloaded() {
        val again = unloaded.toList()
        unloaded.clear()
        again.forEach { (z, x, y) -> invalidateTile(z, x, y) }
    }

    override fun beginFrame(rc: RenderContext) {
        inView = ArrayList()
    }

    override fun renderTileContent(
        rc: RenderContext,
        content: List<PhoneWorldWindPlacedName>,
    ) {
        inView += content
    }

    override fun endFrame(rc: RenderContext) {
        val view = rc.modelviewProjection.m
        val outdated =
            inView != chosenFrom || !view.contentEquals(chosenView) || rc.elevationModelTimestamp != chosenElevation
        if (outdated) {
            val now = System.nanoTime()
            if (now - chosenAtNanos >= CHOICE_INTERVAL_MS * NANOS_PER_MILLI) {
                chosen = choose(rc)
                chosenFrom = inView
                chosenView = view.copyOf()
                chosenElevation = rc.elevationModelTimestamp
                chosenAtNanos = now
            } else {
                planRedraw()
            }
        }
        chosen.forEach { it.label?.render(rc) }
    }

    /** The view may be still by the time the next choice is due, and WorldWind then draws no frame by itself. */
    private fun planRedraw() {
        if (redrawPlanned) return
        redrawPlanned = true
        scope.launch {
            delay(CHOICE_INTERVAL_MS)
            redrawPlanned = false
            WorldWind.requestRedraw()
        }
    }

    private fun choose(rc: RenderContext): List<PhoneWorldWindPlacedName> {
        val space = PhoneWorldWindNameSpace(NAME_GAP_DP * density, REPEAT_DISTANCE_DP * density)
        val eye = Position()
        rc.globe.cartesianToGeographic(rc.cameraPoint.x, rc.cameraPoint.y, rc.cameraPoint.z, eye)
        val camera = PhoneWorldWindSightPoint(eye.latitude.inDegrees, eye.longitude.inDegrees, eye.altitude)
        val shown = mutableListOf<PhoneWorldWindPlacedName>()
        val places = inView.flatten().filter { it.locate(rc, density, ::style) }
        for (place in places.sortedWith(IMPORTANCE)) {
            if (shown.size == MAX_NAMES) break
            if (space.hasRoom(place.name, place.box) && place.isSeenFrom(camera, rc)) {
                space.take(place.name, place.box)
                place.prepareLabel()
                shown += place
            }
        }
        return shown
    }

    /** One text style for each layer and whole text size, shared so that WorldWind draws equal texts once. */
    private fun style(
        layer: Int,
        sizeDp: Int,
    ): TextAttributes =
        styles.getOrPut(layer to sizeDp) {
            val style = names[layer].style
            val outline = OUTLINE_WIDTH_DP * density
            TextAttributes().apply {
                font = Font(sizeDp * density, if (style.italic) Typeface.defaultFromStyle(Typeface.ITALIC) else null)
                textColor = Color().set(android.graphics.Color.parseColor(style.color))
                outlineColor = Color().set(OUTLINE_ARGB)
                outlineWidth = outline
                // A hidden name is left out whole; tested against the relief, a name in a valley seen from above
                // would be cut by the mountain its text reaches over.
                isDepthTest = false
                if (style.icon != null) {
                    // The marker, the last line of the text, stands on the point; the room for descenders is below it.
                    val below = sizeDp * density * DESCENT_EMS + outline / 2
                    textOffset = Offset(OffsetMode.FRACTION, 0.5, OffsetMode.PIXELS, below.toDouble())
                }
            }
        }

    private companion object {
        val IMPORTANCE =
            compareBy<PhoneWorldWindPlacedName>({ it.name.layer }, { it.name.rank }, { it.distance })
    }
}

/** A name of a loaded tile, and what is known about its place in the view. */
internal class PhoneWorldWindPlacedName(
    val name: PhoneWorldWindName,
    private val layer: PhoneNameLayer,
) {
    private val text =
        when (layer.style.icon) {
            null -> name.text
            PHONE_NAMES_PEAK_ICON -> name.text + PEAK_MARKER
            else -> name.text + PASS_MARKER
        }
    private val lines = text.split('\n')
    private val point = Vec3()
    private val screenPoint = Vec3()
    private var pointElevation = -1L
    private var altitude = 0.0
    private var attributes: TextAttributes? = null
    private var seen = false
    private var seenElevation = -1L
    private val seenPoint = Vec3()

    var distance = 0.0
        private set
    var box = PhoneWorldWindNameBox(0.0, 0.0, 0.0, 0.0)
        private set
    var label: Label? = null
        private set

    /** Finds the name's place on the screen; false where the 2D maps would not show it, or outside the screen. */
    fun locate(
        rc: RenderContext,
        density: Float,
        styleFor: (layer: Int, sizeDp: Int) -> TextAttributes,
    ): Boolean {
        if (pointElevation != rc.elevationModelTimestamp) {
            pointElevation = rc.elevationModelTimestamp
            altitude = rc.globe.getElevation(name.latitude.degrees, name.longitude.degrees)
            rc.globe.geographicToCartesian(name.latitude.degrees, name.longitude.degrees, altitude, point)
        }
        distance = rc.cameraPoint.distanceTo(point)
        val metersPerPixel = rc.pixelSizeAtDistance(distance)
        val zoom = phoneWorldWindNameZoom(name.latitude, metersPerPixel, density)
        if (zoom < layer.minZoom || !rc.project(point, screenPoint)) return false
        val sizeDp = layer.sizeAt(zoom).roundToInt()
        val style = styleFor(name.layer, sizeDp).also { attributes = it }
        val width = lines.maxOf { style.font.measureText(it) }.toDouble()
        // The 2D maps, too, name a river only where the text fits along it.
        val fitsAlong = name.lineMeters <= 0.0 || name.lineMeters / metersPerPixel >= width
        val left = screenPoint.x - width / 2
        val height = lines.size * sizeDp * density * LINE_HEIGHT_EMS
        box = PhoneWorldWindNameBox(left, screenPoint.y, left + width, screenPoint.y + height)
        val viewport = rc.viewport
        val screen =
            PhoneWorldWindNameBox(
                viewport.x.toDouble(),
                viewport.y.toDouble(),
                (viewport.x + viewport.width).toDouble(),
                (viewport.y + viewport.height).toDouble(),
            )
        return fitsAlong && box.touches(screen, gap = 0.0)
    }

    /** Worked out again only after the camera moved noticeably for this name, or terrain was loaded. */
    fun isSeenFrom(
        camera: PhoneWorldWindSightPoint,
        rc: RenderContext,
    ): Boolean {
        val moved = rc.cameraPoint.distanceTo(seenPoint) > distance * SIGHT_REUSE_SHARE
        if (moved || seenElevation != rc.elevationModelTimestamp) {
            seenPoint.copy(rc.cameraPoint)
            seenElevation = rc.elevationModelTimestamp
            val target = PhoneWorldWindSightPoint(name.latitude, name.longitude, altitude)
            seen =
                phoneWorldWindSees(camera, target) { latitude, longitude ->
                    rc.globe.getElevation(latitude.degrees, longitude.degrees)
                }
        }
        return seen
    }

    fun prepareLabel() {
        val style = attributes ?: return
        val shown = label
        if (shown != null) {
            shown.attributes = style
            return
        }
        label =
            Label(Position.fromDegrees(name.latitude, name.longitude, 0.0), text, style).apply {
                altitudeMode = AltitudeMode.CLAMP_TO_GROUND
            }
    }
}

/** Adds [names] to the view while there are any; switching them never rebuilds the view. */
@Composable
internal fun PhoneWorldWindNamesEffect(
    window: PhoneWorldWindWindow?,
    names: List<PhoneNameLayer>,
) {
    if (window == null || names.isEmpty()) return
    val context = LocalContext.current.applicationContext
    val density = LocalDensity.current.density
    val online = rememberValidatedInternet()
    val layer =
        remember(window, names, density) {
            val tiles =
                PhoneWorldWindNameTiles(PhoneOverlayTileHttp.client(context)) { reason ->
                    window.diagnostics.tileFailed("names", reason)
                }
            PhoneWorldWindNamesLayer(names, tiles, density)
        }
    DisposableEffect(layer) {
        window.engine.layers.addLayer(layer)
        PhoneNamesOverlayState.mapsDrawing += 1
        WorldWind.requestRedraw()
        onDispose {
            PhoneNamesOverlayState.mapsDrawing -= 1
            window.engine.layers.removeLayer(layer)
            layer.close()
            WorldWind.requestRedraw()
        }
    }
    LaunchedEffect(layer, online) {
        if (online) layer.retryUnloaded()
    }
}

/** With this detail a names tile covers about 512 dp, as on the 2D maps, instead of WorldWind's 256 pixels. */
private const val MAP_TILE_DETAIL = 4.0
private const val NAME_TILES_KEPT = 128
private const val CHOICE_INTERVAL_MS = 250L
private const val NANOS_PER_MILLI = 1_000_000L
private const val MAX_NAMES = 60

/** A name's line of sight is kept until the camera moves by this share of its distance. */
private const val SIGHT_REUSE_SHARE = 0.02

/** The 2D maps keep 6 dp free around each name. */
private const val NAME_GAP_DP = 12.0
private const val REPEAT_DISTANCE_DP = 250.0

/** The 2D maps' outline: 1.4 dp on each side, in the same see-through dark colour. */
private const val OUTLINE_WIDTH_DP = 2.8f
private const val OUTLINE_ARGB = 0xD914181C.toInt()
private const val LINE_HEIGHT_EMS = 1.33
private const val DESCENT_EMS = 0.27
private const val PEAK_MARKER = "\n▲"
private const val PASS_MARKER = "\n●"
