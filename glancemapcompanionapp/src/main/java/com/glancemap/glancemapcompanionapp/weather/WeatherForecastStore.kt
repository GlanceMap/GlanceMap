package com.glancemap.glancemapcompanionapp.weather

import android.content.Context
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorage
import com.glancemap.glancemapcompanionapp.map.weather.WEATHER_MAP_FILE_PREFIX
import com.google.gson.Gson
import com.google.gson.JsonParseException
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

    /** Deletes every saved snapshot, for all locations, and the weather saved for the map. */
    suspend fun clear()
}

/**
 * Every snapshot is its own JSON file, named after its place and fetch time, so finding a place's snapshots
 * only lists the folder, reading the latest parses one file and saving writes one file. Reads and writes run on
 * the IO dispatcher. Parsed snapshots stay in memory (softly, so they can be dropped under memory pressure)
 * while their file is unchanged. All instances share the lock and the parsed copies.
 *
 * The single `snapshots-v2.json` file earlier versions kept every snapshot in is split into snapshot files the
 * first time the store finds it, including one brought in later by a storage move.
 */
internal class FileWeatherForecastStore(
    private val directory: () -> File,
) : WeatherForecastStore {
    constructor(context: Context) : this(PhoneOfflineStorage(context)::weatherDirectory)

    private val gson = Gson()

    override suspend fun latest(location: WeatherForecastLocation): WeatherForecast? =
        locked {
            val key = WeatherForecastStoreKey.from(location)
            snapshotFiles(preparedDirectory()).filter { it.key == key }.firstNotNullOfOrNull(::readSnapshot)
        }

    override suspend fun history(location: WeatherForecastLocation): List<WeatherForecast> =
        locked {
            val key = WeatherForecastStoreKey.from(location)
            snapshotFiles(preparedDirectory()).filter { it.key == key }.mapNotNull(::readSnapshot)
        }

    override suspend fun history(): List<WeatherForecast> =
        locked {
            snapshotFiles(preparedDirectory()).mapNotNull(::readSnapshot)
        }

    override suspend fun record(forecast: WeatherForecast) {
        locked {
            val directory = preparedDirectory()
            writeSnapshot(directory, forecast)
            deleteBeyondLimits(snapshotFiles(directory))
        }
    }

    override suspend fun clear() {
        locked {
            parsedSnapshots.clear()
            val directory = directory()
            File(directory, "$LEGACY_FILE_NAME.tmp").delete()
            val leftovers =
                (listOf(File(directory, LEGACY_FILE_NAME)) + pointFiles(directory) + mapFiles(directory))
                    .filter { file -> file.exists() && !file.delete() }
            check(leftovers.isEmpty()) { "Unable to delete weather history" }
        }
    }

    /** The weather folder, once any legacy single-file history in it is split into snapshot files. */
    private fun preparedDirectory(): File {
        val directory = directory()
        val legacyFile = File(directory, LEGACY_FILE_NAME)
        if (legacyFile.isFile) {
            readLegacySnapshots(legacyFile).forEach { snapshot ->
                if (!SnapshotFile.of(directory, snapshot).file.exists()) writeSnapshot(directory, snapshot)
            }
            deleteBeyondLimits(snapshotFiles(directory))
            legacyFile.delete()
            File(directory, "$LEGACY_FILE_NAME.tmp").delete()
        }
        return directory
    }

    /** Snapshots of the legacy file; a damaged file has none, while a read error leaves it for next time. */
    private fun readLegacySnapshots(legacyFile: File): List<WeatherForecast> =
        try {
            legacyFile.reader().use { reader ->
                gson
                    .fromJson(reader, WeatherForecastSnapshotIndex::class.java)
                    ?.snapshots
                    .orEmpty()
                    .filterNotNull()
                    .filter(::hasDisplayData)
            }
        } catch (_: JsonParseException) {
            emptyList()
        }

    private fun readSnapshot(snapshotFile: SnapshotFile): WeatherForecast? {
        val file = snapshotFile.file
        val stamp = ParsedSnapshotStamp.of(file)
        val parsed = parsedSnapshots[file.absolutePath]?.get()?.takeIf { it.stamp == stamp }
        if (parsed != null) return parsed.snapshot
        val snapshot =
            runCatching { file.reader().use { reader -> gson.fromJson(reader, WeatherForecast::class.java) } }
                .getOrNull()
                ?.takeIf(::hasDisplayData)
        parsedSnapshots[file.absolutePath] = SoftReference(ParsedSnapshot(stamp, snapshot))
        return snapshot
    }

    private fun writeSnapshot(
        directory: File,
        snapshot: WeatherForecast,
    ) {
        directory.mkdirs()
        val file = SnapshotFile.of(directory, snapshot).file
        val temporaryFile = File(directory, "${file.name}.tmp")
        temporaryFile.writer().use { writer -> gson.toJson(snapshot, writer) }
        if (!temporaryFile.renameTo(file)) {
            temporaryFile.copyTo(file, overwrite = true)
            temporaryFile.delete()
        }
        parsedSnapshots[file.absolutePath] = SoftReference(ParsedSnapshot(ParsedSnapshotStamp.of(file), snapshot))
    }

    /** Keeps the newest [MAX_SNAPSHOTS_PER_LOCATION] snapshots of each place and [MAX_TOTAL_SNAPSHOTS] overall. */
    private fun deleteBeyondLimits(newestFirst: List<SnapshotFile>) {
        val keptPerLocation =
            newestFirst
                .groupBy(SnapshotFile::key)
                .values
                .flatMap { snapshots -> snapshots.take(MAX_SNAPSHOTS_PER_LOCATION) }
                .toSet()
        val kept = newestFirst.filter { it in keptPerLocation }.take(MAX_TOTAL_SNAPSHOTS).toSet()
        newestFirst.filterNot { it in kept }.forEach { dropped ->
            dropped.file.delete()
            parsedSnapshots.remove(dropped.file.absolutePath)
        }
    }

    /** The file a parsed copy came from; a replaced or rewritten file is parsed again. */
    private data class ParsedSnapshotStamp(
        val lastModified: Long,
        val length: Long,
    ) {
        companion object {
            fun of(file: File) = ParsedSnapshotStamp(file.lastModified(), file.length())
        }
    }

    private class ParsedSnapshot(
        val stamp: ParsedSnapshotStamp,
        /** Null when the file could not be read as a displayable forecast. */
        val snapshot: WeatherForecast?,
    )

    private data class WeatherForecastSnapshotIndex(
        @field:SerializedName(value = "snapshots", alternate = ["a"])
        val snapshots: List<WeatherForecast?> = emptyList(),
    )

    private companion object {
        val sharedMutex = Mutex()

        /** Parsed snapshot files by absolute path. Guarded by [sharedMutex]. */
        val parsedSnapshots = mutableMapOf<String, SoftReference<ParsedSnapshot>>()

        /** File work runs on the IO dispatcher, never the caller's (often main) thread. */
        suspend fun <T> locked(op: () -> T): T = withContext(Dispatchers.IO) { sharedMutex.withLock { op() } }

        /** The folder's snapshot files, newest first. */
        fun snapshotFiles(directory: File): List<SnapshotFile> =
            directory
                .listFiles()
                .orEmpty()
                .mapNotNull(SnapshotFile::parse)
                .sortedByDescending(SnapshotFile::fetchedAtEpochMillis)

        /** The forecasts drawn on the map ([WEATHER_MAP_FILE_PREFIX]) share this folder and are history too. */
        fun pointFiles(directory: File): List<File> = snapshotFiles(directory).map { it.file }

        fun mapFiles(directory: File): List<File> {
            val files = directory.listFiles().orEmpty()
            return files.filter { it.name.startsWith(WEATHER_MAP_FILE_PREFIX) }
        }

        /** Gson skips Kotlin's null checks, so a damaged snapshot can miss fields the screens need. */
        fun hasDisplayData(snapshot: WeatherForecast?): Boolean {
            val location = snapshot?.location
            val current = snapshot?.current
            val hours = snapshot?.hourly
            val days = snapshot?.daily
            return location?.label?.isNotBlank() == true && current != null && hours != null && days != null
        }

        // v1 was written by a release that did not preserve Gson's generic type metadata; v2 kept every
        // snapshot in this one file.
        const val LEGACY_FILE_NAME = "snapshots-v2.json"
        const val MAX_SNAPSHOTS_PER_LOCATION = 12
        const val MAX_TOTAL_SNAPSHOTS = 96
    }
}

/** A place, to about 100 m: snapshots with the same key share one place's history. */
private data class WeatherForecastStoreKey(
    val latitudeBucket: Int,
    val longitudeBucket: Int,
    val elevationBucket: Int?,
) {
    companion object {
        private const val CACHE_COORDINATE_SCALE = 1_000.0

        fun from(location: WeatherForecastLocation): WeatherForecastStoreKey =
            WeatherForecastStoreKey(
                latitudeBucket = (location.latitude * CACHE_COORDINATE_SCALE).toInt(),
                longitudeBucket = (location.longitude * CACHE_COORDINATE_SCALE).toInt(),
                elevationBucket = location.elevationMeters?.toInt(),
            )
    }
}

/** A snapshot file, `forecast_<lat>_<lon>_<elevation or n>_<fetched at>.json`: one per place and fetch time. */
private data class SnapshotFile(
    val file: File,
    val key: WeatherForecastStoreKey,
    val fetchedAtEpochMillis: Long,
) {
    companion object {
        private val NAME = Regex("""forecast_(-?\d+)_(-?\d+)_(-?\d+|n)_(\d+)\.json""")

        fun of(
            directory: File,
            snapshot: WeatherForecast,
        ): SnapshotFile {
            val key = WeatherForecastStoreKey.from(snapshot.location)
            val elevation = key.elevationBucket?.toString() ?: "n"
            val name =
                "forecast_${key.latitudeBucket}_${key.longitudeBucket}_${elevation}_" +
                    "${snapshot.fetchedAtEpochMillis}.json"
            return SnapshotFile(File(directory, name), key, snapshot.fetchedAtEpochMillis)
        }

        fun parse(file: File): SnapshotFile? {
            val parts = NAME.matchEntire(file.name)?.groupValues ?: return null
            // The pattern only lets digits through; a number too large for its type is not a snapshot file.
            return runCatching {
                val key = WeatherForecastStoreKey(parts[1].toInt(), parts[2].toInt(), parts[3].toIntOrNullUnlessN())
                SnapshotFile(file, key, parts[4].toLong())
            }.getOrNull()
        }

        private fun String.toIntOrNullUnlessN(): Int? = if (this == "n") null else toInt()
    }
}
