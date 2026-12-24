package com.glancemap.glancemapcompanionapp.map.conditions

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.glancemap.glancemapcompanionapp.discovery.TrailDiscoveryHttp
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapViewport
import com.glancemap.glancemapcompanionapp.weather.rememberValidatedInternet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Why the chosen overlay is not on the map. */
internal enum class PhoneConditionsIssue {
    MAP_UNSUPPORTED,
    NO_INTERNET,
    COVERED,
    OUTSIDE_COVERAGE,
    LOADING,
    UNAVAILABLE,
}

/** The chosen live overlay and its current image. The choice lasts until the app closes. */
internal object PhoneConditionsState {
    var layer by mutableStateOf(PhoneConditionsLayer.NONE)
        private set
    var image by mutableStateOf<PhoneConditionsImage?>(null)
        private set
    var online by mutableStateOf(true)

    /** A compared map hides the whole base map, and the overlay with it. */
    var covered by mutableStateOf(false)

    /** The radar service for the visible map; null where there is none. */
    var radarRegion by mutableStateOf<PhoneRadarRegion?>(PhoneRadarRegion.US)
        private set
    val radarInView: Boolean get() = radarRegion != null

    /** Whether the visible map shows a part of [LIGHTNING_AREA]. */
    var lightningInView by mutableStateOf(false)
        private set

    /** Only the 2D base map draws the overlays, online or offline. */
    var supported by mutableStateOf(false)
        private set
    private var failed by mutableStateOf(false)
    private var baseOwner: Any? = null

    val issue: PhoneConditionsIssue?
        get() =
            when {
                !supported -> PhoneConditionsIssue.MAP_UNSUPPORTED
                !online -> PhoneConditionsIssue.NO_INTERNET
                covered -> PhoneConditionsIssue.COVERED
                !covers(layer) -> PhoneConditionsIssue.OUTSIDE_COVERAGE
                image != null -> null
                failed -> PhoneConditionsIssue.UNAVAILABLE
                else -> PhoneConditionsIssue.LOADING
            }

    fun beginBase(owner: Any) {
        baseOwner = owner
        supported = true
    }

    fun endBase(owner: Any) {
        if (baseOwner !== owner) return
        baseOwner = null
        supported = false
        image = null
    }

    fun select(value: PhoneConditionsLayer) {
        if (layer == value) return
        layer.overlayKind?.let { PhoneOverlayDiagnostics.layer(it, on = false) }
        value.overlayKind?.let { PhoneOverlayDiagnostics.layer(it, on = true) }
        if (!covers(value)) PhoneOverlayDiagnostics.coverage(value, inside = false)
        image = null
        failed = false
        layer = value
    }

    fun show(
        next: PhoneConditionsImage?,
        lastRequestFailed: Boolean = false,
    ) {
        if (next != null && next != image) PhoneOverlayDiagnostics.imageShown(next, Instant.now())
        image = next
        failed = lastRequestFailed
    }

    /** Removes [old] unless a newer image has replaced it. */
    fun expire(old: PhoneConditionsImage) {
        if (image == old) image = null
    }

    fun updateView(view: PhoneMapViewport) {
        val before = covers(layer)
        radarRegion = PhoneRadarRegion.of(view)
        lightningInView = LIGHTNING_AREA.touches(view)
        val now = covers(layer)
        if (now != before) PhoneOverlayDiagnostics.coverage(layer, inside = now)
    }

    /** Whether the provider of [value] publishes something for the visible map. */
    fun covers(value: PhoneConditionsLayer): Boolean =
        when (value) {
            PhoneConditionsLayer.RADAR -> radarInView
            PhoneConditionsLayer.LIGHTNING -> lightningInView
            PhoneConditionsLayer.NONE, PhoneConditionsLayer.HOTSPOTS, PhoneConditionsLayer.SNOW -> true
        }
}

private const val NASA_DOMAINS_URL =
    "https://gibs.earthdata.nasa.gov/wmts/epsg4326/best/wmts.cgi?SERVICE=WMTS&" +
        "REQUEST=DescribeDomains&VERSION=1.0.0&LAYER=VIIRS_NOAA20_Thermal_Anomalies_375m_All&" +
        "TILEMATRIXSET=250m&TIME=2020-01-01/"
private const val RADAR_REFRESH_MILLIS = 120_000L

/** A new image comes every five minutes, at no fixed moment. */
private const val LIGHTNING_REFRESH_MILLIS = 120_000L

/** Both satellites pass a few times a day. */
private const val NASA_REFRESH_MILLIS = 3_600_000L

/** Kept for the app process, so that turning an overlay off and on does not ask the provider again. */
private object PhoneConditionsFeeds {
    private val http by lazy { TrailDiscoveryHttp() }

    val radar =
        PhoneConditionsFeed(RADAR_REFRESH_MILLIS, SystemClock::elapsedRealtime) {
            read(PhoneOverlayKind.RADAR, "${NOAA_RADAR_URL}service=WMS&version=1.3.0&request=GetCapabilities") { xml ->
                usableNoaaRadarFrame(parseNoaaRadarFrame(xml), Instant.now())
            }
        }

    val europeRadar =
        PhoneConditionsFeed(RADAR_REFRESH_MILLIS, SystemClock::elapsedRealtime) {
            val now = Instant.now()
            operaFrameListUrls(now).firstNotNullOfOrNull { url ->
                read(PhoneOverlayKind.RADAR, url) { parseOperaFrame(it, now) }
            }
        }

    val lightning =
        PhoneConditionsFeed(LIGHTNING_REFRESH_MILLIS, SystemClock::elapsedRealtime) {
            read(PhoneOverlayKind.LIGHTNING, LIGHTNING_TIMES_URL, ::parseLightningFrame)
        }

    val hotspots =
        PhoneConditionsFeed(NASA_REFRESH_MILLIS, SystemClock::elapsedRealtime) {
            nasaDay(PhoneOverlayKind.HOTSPOTS, NASA_DOMAINS_URL)
        }

    val snow =
        PhoneConditionsFeed(NASA_REFRESH_MILLIS, SystemClock::elapsedRealtime) {
            nasaDay(PhoneOverlayKind.SNOW, SNOW_DAYS_URL)
        }

    /** The latest day of the layer that [url] asks for; the last day to list goes at its end. */
    private suspend fun nasaDay(
        kind: PhoneOverlayKind,
        url: String,
    ): LocalDate? {
        val today = LocalDate.now(ZoneOffset.UTC)
        return read(kind, "$url${today.plusDays(1)}") { parseNasaDay(it, today) }
    }

    private suspend fun <T> read(
        kind: PhoneOverlayKind,
        url: String,
        parse: (String) -> T?,
    ): T? {
        val startedAt = SystemClock.elapsedRealtime()
        return try {
            val xml = http.read(Request.Builder().url(url).build())
            withContext(Dispatchers.Default) { parse(xml) }.also {
                PhoneOverlayDiagnostics.feedRead(kind, SystemClock.elapsedRealtime() - startedAt, found = it != null)
            }
        } catch (error: IOException) {
            PhoneOverlayDiagnostics.feedFailed(kind, SystemClock.elapsedRealtime() - startedAt, error)
            null
        }
    }
}

/** Asks the providers only while the map is visible, online and shows an area the chosen overlay covers. */
@Composable
internal fun MaintainPhoneConditions(visible: Boolean) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val online = rememberValidatedInternet()
    val layer = PhoneConditionsState.layer
    val image = PhoneConditionsState.image
    val owner = remember { Any() }
    DisposableEffect(owner) {
        PhoneConditionsState.beginBase(owner)
        onDispose { PhoneConditionsState.endBase(owner) }
    }
    SideEffect {
        PhoneConditionsState.online = online
        PhoneConditionsState.covered = !visible
    }
    val active = visible && online && PhoneConditionsState.covers(layer) && layer != PhoneConditionsLayer.NONE
    val region = PhoneConditionsState.radarRegion.takeIf { layer == PhoneConditionsLayer.RADAR }
    LaunchedEffect(lifecycle, layer, region, active) {
        PhoneConditionsState.show(null)
        if (!active) return@LaunchedEffect
        // Compose stops recomposing in the background, so the requests follow the lifecycle themselves.
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            when (layer) {
                PhoneConditionsLayer.NONE -> Unit
                PhoneConditionsLayer.RADAR -> keepRadarCurrent(region)
                PhoneConditionsLayer.LIGHTNING -> keepCurrent(PhoneConditionsFeeds.lightning, ::lightningImage)
                PhoneConditionsLayer.HOTSPOTS -> keepCurrent(PhoneConditionsFeeds.hotspots, ::hotspotImage)
                PhoneConditionsLayer.SNOW -> keepCurrent(PhoneConditionsFeeds.snow, ::snowImage)
            }
        }
    }
    LaunchedEffect(image) {
        if (image != null) {
            delay(Duration.between(Instant.now(), image.expiresAt).toMillis().coerceAtLeast(0L) + 1L)
            PhoneConditionsState.expire(image)
        }
    }
}

private suspend fun keepRadarCurrent(region: PhoneRadarRegion?) =
    when (region) {
        PhoneRadarRegion.US -> keepCurrent(PhoneConditionsFeeds.radar, ::radarImage)
        PhoneRadarRegion.EUROPE -> keepCurrent(PhoneConditionsFeeds.europeRadar, ::europeRadarImage)
        null -> Unit
    }

/** Shows the known image at once and replaces it only when a newer one has arrived. */
private suspend fun <T : Any> keepCurrent(
    feed: PhoneConditionsFeed<T>,
    image: (T?, Instant) -> PhoneConditionsImage?,
) {
    while (true) {
        PhoneConditionsState.show(image(feed.latest, Instant.now()), feed.failed)
        delay(feed.millisUntilDue)
        feed.refreshIfDue()
    }
}
