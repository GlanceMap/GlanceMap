package com.glancemap.shared.transfer

import java.util.Base64

/**
 * One recording saved on the watch, as the phone lists it before importing.
 *
 * [sha256] is the file's checksum: the phone already keys watch imports on it, so it tells which
 * recordings are not on the phone yet. [earlierSha256s] are the checksums the same recording had before it was
 * renamed on the watch, which rewrites its title. A watch from before this field sends none; a phone from before
 * ignores them.
 */
data class WatchActivityEntry(
    val fileName: String,
    val title: String?,
    val recordedAtEpochMillis: Long,
    val distanceMeters: Double?,
    val durationSeconds: Double?,
    val sizeBytes: Long,
    val sha256: String,
    val earlierSha256s: List<String> = emptyList(),
) {
    init {
        require(fileName.isNotBlank())
        require(recordedAtEpochMillis >= 0L)
        require(distanceMeters == null || (distanceMeters.isFinite() && distanceMeters >= 0.0))
        require(durationSeconds == null || (durationSeconds.isFinite() && durationSeconds >= 0.0))
        require(sizeBytes >= 0L)
        require(sha256.isNotBlank())
    }
}

/** Phone asks the watch for its recordings and tells it whether to send new ones by itself. */
data class WatchActivityListRequest(
    val requestId: String,
    val autoImport: Boolean,
)

/**
 * [routeSha256s] are the checksums of the watch's other GPX files, the planned routes, so the phone can show which
 * of its routes the watch holds. A watch from before this field sends none; a phone from before ignores them.
 */
data class WatchActivityListResult(
    val requestId: String,
    val activities: List<WatchActivityEntry>,
    val routeSha256s: List<String> = emptyList(),
)

/**
 * Line-based wire format for watch activity sync, dependency-free so both apps share it.
 *
 * Phone -> watch [TransferDataLayerContract.PATH_LIST_WATCH_ACTIVITIES]: request id and auto setting.
 * Watch -> phone [TransferDataLayerContract.PATH_LIST_WATCH_ACTIVITIES_RESULT]: one line per recording, then one
 * `route=` line per planned GPX file with its checksum.
 * Phone -> watch [TransferDataLayerContract.PATH_SEND_WATCH_ACTIVITIES]: the file names to send; the watch
 * sends each one over the existing watch GPX export channel.
 */
object WatchActivitySyncCodec {
    /** Keeps the reply well inside a Data Layer message. */
    const val MAX_LISTED_ACTIVITIES = 300

    /** A route line is a checksum only, so this many add about 21 KB to the reply. */
    const val MAX_LISTED_ROUTES = 300

    /**
     * MessageClient refuses payloads over 100 KiB, and the counts alone do not keep a reply below it: file
     * names and titles have no length limit. 300 recordings with long names and 300 routes came to
     * 108,620 bytes. The reply keeps the lines that fit in this many bytes, recordings first, so routes are
     * dropped before any recording. The watch lists its newest files first, so the oldest go first.
     */
    const val MAX_REPLY_BYTES = 96 * 1024

    fun encodeListRequest(request: WatchActivityListRequest): ByteArray =
        encodeLines(
            listOf(
                "id=${encodeText(request.requestId)}",
                "auto=${if (request.autoImport) 1 else 0}",
            ),
        )

    fun decodeListRequest(payload: ByteArray): WatchActivityListRequest? =
        runCatching {
            val values = decodeLines(payload)
            WatchActivityListRequest(
                requestId = values.requiredText("id"),
                autoImport =
                    when (values.singleValue("auto")) {
                        "1" -> true
                        "0" -> false
                        else -> error("Invalid auto.")
                    },
            )
        }.getOrNull()

    fun encodeListResult(result: WatchActivityListResult): ByteArray =
        encodeLines(
            listOf("id=${encodeText(result.requestId)}"),
            optional =
                result.activities
                    .take(MAX_LISTED_ACTIVITIES)
                    .map { "activity=${encodeEntry(it)}" } +
                    result.routeSha256s
                        .map(String::lowercase)
                        .filter(::isSha256)
                        .distinct()
                        .take(MAX_LISTED_ROUTES)
                        .map { "route=$it" },
            maxBytes = MAX_REPLY_BYTES,
        )

    fun decodeListResult(payload: ByteArray): WatchActivityListResult? =
        runCatching {
            val values = decodeLines(payload)
            WatchActivityListResult(
                requestId = values.requiredText("id"),
                activities = values["activity"].orEmpty().mapNotNull(::decodeEntry),
                routeSha256s =
                    values["route"]
                        .orEmpty()
                        .map(String::lowercase)
                        .filter(::isSha256)
                        .distinct(),
            )
        }.getOrNull()

    fun encodeSendRequest(fileNames: List<String>): ByteArray {
        val lines = fileNames.filter(String::isNotBlank).map { "file=${encodeText(it)}" }
        return encodeLines(lines)
    }

    fun decodeSendRequest(payload: ByteArray): List<String>? =
        runCatching {
            decodeLines(payload)["file"]
                .orEmpty()
                .mapNotNull(::decodeText)
                .distinct()
        }.getOrNull()
}

private const val FIELD_SEPARATOR = "\t"
private const val ENTRY_FIELDS = 7
private const val CHECKSUM_SEPARATOR = ","
private const val CURRENT_VERSION = 1
private val SUPPORTED_VERSIONS = setOf(CURRENT_VERSION)

private fun encodeEntry(entry: WatchActivityEntry): String =
    listOfNotNull(
        encodeText(entry.fileName),
        encodeText(entry.title),
        entry.recordedAtEpochMillis.toString(),
        entry.distanceMeters?.toString().orEmpty(),
        entry.durationSeconds?.toString().orEmpty(),
        entry.sizeBytes.toString(),
        entry.sha256.lowercase(),
        entry.earlierSha256s.takeIf { it.isNotEmpty() }?.joinToString(CHECKSUM_SEPARATOR),
    ).joinToString(FIELD_SEPARATOR)

/** A malformed row is skipped so one bad file does not hide the rest. */
private fun decodeEntry(encoded: String): WatchActivityEntry? =
    runCatching {
        val fields = encoded.split(FIELD_SEPARATOR)
        require(fields.size >= ENTRY_FIELDS)
        WatchActivityEntry(
            fileName = decodeText(fields[0]) ?: error("Missing file name."),
            title = decodeText(fields[1]),
            recordedAtEpochMillis = fields[2].toLong(),
            distanceMeters = fields[3].takeIf(String::isNotBlank)?.toDouble(),
            durationSeconds = fields[4].takeIf(String::isNotBlank)?.toDouble(),
            sizeBytes = fields[5].toLong(),
            sha256 = fields[6].lowercase(),
            earlierSha256s =
                fields
                    .getOrNull(ENTRY_FIELDS)
                    .orEmpty()
                    .lowercase()
                    .split(CHECKSUM_SEPARATOR)
                    .filter(::isSha256),
        )
    }.getOrNull()

private val SHA256_HEX = Regex("[0-9a-f]{64}")

private fun isSha256(value: String): Boolean = SHA256_HEX.matches(value)

private fun encodeLines(entries: List<String>): ByteArray =
    (listOf("version=$CURRENT_VERSION") + entries)
        .joinToString("\n")
        .toByteArray(Charsets.UTF_8)

/** [entries], then as many of [optional], in order, as keep the payload within [maxBytes]. */
private fun encodeLines(
    entries: List<String>,
    optional: List<String>,
    maxBytes: Int,
): ByteArray {
    val lines = listOf("version=$CURRENT_VERSION") + entries
    // Every line after the first adds its separator.
    var size = lines.sumOf { it.toByteArray(Charsets.UTF_8).size } + lines.size - 1
    val kept =
        optional.takeWhile { line ->
            size += line.toByteArray(Charsets.UTF_8).size + 1
            size <= maxBytes
        }
    return encodeLines(entries + kept)
}

private fun decodeLines(payload: ByteArray): Map<String, List<String>> {
    val values =
        String(payload, Charsets.UTF_8)
            .lineSequence()
            .filter { '=' in it }
            .groupBy({ it.substringBefore('=') }, { it.substringAfter('=') })
    require(values["version"]?.singleOrNull()?.toIntOrNull() in SUPPORTED_VERSIONS)
    return values
}

private fun Map<String, List<String>>.singleValue(key: String): String? = get(key)?.singleOrNull()

private fun Map<String, List<String>>.requiredText(key: String): String {
    val text = singleValue(key)?.let(::decodeText)
    return text ?: error("Missing $key.")
}

private fun encodeText(value: String?): String =
    value
        ?.takeIf(String::isNotBlank)
        ?.toByteArray(Charsets.UTF_8)
        ?.let { bytes -> Base64.getUrlEncoder().withoutPadding().encodeToString(bytes) }
        .orEmpty()

private fun decodeText(encoded: String): String? =
    encoded
        .takeIf(String::isNotBlank)
        ?.let { String(Base64.getUrlDecoder().decode(it), Charsets.UTF_8) }
        ?.takeIf(String::isNotBlank)
