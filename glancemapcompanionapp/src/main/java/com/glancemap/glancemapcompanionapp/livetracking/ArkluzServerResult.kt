package com.glancemap.glancemapcompanionapp.livetracking

import java.io.IOException

data class ArkluzServerResult(
    val message: String,
    val responseValue: String? = null,
    val groupAvailable: Boolean = false,
) {
    val viewerPassword: String?
        get() = responseValue

    val dateId: String?
        get() = responseValue
}

internal fun String.toReadableServerMessage(): String =
    replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
        .replace(Regex("</p>|</div>|</li>", RegexOption.IGNORE_CASE), "\n")
        .replace(Regex("<[^>]+>"), " ")
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .lineSequence()
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .joinToString(separator = "\n")
        .replace(Regex("\\s*Go back\\.?\\s*$", RegexOption.IGNORE_CASE), "")
        .trim()

internal fun String.isArkluzError(): Boolean {
    val normalized = lowercase()
    val singleLine = normalized.replace(Regex("\\s+"), " ")
    return normalized.startsWith("error:") ||
        "incorrect password" in normalized ||
        "please specify a group and a password" in singleLine
}

private fun String.toUserFacingServerMessage(): String =
    if (isBlank() || startsWith("OK", ignoreCase = true)) {
        "Server accepted request"
    } else {
        this
    }

internal fun String.toArkluzServerResult(): ArkluzServerResult {
    val lines = lines().map { it.trim() }.filter { it.isNotBlank() }
    val responseValue =
        lines
            .drop(1)
            .firstOrNull()
            ?.takeIf { lines.firstOrNull()?.equals("OK", ignoreCase = true) == true }
    return ArkluzServerResult(
        message = toUserFacingServerMessage(),
        responseValue = responseValue,
        groupAvailable = equals("group available", ignoreCase = true),
    )
}

// Legacy tracking GET accepts successful HTTP responses after execute checks known server errors.
// Do not impose a new response-body contract before Arkluz supplies one.
internal fun String.toArkluzTrackingResult(): ArkluzServerResult = toArkluzServerResult()

internal fun String.toArkluzUploadResult(): ArkluzServerResult {
    val response = trim()
    check(response.equals("OK", ignoreCase = true)) {
        response.ifBlank { "Arkluz did not confirm the upload." }
    }
    // The server only answers OK. The screen shows its own translated confirmation.
    return ArkluzServerResult(message = "")
}

internal fun String.toArkluzSmsSupport(): ArkluzSmsSupport =
    when {
        trim().equals("OK", ignoreCase = true) -> ArkluzSmsSupport.SUPPORTED
        trim().equals("forbidden", ignoreCase = true) -> ArkluzSmsSupport.UNSUPPORTED
        else -> throw IOException("Unexpected SMS support response from Arkluz")
    }
