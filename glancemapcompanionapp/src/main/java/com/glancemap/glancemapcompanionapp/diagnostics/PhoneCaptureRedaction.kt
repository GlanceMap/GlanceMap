package com.glancemap.glancemapcompanionapp.diagnostics

import java.util.Locale
import kotlin.math.abs
import kotlin.random.Random

// Capture-safe stand-ins for values that can identify a person or a place. A debug capture is shared, so its
// lines carry none of these; logcat keeps the real values.

private const val NODE_ID_CHARS = 8
private const val HASH_MASK = 0xffff
private const val MAX_EXTENSION_CHARS = 8
private const val MAX_REASON_CHARS = 48
private const val BBOX_PARTS = 4

// Salting per process keeps a reference from being looked up from a list of likely file names.
private val captureSalt = Random.nextInt()

/** The extension and a short reference, so lines about one file still match without naming it. */
internal fun captureFileRef(name: String?): String {
    if (name.isNullOrBlank()) return "na"
    val extension =
        name
            .substringAfterLast('.', missingDelimiterValue = "")
            .lowercase(Locale.US)
            .takeIf { it.length in 1..MAX_EXTENSION_CHARS && it.all(Char::isLetterOrDigit) }
    val reference = "%04x".format(Locale.US, (name.hashCode() * 31 + captureSalt) and HASH_MASK)
    return if (extension == null) "#$reference" else "$extension#$reference"
}

/** The start of a Data Layer node id, as other capture lines already show it, instead of the watch's name. */
internal fun captureWatchRef(nodeId: String?): String = nodeId?.take(NODE_ID_CHARS)?.ifBlank { null } ?: "na"

/** Width x height in degrees of a `minLon,minLat,maxLon,maxLat` box, without where it is. */
internal fun captureBboxSize(bbox: String?): String {
    val parts = bbox?.split(',').orEmpty()
    val values = parts.mapNotNull { part -> part.trim().toDoubleOrNull()?.takeIf(Double::isFinite) }
    if (parts.size != BBOX_PARTS || values.size != BBOX_PARTS) return "na"
    return String.format(Locale.US, "%.2fx%.2fdeg", abs(values[2] - values[0]), abs(values[3] - values[1]))
}

/** The code before the first colon of a result or reason text; the rest can name a file or carry a path. */
internal fun captureReason(text: String?): String =
    text
        ?.substringBefore(':')
        ?.trim()
        ?.take(MAX_REASON_CHARS)
        ?.ifBlank { null } ?: "na"

/** Only the exception's class: messages can carry paths, URIs or file names. */
internal fun captureErrorClass(throwable: Throwable?): String = throwable?.javaClass?.simpleName ?: "na"

private val ERRNO_CODE = Regex("""\bE[A-Z]{2,15}\b""")

/** The errno code (`ENOSPC`, `EACCES`, `EINVAL`…) in an I/O error's message, without the path around it. */
internal fun captureErrno(throwable: Throwable?): String? {
    val message = throwable?.message ?: return null
    return ERRNO_CODE.find(message)?.value
}
