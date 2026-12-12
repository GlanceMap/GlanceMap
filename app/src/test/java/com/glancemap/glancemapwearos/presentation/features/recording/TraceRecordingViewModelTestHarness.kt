package com.glancemap.glancemapwearos.presentation.features.recording

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Resources
import android.location.Location
import android.os.Bundle
import androidx.lifecycle.viewModelScope
import com.glancemap.glancemapwearos.core.maps.DemSource
import com.glancemap.glancemapwearos.core.service.location.model.GpsSignalSnapshot
import com.glancemap.glancemapwearos.data.repository.GpxRepositoryImpl
import com.glancemap.glancemapwearos.data.repository.RecordingProgressVibrationSettings
import com.glancemap.glancemapwearos.data.repository.SettingsRepository
import com.glancemap.glancemapwearos.presentation.SyncManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import java.io.File
import java.lang.reflect.Proxy
import kotlin.coroutines.Continuation

/** Clock the ViewModel reads through [RecordingRuntimeDependencies]; tests move it explicitly. */
internal class TestRecordingClock(
    var elapsedMillis: Long = 5_000_000L,
    var wallMillis: Long = 1_767_000_000_000L,
) {
    fun advance(millis: Long) {
        elapsedMillis += millis
        wallMillis += millis
    }
}

/** Plain-JVM [Location]: the android.jar stub getters throw, so every field the recorder reads is overridden. */
internal class TestLocation(
    private val lat: Double,
    private val lon: Double,
    private val timeMillis: Long,
    private val elapsedMillis: Long,
    private val speedMps: Float? = 1.3f,
) : Location("gps") {
    override fun getLatitude(): Double = lat

    override fun getLongitude(): Double = lon

    override fun getTime(): Long = timeMillis

    override fun getElapsedRealtimeNanos(): Long = elapsedMillis * 1_000_000L

    override fun getProvider(): String = "gps"

    override fun hasAccuracy(): Boolean = true

    override fun getAccuracy(): Float = 4f

    override fun hasSpeed(): Boolean = speedMps != null

    override fun getSpeed(): Float = speedMps ?: 0f

    override fun hasSpeedAccuracy(): Boolean = speedMps != null

    override fun getSpeedAccuracyMetersPerSecond(): Float = 0.3f

    override fun hasAltitude(): Boolean = true

    override fun getAltitude(): Double = 500.0

    override fun hasVerticalAccuracy(): Boolean = true

    override fun getVerticalAccuracyMeters(): Float = 6f

    override fun hasBearing(): Boolean = false

    override fun getBearing(): Float = 0f

    override fun getExtras(): Bundle? = null

    override fun isMock(): Boolean = false

    @Deprecated("Matches the framework signature")
    override fun isFromMockProvider(): Boolean = false
}

@Suppress("DEPRECATION")
private class TestResources : Resources(null, null, null) {
    override fun getString(id: Int): String = stringRes(id)

    override fun getString(
        id: Int,
        vararg formatArgs: Any?,
    ): String = stringRes(id)
}

internal fun stringRes(id: Int): String = "string:$id"

/** Context with only the directories the recorder, draft store, GPX repository and DEM cache ask for. */
private class TestContext(
    private val root: File,
) : ContextWrapper(null) {
    /** When set, `getDir("gpx")` returns a plain file so GPX writes fail. */
    var breakGpxDir = false

    override fun getApplicationContext(): Context = this

    override fun getDir(
        name: String,
        mode: Int,
    ): File {
        val dir = File(root, "app_$name")
        if (name == "gpx" && breakGpxDir) {
            dir.deleteRecursively()
            dir.writeText("not a directory")
            return dir
        }
        if (dir.isFile) dir.delete()
        dir.mkdirs()
        return dir
    }

    override fun getCacheDir(): File = File(root, "cache").apply { mkdirs() }

    override fun getFilesDir(): File = File(root, "files").apply { mkdirs() }

    override fun getExternalFilesDir(type: String?): File? = null

    override fun getSystemService(name: String): Any? = null
}

/** Answers the flows `TraceRecordingViewModel.init` reads; setters are accepted, anything else fails loudly. */
private fun fakeSettingsRepository(values: Map<String, Flow<*>>): SettingsRepository =
    Proxy.newProxyInstance(
        SettingsRepository::class.java.classLoader,
        arrayOf(SettingsRepository::class.java),
    ) { proxy, method, args ->
        when {
            method.name == "toString" -> "FakeSettingsRepository"
            method.name == "hashCode" -> System.identityHashCode(proxy)
            method.name == "equals" -> proxy === args?.firstOrNull()
            values.containsKey(method.name) -> values.getValue(method.name)
            args?.lastOrNull() is Continuation<*> -> Unit
            else -> throw UnsupportedOperationException("Fake settings do not provide ${method.name}")
        }
    } as SettingsRepository

/** One watch "process": shares [root] with the next harness so a second ViewModel finds the draft. */
internal class TraceRecordingHarness(
    val root: File,
    val clock: TestRecordingClock,
    autoPauseMode: String = SettingsRepository.RECORDING_AUTO_PAUSE_OFF,
) {
    private val context = TestContext(root)
    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    val savedFileNames = mutableListOf<String>()
    val draftStore = TraceRecordingDraftStore(context)
    val gpxDir: File get() = File(root, "app_gpx")

    var breakGpxWrites: Boolean
        get() = context.breakGpxDir
        set(value) {
            context.breakGpxDir = value
            // GpxRepositoryImpl resolves its directory once, so restore it in place.
            if (!value && gpxDir.isFile) {
                gpxDir.delete()
                gpxDir.mkdirs()
            }
        }

    private val settings =
        fakeSettingsRepository(
            mapOf(
                "getRecordingSampleIntervalSeconds" to
                    MutableStateFlow(SettingsRepository.DEFAULT_RECORDING_SAMPLE_INTERVAL_SECONDS),
                "getRecordingAutoPauseMode" to MutableStateFlow(autoPauseMode),
                "getRecordingTrackSmoothingMode" to
                    MutableStateFlow(SettingsRepository.DEFAULT_RECORDING_TRACK_SMOOTHING_MODE),
                "getRecordingProgressVibrationSettings" to MutableStateFlow(RecordingProgressVibrationSettings()),
                "getRecordingElevationSource" to MutableStateFlow(SettingsRepository.RECORDING_ELEVATION_SOURCE_GPS),
                "getDemSource" to MutableStateFlow(DemSource.DEFAULT),
                "getRecordingHeartRateSource" to
                    MutableStateFlow(SettingsRepository.DEFAULT_RECORDING_HEART_RATE_SOURCE),
                "getRecordingCadenceSource" to MutableStateFlow(SettingsRepository.DEFAULT_RECORDING_CADENCE_SOURCE),
                "getRecordingSpeedSource" to MutableStateFlow(SettingsRepository.DEFAULT_RECORDING_SPEED_SOURCE),
                "getRecordingDistanceSource" to
                    MutableStateFlow(SettingsRepository.DEFAULT_RECORDING_DISTANCE_SOURCE),
                "getRecordingStepsSource" to MutableStateFlow(SettingsRepository.DEFAULT_RECORDING_STEPS_SOURCE),
                "getRecordingExternalHeartRateAddress" to MutableStateFlow<String?>(null),
                "getRecordingExternalRunPodAddress" to MutableStateFlow<String?>(null),
                "getUserWeightKg" to MutableStateFlow(SettingsRepository.DEFAULT_USER_WEIGHT_KG),
                "getBackpackWeightKg" to MutableStateFlow(SettingsRepository.DEFAULT_BACKPACK_WEIGHT_KG),
                "getBikeWeightKg" to MutableStateFlow(SettingsRepository.DEFAULT_BIKE_WEIGHT_KG),
                "getActivityProfile" to MutableStateFlow(SettingsRepository.ACTIVITY_PROFILE_HIKE),
                "getRecordingShowSavedGpxOnMap" to MutableStateFlow(false),
            ),
        )

    private val viewModels = mutableListOf<TraceRecordingViewModel>()

    fun createViewModel(): TraceRecordingViewModel =
        TraceRecordingViewModel(
            resources = TestResources(),
            gpxRepository = GpxRepositoryImpl(context),
            settingsRepository = settings,
            syncManager = SyncManager(syncScope),
            elevationProvider = RecordingElevationProvider(context),
            draftStore = draftStore,
            runtimeDependencies =
                RecordingRuntimeDependencies(
                    onRecordingSaved = { savedFileNames += it },
                    elapsedRealtimeMillis = { clock.elapsedMillis },
                    wallClockMillis = { clock.wallMillis },
                ),
        ).also(viewModels::add)

    /** Cancels and joins every ViewModel scope, so no draft or GPX work outlives the test's Main dispatcher. */
    suspend fun shutdown() {
        viewModels.forEach {
            it.viewModelScope.coroutineContext.job
                .cancelAndJoin()
        }
        syncScope.cancel()
    }

    /** A fresh, accurate GPS signal so REC starts at once instead of waiting for a fix. */
    fun freshSignal(): GpsSignalSnapshot =
        GpsSignalSnapshot(
            lastFixElapsedRealtimeMs = clock.elapsedMillis,
            lastFixAgeMs = 0L,
            lastFixAccuracyM = 4f,
            lastFixFresh = true,
            lastFixFreshMaxAgeMs = 10_000L,
            isLocationAvailable = true,
        )

    /** A fix at the current clock, [northMeters] north of the start point. */
    fun fixAt(
        northMeters: Double,
        speedMps: Float = 1.3f,
    ): TestLocation =
        TestLocation(
            lat = START_LAT + northMeters / METERS_PER_DEGREE_LAT,
            lon = START_LON,
            timeMillis = clock.wallMillis,
            elapsedMillis = clock.elapsedMillis,
            speedMps = speedMps,
        )

    suspend fun loadDraft(): TraceRecordingDraft? = withContext(Dispatchers.IO) { draftStore.load() }

    companion object {
        const val START_LAT = 45.0
        const val START_LON = 6.0
        const val METERS_PER_DEGREE_LAT = 111_195.0
    }
}

/** Track points of a saved GPX, in file order, with the segment each belongs to. */
internal data class SavedGpxPoint(
    val segment: Int,
    val lat: Double,
    val timeIso: String?,
)

internal fun readSavedGpxPoints(file: File): List<SavedGpxPoint> {
    val text = file.readText()
    val points = mutableListOf<SavedGpxPoint>()
    Regex("<trkseg>(.*?)</trkseg>", RegexOption.DOT_MATCHES_ALL).findAll(text).forEachIndexed { segment, match ->
        Regex("<trkpt[^>]*lat=\"([^\"]+)\"[^>]*>(.*?)</trkpt>", RegexOption.DOT_MATCHES_ALL)
            .findAll(match.groupValues[1])
            .forEach { point ->
                val time = Regex("<time>([^<]+)</time>").find(point.groupValues[2])?.groupValues?.get(1)
                points += SavedGpxPoint(segment, point.groupValues[1].toDouble(), time)
            }
    }
    return points
}
