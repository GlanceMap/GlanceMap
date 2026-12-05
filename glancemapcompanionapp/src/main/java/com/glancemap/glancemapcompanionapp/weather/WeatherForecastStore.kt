package com.glancemap.glancemapcompanionapp.weather

import android.content.Context
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorage
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.lang.ref.SoftReference

/** Local forecast snapshots let the companion label and use prepared weather while offline. */
internal interface WeatherForecastStore {
    suspend fun latest(location: WeatherForecastLocation): WeatherForecast?

    suspend fun history(location: WeatherForecastLocation): List<WeatherForecast>

    suspend fun history(): List<WeatherForecast>

    suspend fun record(forecast: WeatherForecast)

    /** Deletes every saved snapshot, for all locations. */
    suspend fun clear()
}

/**
 * Every snapshot lives in one JSON file. Reads and writes run on the IO dispatcher, and the parsed snapshots stay
 * in memory (softly, so they can be dropped under memory pressure) while the file is unchanged, so a route's many
 * weather points do not each re-parse the whole file. All instances share the lock and the parsed copy.
 */
internal class FileWeatherForecastStore(
    private val directory: () -> File,
) : WeatherForecastStore {
    constructor(context: Context) : this(PhoneOfflineStorage(context)::weatherDirectory)

    private val gson = Gson()

    override suspend fun latest(location: WeatherForecastLocation): WeatherForecast? = history(location).firstOrNull()

    override suspend fun history(location: WeatherForecastLocation): List<WeatherForecast> =
        locked {
            val key = WeatherForecastStoreKey.from(location)
            readSnapshots().filter { snapshot -> WeatherForecastStoreKey.from(snapshot.location) == key }
        }

    override suspend fun history(): List<WeatherForecast> =
        locked {
            readSnapshots().sortedByDescending(WeatherForecast::fetchedAtEpochMillis)
        }

    override suspend fun record(forecast: WeatherForecast) {
        locked {
            val key = WeatherForecastStoreKey.from(forecast.location)
            val remaining =
                readSnapshots()
                    .filterNot { snapshot ->
                        WeatherForecastStoreKey.from(snapshot.location) == key &&
                            snapshot.fetchedAtEpochMillis == forecast.fetchedAtEpochMillis
                    }.let { snapshots ->
                        val sameLocation =
                            snapshots.filter { snapshot -> WeatherForecastStoreKey.from(snapshot.location) == key }
                        val otherLocations =
                            snapshots.filter { snapshot -> WeatherForecastStoreKey.from(snapshot.location) != key }
                        otherLocations + sameLocation.take(MAX_SNAPSHOTS_PER_LOCATION - 1)
                    }
            writeSnapshots((listOf(forecast) + remaining).take(MAX_TOTAL_SNAPSHOTS))
        }
    }

    override suspend fun clear() {
        locked {
            parsedSnapshots = null
            val directory = directory()
            File(directory, "$STORE_FILE_NAME.tmp").delete()
            val storeFile = File(directory, STORE_FILE_NAME)
            check(!storeFile.exists() || storeFile.delete()) { "Unable to delete weather history" }
        }
    }

    private fun readSnapshots(): List<WeatherForecast> {
        val storeFile = File(directory(), STORE_FILE_NAME)
        if (!storeFile.isFile) return emptyList()
        val stamp = ParsedSnapshotsStamp.of(storeFile)
        val parsed = parsedSnapshots?.get()?.takeIf { cached -> cached.stamp == stamp }
        return parsed?.snapshots ?: parseSnapshots(storeFile, stamp)
    }

    private fun parseSnapshots(
        storeFile: File,
        stamp: ParsedSnapshotsStamp,
    ): List<WeatherForecast> =
        runCatching {
            storeFile.reader().use { reader ->
                gson
                    .fromJson(reader, WeatherForecastSnapshotIndex::class.java)
                    ?.snapshots
                    .orEmpty()
                    .filterNotNull()
                    .filter(::hasDisplayData)
            }
        }.onSuccess { snapshots -> remember(stamp, snapshots) }
            .getOrDefault(emptyList())

    private fun hasDisplayData(snapshot: WeatherForecast?): Boolean {
        val location = snapshot?.location
        val current = snapshot?.current
        val hours = snapshot?.hourly
        val days = snapshot?.daily
        return location?.label?.isNotBlank() == true && current != null && hours != null && days != null
    }

    private fun writeSnapshots(snapshots: List<WeatherForecast>) {
        val directory = directory()
        val storeFile = File(directory, STORE_FILE_NAME)
        directory.mkdirs()
        val temporaryFile = File(directory, "$STORE_FILE_NAME.tmp")
        temporaryFile.writer().use { writer -> gson.toJson(WeatherForecastSnapshotIndex(snapshots), writer) }
        if (!temporaryFile.renameTo(storeFile)) {
            temporaryFile.copyTo(storeFile, overwrite = true)
            temporaryFile.delete()
        }
        remember(ParsedSnapshotsStamp.of(storeFile), snapshots.filter(::hasDisplayData))
    }

    /** The file a parsed copy came from; a moved, replaced or rewritten file is parsed again. */
    private data class ParsedSnapshotsStamp(
        val path: String,
        val lastModified: Long,
        val length: Long,
    ) {
        companion object {
            fun of(file: File) = ParsedSnapshotsStamp(file.absolutePath, file.lastModified(), file.length())
        }
    }

    private class ParsedSnapshots(
        val stamp: ParsedSnapshotsStamp,
        val snapshots: List<WeatherForecast>,
    )

    private data class WeatherForecastSnapshotIndex(
        @field:SerializedName(value = "snapshots", alternate = ["a"])
        val snapshots: List<WeatherForecast> = emptyList(),
    )

    private data class WeatherForecastStoreKey(
        val latitudeBucket: Int,
        val longitudeBucket: Int,
        val elevationBucket: Int?,
    ) {
        companion object {
            fun from(location: WeatherForecastLocation): WeatherForecastStoreKey =
                WeatherForecastStoreKey(
                    latitudeBucket = (location.latitude * CACHE_COORDINATE_SCALE).toInt(),
                    longitudeBucket = (location.longitude * CACHE_COORDINATE_SCALE).toInt(),
                    elevationBucket = location.elevationMeters?.toInt(),
                )
        }
    }

    private companion object {
        val sharedMutex = Mutex()

        /** Guarded by [sharedMutex]. */
        var parsedSnapshots: SoftReference<ParsedSnapshots>? = null

        /** File work runs on the IO dispatcher, never the caller's (often main) thread. */
        suspend fun <T> locked(op: () -> T): T = withContext(Dispatchers.IO) { sharedMutex.withLock { op() } }

        fun remember(
            stamp: ParsedSnapshotsStamp,
            snapshots: List<WeatherForecast>,
        ) {
            parsedSnapshots = SoftReference(ParsedSnapshots(stamp, snapshots))
        }

        // v1 was written by a release that did not preserve Gson's generic type metadata.
        // Starting a new local cache avoids repeatedly reading an incompatible historical snapshot.
        const val STORE_FILE_NAME = "snapshots-v2.json"
        const val CACHE_COORDINATE_SCALE = 1_000.0
        const val MAX_SNAPSHOTS_PER_LOCATION = 12
        const val MAX_TOTAL_SNAPSHOTS = 96
    }
}
