package com.glancemap.glancemapcompanionapp.map.conditions

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.concurrent.TimeUnit

internal object PhoneConditionsState {
    var layer by mutableStateOf(PhoneConditionsLayer.NONE)
    var tileUrl by mutableStateOf<String?>(null)
    var frame by mutableStateOf<Instant?>(null)
    var day by mutableStateOf<LocalDate?>(null)
    var online by mutableStateOf<Boolean?>(null)
    var supported by mutableStateOf(false)
    var nextRadarRefreshElapsed = 0L
    var nextFireRefreshElapsed = 0L
    var cachedRadarFrame: Instant? = null
    var cachedFireDay: LocalDate? = null
    var ownerGeneration = 0L
    private var onlineBaseOwner: Any? = null

    fun beginOnlineBase(owner: Any) {
        onlineBaseOwner = owner
        supported = true
    }

    fun endOnlineBase(owner: Any) {
        if (onlineBaseOwner !== owner) return
        onlineBaseOwner = null
        ownerGeneration++
        supported = false
        tileUrl = null
    }

    fun beginRefresh() {
        tileUrl = null
    }

    fun select(value: PhoneConditionsLayer) {
        if (layer == value) return
        tileUrl = null
        frame = null
        day = null
        online = null
        layer = value
    }
}

private const val NOAA_CAPABILITIES =
    "https://opengeo.ncep.noaa.gov/geoserver/conus/conus_bref_qcd/ows?" +
        "service=WMS&version=1.3.0&request=GetCapabilities"
private const val NASA_DOMAINS =
    "https://gibs.earthdata.nasa.gov/wmts/epsg4326/best/wmts.cgi?SERVICE=WMTS&" +
        "REQUEST=DescribeDomains&VERSION=1.0.0&LAYER=VIIRS_NOAA20_Thermal_Anomalies_375m_All&" +
        "TILEMATRIXSET=250m&TIME=2020-01-01/"
private const val CAPABILITIES_MAX_BYTES = 2L * 1024 * 1024
private const val CONDITIONS_POLL_MS = 15_000L
private const val RADAR_REFRESH_MS = 120_000L
private const val FIRE_REFRESH_MS = 3_600_000L

private val conditionsClient =
    OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build()

private fun hasInternet(context: Context): Boolean {
    val manager = context.getSystemService(ConnectivityManager::class.java)
    val capabilities = manager?.let { it.getNetworkCapabilities(it.activeNetwork) }
    return capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true &&
        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}

private suspend fun fetchConditionsMetadata(url: String): String? =
    withContext(Dispatchers.IO) {
        runCatching {
            val request =
                Request
                    .Builder()
                    .url(url)
                    .header("User-Agent", "GlanceMapCompanion/1")
                    .build()
            conditionsClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val source = response.body.source()
                if (source.request(CAPABILITIES_MAX_BYTES + 1)) return@use null
                source.readUtf8()
            }
        }.getOrNull()
    }

private suspend fun refreshRadarIfDue(
    selection: PhoneConditionsLayer,
    online: Boolean,
) {
    if (
        !online ||
        selection != PhoneConditionsLayer.RADAR ||
        SystemClock.elapsedRealtime() < PhoneConditionsState.nextRadarRefreshElapsed
    ) {
        return
    }
    PhoneConditionsState.nextRadarRefreshElapsed = SystemClock.elapsedRealtime() + RADAR_REFRESH_MS
    PhoneConditionsState.beginRefresh()
    val metadata = fetchConditionsMetadata(NOAA_CAPABILITIES)
    val frame = withContext(Dispatchers.IO) { metadata?.let(::parseNoaaRadarFrame) }
    currentCoroutineContext().ensureActive()
    PhoneConditionsState.cachedRadarFrame = frame
}

private suspend fun refreshFireIfDue(
    selection: PhoneConditionsLayer,
    online: Boolean,
) {
    if (
        !online ||
        selection != PhoneConditionsLayer.FIRE ||
        SystemClock.elapsedRealtime() < PhoneConditionsState.nextFireRefreshElapsed
    ) {
        return
    }
    PhoneConditionsState.nextFireRefreshElapsed = SystemClock.elapsedRealtime() + RADAR_REFRESH_MS
    PhoneConditionsState.beginRefresh()
    val today = LocalDate.now(ZoneOffset.UTC)
    val metadata = fetchConditionsMetadata(NASA_DOMAINS + today.plusDays(1))
    val day = withContext(Dispatchers.IO) { metadata?.let { parseNasaThermalDay(it, today) } }
    currentCoroutineContext().ensureActive()
    PhoneConditionsState.cachedFireDay = day
    if (day != null) PhoneConditionsState.nextFireRefreshElapsed = SystemClock.elapsedRealtime() + FIRE_REFRESH_MS
}

/** Starts requests only while the map is visible and the user has selected a layer. */
@Composable
internal fun MaintainPhoneConditions(
    visible: Boolean,
) {
    val context = LocalContext.current.applicationContext
    val selection = PhoneConditionsState.layer
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val owner = remember { Any() }
    DisposableEffect(owner) {
        PhoneConditionsState.beginOnlineBase(owner)
        onDispose { PhoneConditionsState.endOnlineBase(owner) }
    }
    LaunchedEffect(selection, visible, lifecycle) {
        val generation = ++PhoneConditionsState.ownerGeneration
        PhoneConditionsState.tileUrl = null
        PhoneConditionsState.frame = null
        PhoneConditionsState.day = null
        PhoneConditionsState.online = null
        val active = visible && lifecycle.isAtLeast(Lifecycle.State.STARTED)
        if (selection == PhoneConditionsLayer.NONE || !active) {
            return@LaunchedEffect
        }
        try {
            while (currentCoroutineContext().isActive) {
                val online = hasInternet(context)
                PhoneConditionsState.online = online
                refreshRadarIfDue(selection, online)
                refreshFireIfDue(selection, online)
                val now = Instant.now()
                PhoneConditionsState.frame =
                    if (online) usableNoaaRadarFrame(PhoneConditionsState.cachedRadarFrame, now) else null
                val day =
                    if (online) {
                        usableNasaThermalDay(PhoneConditionsState.cachedFireDay, LocalDate.now(ZoneOffset.UTC))
                    } else {
                        null
                    }
                PhoneConditionsState.day = day
                PhoneConditionsState.tileUrl =
                    conditionsTileTemplate(selection, PhoneConditionsState.frame, day, now, online)
                val pollDelay =
                    if (selection == PhoneConditionsLayer.RADAR) {
                        radarPollDelayMillis(PhoneConditionsState.frame, now)
                    } else {
                        CONDITIONS_POLL_MS
                    }
                delay(pollDelay)
            }
        } finally {
            if (PhoneConditionsState.ownerGeneration == generation) PhoneConditionsState.tileUrl = null
        }
    }
}
