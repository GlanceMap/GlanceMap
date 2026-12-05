package com.glancemap.glancemapcompanionapp.transfer

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** Characters FAT and exFAT volumes (most SD cards) refuse in a file name, plus control characters. */
private val NON_PORTABLE_FILE_NAME_CHARS = Regex("[\\u0000-\\u001F\\\\/:*?\"<>|]")
private val GPX_EXTENSION = Regex("\\.gpx$", RegexOption.IGNORE_CASE)
private val ERRNO_REASON = Regex("\\b(E[A-Z]+) \\(([^)]*)\\)")

/**
 * The on-disk name for a GPX received from the watch. Recording titles carry times ("14:30"), and
 * the phone's data folder may sit on an SD card, whose file system rejects ':' with EINVAL, so the
 * stored name keeps only characters every volume accepts. The route keeps the original title.
 */
internal fun portableGpxFileName(name: String): String {
    val stem =
        name
            .replace(GPX_EXTENSION, "")
            .replace(NON_PORTABLE_FILE_NAME_CHARS, "-")
            .trim()
            .trimEnd('.', ' ')
            .ifBlank { "watch-track" }
    return "$stem.gpx"
}

/**
 * Where a received GPX is kept: [fileName], or `name-2.gpx`, `name-3.gpx`… when another file holds
 * the name. A kept copy with the same content is reused, so a retried recording never piles up copies.
 */
internal fun watchGpxDestination(
    dir: File,
    fileName: String,
    sha256: String,
): File {
    val base = fileName.substringBeforeLast('.', fileName)
    val extension = fileName.substringAfterLast('.', "").let { if (it.isBlank()) "" else ".$it" }
    var candidate = File(dir, fileName)
    var index = 2
    while (candidate.exists() && !candidate.hasSha256(sha256)) {
        candidate = File(dir, "$base-$index$extension")
        index += 1
    }
    return candidate
}

private fun File.hasSha256(sha256: String): Boolean {
    val actual = if (isFile) runCatching { watchGpxSha256() }.getOrNull() else null
    return actual.equals(sha256, ignoreCase = true)
}

internal fun File.watchGpxSha256(): String {
    val digest = MessageDigest.getInstance("SHA-256")
    inputStream().use { input ->
        val buffer = ByteArray(SHA_BUFFER_BYTES)
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            digest.update(buffer, 0, read)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

private const val SHA_BUFFER_BYTES = 64 * 1024

/** Which step of a watch GPX receive failed, for diagnostics. */
internal enum class WatchGpxReceiveStage(
    val label: String,
) {
    REQUEST("request"),
    RECEIVE("receive"),
    VERIFY("verify"),
    STORE("store"),
}

/**
 * The errno part of an I/O failure (for example `EINVAL (Invalid argument)`), without the path,
 * which can hold the recording's name. Null when the message carries no errno.
 */
internal fun watchGpxFailureReason(error: Throwable): String? {
    val match = error.message?.let(ERRNO_REASON::find) ?: return null
    return "${match.groupValues[1]} (${match.groupValues[2]})"
}

/**
 * The failure text for the notification, or null for the generic one. I/O messages hold the app's
 * storage path, so they are left to the diagnostics line, which keeps only their errno.
 */
internal fun watchGpxErrorMessage(error: Throwable): String? =
    when (error) {
        is IOException -> null
        else -> error.localizedMessage?.takeIf(String::isNotBlank)
    }

/** The diagnostics line for a failed receive: no path or file name, which can hold the recording's name. */
internal fun watchGpxExportFailureLine(
    error: Throwable,
    stage: WatchGpxReceiveStage,
    storage: String?,
): String {
    val reason = watchGpxFailureReason(error)?.let { " reason=$it" }.orEmpty()
    return "export failed ${error.javaClass.simpleName} stage=${stage.label} storage=${storage ?: "unknown"}$reason"
}

/**
 * Tells the open watch-activity sheet that a recording it asked for reached the phone but could not
 * be saved, so its row stops waiting at once instead of after the import timeout.
 */
internal object WatchGpxExportFailures {
    private val failed =
        MutableSharedFlow<String>(
            extraBufferCapacity = BUFFERED_FAILURES,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )

    /** Lower-case SHA-256 of each recording the phone failed to save. */
    val failures: SharedFlow<String> = failed.asSharedFlow()

    fun notifyFailed(sha256: String) {
        failed.tryEmit(sha256.lowercase())
    }

    private const val BUFFERED_FAILURES = 16
}
