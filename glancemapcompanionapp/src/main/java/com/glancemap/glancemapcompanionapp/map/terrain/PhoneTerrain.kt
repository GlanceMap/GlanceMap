@file:Suppress("TooManyFunctions") // PhoneElevationRepository keeps its bounded HGT cache helpers together.

package com.glancemap.glancemapcompanionapp.map.terrain

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineDemSource
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettingsPreferences
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorage
import com.glancemap.glancemapcompanionapp.map.storage.portablePhoneFileName
import com.glancemap.glancemapcompanionapp.map.storage.writeSynced
import org.mapsforge.core.model.BoundingBox
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.ShortBuffer
import java.nio.channels.FileChannel
import java.util.LinkedHashMap
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream
import kotlin.math.floor
import kotlin.math.min

/** Phone-owned DEM storage. Files are deliberately imported into private storage before render. */
internal class PhoneElevationStore(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val storage = PhoneOfflineStorage(context)

    val directory: File
        get() = storage.elevationDirectory()

    fun directory(source: PhoneOfflineDemSource): File = File(directory, source.id)

    fun readDirectories(): List<File> {
        val selectedSource = PhoneMapSettingsPreferences(appContext).load().demSource
        // Fine holds no HGT: with it selected, HGT readers (hill shading) prefer Detailed, then Standard.
        val others = PhoneOfflineDemSource.entries.filterNot { source -> source == selectedSource }
        return listOf(directory(selectedSource)) +
            (if (selectedSource == PhoneOfflineDemSource.FINE) others.reversed() else others).map(::directory) +
            directory
    }

    fun hasData(): Boolean = directory.containsPhoneDemFile()

    fun import(
        contentResolver: ContentResolver,
        uris: List<Uri>,
    ): Int {
        if (uris.isEmpty() || (!directory.exists() && !directory.mkdirs())) return 0
        var imported = 0
        uris.forEach { uri ->
            val name = displayName(contentResolver, uri) ?: return@forEach
            if (!name.isPhoneDemFileName()) return@forEach
            val destination = nextDestination(name)
            if (installPhoneDemCopy(destination) { contentResolver.openInputStream(uri) }) imported += 1
        }
        return imported
    }

    private fun displayName(
        contentResolver: ContentResolver,
        uri: Uri,
    ): String? =
        runCatching {
            contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    cursor.getString(index.takeIf { it >= 0 } ?: return@use null)
                } else {
                    null
                }
            }
        }.getOrNull()
            ?: uri.lastPathSegment?.substringAfterLast('/')

    private fun nextDestination(name: String): File {
        val safeName = portablePhoneFileName(File(name).name, fallback = "dem.hgt")
        val base = File(directory, safeName)
        if (!base.exists()) return base
        val stem = safeName.substringBeforeLast('.', safeName)
        val extension = safeName.substringAfterLast('.', "hgt")
        var index = 1
        while (true) {
            val candidate = File(directory, "$stem ($index).$extension")
            if (!candidate.exists()) return candidate
            index += 1
        }
    }
}

/**
 * Copies one elevation file beside [destination] and moves it into place once it is complete, so an import that is
 * interrupted never leaves a cut tile under a name the map reads.
 */
internal fun installPhoneDemCopy(
    destination: File,
    openInputStream: () -> InputStream?,
): Boolean {
    val temporary = File(destination.parentFile, ".${destination.name}.import.part")
    return try {
        val source = openInputStream()
        source?.use { input -> temporary.writeSynced { output -> input.copyTo(output) } }
        source != null && temporary.length() > 0L && temporary.renameTo(destination)
    } catch (_: IOException) {
        false
    } catch (_: SecurityException) {
        false
    } finally {
        temporary.delete()
    }
}

internal fun File.containsPhoneDemFile(): Boolean =
    exists() &&
        isDirectory &&
        walkTopDown()
            .maxDepth(PHONE_DEM_SCAN_MAX_DEPTH)
            .any { file -> file.isFile && file.name.isPhoneDemFileName() && file.length() > 0L }

internal fun String.isPhoneDemFileName(): Boolean {
    val lower = lowercase(Locale.ROOT)
    return lower.endsWith(".hgt") || lower.endsWith(".hgt.gz") || lower.endsWith(".hgt.zip")
}

/** Small bounded HGT reader shared by live elevation and the phone relief overlay. */
internal class PhoneElevationRepository(
    private val demRootDirsProvider: () -> List<File>,
    private val logTileFailures: Boolean = true,
    private val unpackedDirectory: File? = null,
    /** Fine (zoom-12) data, read before the HGT files where it covers a point; null leaves HGT only. */
    private val fine: PhoneFineElevationSource? = null,
) {
    constructor(demRootDirsProvider: () -> List<File>) : this(demRootDirsProvider, true)

    constructor(demRootDirs: List<File>) : this({ demRootDirs }, true)

    /** [includeFine] is for the map's readings, 3D and slope; recording keeps reading the HGT files only. */
    constructor(
        context: Context,
        logTileFailures: Boolean = true,
        includeFine: Boolean = false,
    ) : this(
        { PhoneElevationStore(context).readDirectories() },
        logTileFailures,
        File(context.applicationContext.cacheDir, PHONE_DEM_UNPACKED_DIRECTORY),
        if (includeFine) phoneFineElevation(context) else null,
    )

    @Volatile internal var onTileAccess: ((Boolean, PhoneDemTile?) -> Unit)? = null

    @Volatile internal var onTileFailure: ((String, Throwable) -> Unit)? = null

    private val memoryFailedTiles = mutableSetOf<String>()

    private val demRootDirs: List<File>
        get() = demRootDirsProvider()

    private val tileCache =
        object : LinkedHashMap<String, PhoneDemTile?>(4, 0.75f, true) {
            override fun removeEldestEntry(
                eldest: MutableMap.MutableEntry<String, PhoneDemTile?>?,
            ): Boolean = size > PHONE_DEM_CACHE_ENTRIES
        }

    fun hasData(): Boolean = demRootDirs.any(File::containsPhoneDemFile)

    fun invalidate() {
        synchronized(tileCache) { tileCache.clear() }
        fine?.invalidate()
    }

    fun elevationAt(
        latitude: Double,
        longitude: Double,
    ): Double? = elevationSampleAt(latitude, longitude)?.elevationMeters

    fun elevationSampleAt(
        latitude: Double,
        longitude: Double,
    ): PhoneDemElevationSample? {
        val safeLatitude = latitude.coerceIn(-89.999999, 89.999999)
        val safeLongitude = longitude.coerceIn(-179.999999, 179.999999)
        fine?.elevationAt(safeLatitude, safeLongitude)?.let { return PhoneDemElevationSample(it, PHONE_FINE_DEM_AXIS) }
        val latTile = floor(safeLatitude).toInt()
        val lonTile = floor(safeLongitude).toInt()
        val tile = loadTile(latTile, lonTile, allowFine = false)
        return tile?.let {
            interpolate(it, latTile, lonTile, safeLatitude, safeLongitude)?.let { elevation ->
                PhoneDemElevationSample(elevation, it.axisLength)
            }
        }
    }

    /**
     * The HGT tile, or [PHONE_FINE_DEM_TILE] where Fine data covers the 1° tile (unless [allowFine] is false): its
     * samples are read through [elevationAtUsingTile], which falls back to the HGT file where Fine has no data.
     */
    internal fun loadTile(
        latitudeTile: Int,
        longitudeTile: Int,
        allowFine: Boolean = true,
    ): PhoneDemTile? {
        val fineTile = PHONE_FINE_DEM_TILE.takeIf { allowFine && fine?.coversTile(latitudeTile, longitudeTile) == true }
        val tileId = phoneDemTileId(latitudeTile, longitudeTile)
        synchronized(tileCache) {
            if (fineTile != null || tileCache.containsKey(tileId)) {
                val cached = fineTile ?: tileCache[tileId]
                if (fineTile == null) onTileAccess?.invoke(true, cached)
                return cached
            }
        }
        val loaded =
            runCatching {
                resolveDemFile(tileId)?.let { file -> openDemTile(file, tileId) }
            }.onFailure { error ->
                if (logTileFailures) {
                    Log.w(PHONE_TERRAIN_TAG, "Could not read DEM $tileId", error)
                    PhoneDebugCapture.log(PHONE_TERRAIN_TAG, "WARN DEM read failed ${error.javaClass.simpleName}")
                }
                onTileFailure?.invoke(tileId, error)
            }
        val tile = loaded.getOrNull()
        val outOfMemory = loaded.exceptionOrNull() is OutOfMemoryError
        synchronized(tileCache) {
            if (outOfMemory) {
                // Exhausted memory says nothing about the tile, so free the LRU and leave it readable later.
                tileCache.clear()
                memoryFailedTiles.add(tileId)
            } else {
                memoryFailedTiles.remove(tileId)
                tileCache[tileId] = tile
            }
        }
        if (!outOfMemory) onTileAccess?.invoke(false, tile)
        return tile
    }

    /**
     * Unpacks a compressed tile ahead of [loadTile], so a caller can do the slow part on another thread.
     * A tile covered by Fine is left packed unless [allowFine] is false; a point where Fine has no data unpacks
     * it when read.
     * Returns true only when this call wrote a new unpacked copy.
     */
    internal fun prepareTile(
        latitudeTile: Int,
        longitudeTile: Int,
        allowFine: Boolean = true,
    ): Boolean {
        val directory =
            unpackedDirectory.takeUnless { allowFine && fine?.coversTile(latitudeTile, longitudeTile) == true }
        val tileId = phoneDemTileId(latitudeTile, longitudeTile)
        val loaded = synchronized(tileCache) { tileCache.containsKey(tileId) }
        val source = if (directory == null || loaded) null else resolveDemFile(tileId)
        val compressed = source?.takeIf { it.isCompressedPhoneDem() }
        return when {
            compressed == null || directory == null || phoneUnpackedDemExists(compressed, tileId, directory) -> false
            else ->
                runCatching { phoneUnpackedDemFile(compressed, tileId, directory) != null }
                    .onFailure { error ->
                        if (logTileFailures) {
                            Log.w(PHONE_TERRAIN_TAG, "Could not unpack DEM $tileId", error)
                            PhoneDebugCapture.log(
                                PHONE_TERRAIN_TAG,
                                "WARN DEM unpack failed ${error.javaClass.simpleName}",
                            )
                        }
                    }.getOrDefault(false)
        }
    }

    /** True when a file exists for the tile, without reading it; a cached tile counts only if it loaded. */
    internal fun hasTile(
        latitudeTile: Int,
        longitudeTile: Int,
    ): Boolean {
        if (fine?.coversTile(latitudeTile, longitudeTile) == true) return true
        val tileId = phoneDemTileId(latitudeTile, longitudeTile)
        val cached = synchronized(tileCache) { tileCache[tileId] }
        return cached != null || resolveDemFile(tileId) != null
    }

    internal fun tileExceededMemory(
        latitudeTile: Int,
        longitudeTile: Int,
    ): Boolean = synchronized(tileCache) { phoneDemTileId(latitudeTile, longitudeTile) in memoryFailedTiles }

    internal fun elevationAtUsingTile(
        tile: PhoneDemTile,
        latitudeTile: Int,
        longitudeTile: Int,
        latitude: Double,
        longitude: Double,
    ): Double? =
        if (tile !== PHONE_FINE_DEM_TILE &&
            floor(latitude).toInt() == latitudeTile &&
            floor(longitude).toInt() == longitudeTile
        ) {
            interpolate(tile, latitudeTile, longitudeTile, latitude, longitude)
        } else {
            elevationAt(latitude, longitude)
        }

    /** The Fine height alone, for a reader that took the HGT tile first and found no data there. */
    internal fun fineElevationAt(
        latitude: Double,
        longitude: Double,
    ): Double? = fine?.elevationAt(latitude, longitude)

    private fun resolveDemFile(tileId: String): File? =
        demRootDirs
            .asSequence()
            .flatMap { root -> phoneDemTileCandidates(root, tileId) }
            .firstOrNull { file -> file.isFile && file.length() > 0L }

    /** Plain HGT is memory-mapped so a lookup reads only the pages it touches instead of decoding the whole file. */
    private fun openDemTile(
        file: File,
        tileId: String,
    ): PhoneDemTile? {
        if (!file.isCompressedPhoneDem()) return mapPhoneDemFile(file)
        val unpacked =
            unpackedDirectory?.let { directory ->
                runCatching { phoneUnpackedDemFile(file, tileId, directory) }
                    .onFailure { error ->
                        if (logTileFailures) {
                            Log.w(PHONE_TERRAIN_TAG, "Could not unpack DEM $tileId", error)
                            PhoneDebugCapture.log(
                                PHONE_TERRAIN_TAG,
                                "WARN DEM unpack failed ${error.javaClass.simpleName}",
                            )
                        }
                    }.getOrNull()
            }
        return unpacked?.let(::mapPhoneDemFile)
            ?: openPhoneDemStream(file)?.use(InputStream::readBytes)?.let(::decodeDemBytes)
    }

    private fun decodeDemBytes(bytes: ByteArray): PhoneDemTile? {
        val rowLength = phoneDemRowLength(bytes.size.toLong()) ?: return null
        // HGT is big-endian, so the read bytes are viewed in place rather than copied into a second array.
        return PhoneDemTile(
            axisLength = rowLength - 1,
            rowLength = rowLength,
            samples = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN).asShortBuffer(),
        )
    }

    private fun interpolate(
        tile: PhoneDemTile,
        latitudeTile: Int,
        longitudeTile: Int,
        latitude: Double,
        longitude: Double,
    ): Double? {
        val axis = tile.axisLength
        val row = ((1.0 - (latitude - latitudeTile)) * axis).coerceIn(0.0, axis.toDouble())
        val column = ((longitude - longitudeTile) * axis).coerceIn(0.0, axis.toDouble())
        val row0 = floor(row).toInt().coerceIn(0, axis)
        val column0 = floor(column).toInt().coerceIn(0, axis)
        val row1 = min(axis, row0 + 1)
        val column1 = min(axis, column0 + 1)
        val rowFraction = (row - row0).coerceIn(0.0, 1.0)
        val columnFraction = (column - column0).coerceIn(0.0, 1.0)
        val samples =
            listOf(
                tile.samples.get(row0 * tile.rowLength + column0) to (1.0 - rowFraction) * (1.0 - columnFraction),
                tile.samples.get(row0 * tile.rowLength + column1) to (1.0 - rowFraction) * columnFraction,
                tile.samples.get(row1 * tile.rowLength + column0) to rowFraction * (1.0 - columnFraction),
                tile.samples.get(row1 * tile.rowLength + column1) to rowFraction * columnFraction,
            )
        var value = 0.0
        var weight = 0.0
        samples.forEach { (sample, sampleWeight) ->
            if (sample != PHONE_DEM_VOID_SAMPLE && sampleWeight > 0.0) {
                value += sample.toDouble() * sampleWeight
                weight += sampleWeight
            }
        }
        return value.takeIf { weight > 0.0 }?.let { value / weight }
    }
}

internal data class PhoneDemElevationSample(
    val elevationMeters: Double,
    val axisLen: Int,
)

/** Absolute reads only, so one tile can be sampled from several threads. */
internal class PhoneDemTile(
    val axisLength: Int,
    val rowLength: Int,
    val samples: ShortBuffer,
)

internal fun File.isCompressedPhoneDem(): Boolean {
    val lower = name.lowercase(Locale.ROOT)
    return lower.endsWith(".zip") || lower.endsWith(".gz")
}

internal fun openPhoneDemStream(file: File): InputStream? =
    when {
        file.name.endsWith(".zip", ignoreCase = true) -> {
            val zip = ZipInputStream(FileInputStream(file).buffered())
            val entry =
                runCatching {
                    generateSequence { zip.nextEntry }
                        .firstOrNull { item -> !item.isDirectory && item.name.endsWith(".hgt", ignoreCase = true) }
                }.onFailure { zip.close() }.getOrThrow()
            if (entry == null) zip.close()
            zip.takeIf { entry != null }
        }
        file.name.endsWith(".gz", ignoreCase = true) -> GZIPInputStream(FileInputStream(file).buffered())
        else -> FileInputStream(file).buffered()
    }

internal fun phoneDemRowLength(byteCount: Long): Int? {
    if (byteCount < 8 || byteCount % 2 != 0L || byteCount > Int.MAX_VALUE) return null
    val pointCount = byteCount / 2
    val rowLength = kotlin.math.sqrt(pointCount.toDouble()).toInt()
    return rowLength.takeIf { it >= 2 && it.toLong() * it == pointCount }
}

private fun mapPhoneDemFile(file: File): PhoneDemTile? {
    val length = file.length()
    val rowLength = phoneDemRowLength(length) ?: return null
    // The mapping stays valid after the file is closed and lives outside the Java heap.
    val bytes = RandomAccessFile(file, "r").use { it.channel.map(FileChannel.MapMode.READ_ONLY, 0, length) }
    return PhoneDemTile(rowLength - 1, rowLength, bytes.order(ByteOrder.BIG_ENDIAN).asShortBuffer())
}

internal fun phoneDemTileId(
    latitudeTile: Int,
    longitudeTile: Int,
): String =
    "${if (latitudeTile >= 0) "N" else "S"}${kotlin.math.abs(latitudeTile).toString().padStart(2, '0')}" +
        "${if (longitudeTile >= 0) "E" else "W"}${kotlin.math.abs(longitudeTile).toString().padStart(3, '0')}"

internal fun phoneDemTileIdsForBounds(bounds: BoundingBox): List<String> =
    buildList {
        for (latitude in phoneDemTileRange(bounds.minLatitude, bounds.maxLatitude, -90, 89)) {
            for (longitude in phoneDemTileRange(bounds.minLongitude, bounds.maxLongitude, -180, 179)) {
                add(phoneDemTileId(latitude, longitude))
            }
        }
    }

private fun phoneDemTileRange(
    minimum: Double,
    maximum: Double,
    minimumTile: Int,
    maximumTile: Int,
): IntRange {
    val adjustedMaximum = if (maximum <= minimum) minimum + 1e-9 else maximum
    val firstTile = floor(minimum).toInt().coerceIn(minimumTile, maximumTile)
    val lastTile = floor(Math.nextDown(adjustedMaximum)).toInt().coerceIn(minimumTile, maximumTile)
    return firstTile..lastTile
}

internal fun phoneDemTileCandidates(
    root: File,
    tileId: String,
): Sequence<File> {
    val folder = tileId.substring(0, 3)
    return sequenceOf(
        File(File(root, folder), "$tileId.hgt"),
        File(File(root, folder), "$tileId.hgt.gz"),
        File(File(root, folder), "$tileId.hgt.zip"),
        File(root, "$tileId.hgt"),
        File(root, "$tileId.hgt.gz"),
        File(root, "$tileId.hgt.zip"),
    )
}

private const val PHONE_TERRAIN_TAG = "PhoneTerrain"
private const val PHONE_DEM_SCAN_MAX_DEPTH = 6
private const val PHONE_DEM_CACHE_ENTRIES = 3
internal const val PHONE_DEM_UNPACKED_DIRECTORY = "phone-dem-unpacked"
private const val PHONE_DEM_VOID_SAMPLE: Short = Short.MIN_VALUE
