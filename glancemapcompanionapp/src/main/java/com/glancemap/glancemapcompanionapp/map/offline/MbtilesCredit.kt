package com.glancemap.glancemapcompanionapp.map.offline

import java.net.URI

/**
 * An MBTiles file's own `attribution` as text and web links only. The file can come from anywhere
 * and the credit line renders HTML, so every other tag is dropped and other links become text.
 */
internal fun mbtilesCredit(attribution: String?): String? {
    val source = attribution.orEmpty().take(MAX_CREDIT_SOURCE_LENGTH)
    val output = StringBuilder()
    var linkOpen = false
    var position = 0
    HIDDEN_CONTENT.replace(source, "").let { text ->
        TAG.findAll(text).forEach { tag ->
            output.append(escapedCreditText(text.substring(position, tag.range.first)))
            position = tag.range.last + 1
            val name = tag.groupValues[1].lowercase()
            if (linkOpen && name in setOf("a", "/a")) {
                output.append("</a>")
                linkOpen = false
            }
            val address = if (name == "a") webAddress(tag.value) else null
            if (address != null) {
                output.append("<a href=\"").append(escapePhoneMapAttributionText(address)).append("\">")
                linkOpen = true
            }
            if (name.trim('/') in BREAKING_TAGS) output.append(' ')
        }
        output.append(escapedCreditText(text.substring(position)))
    }
    if (linkOpen) output.append("</a>")
    val credit = output.replace(Regex("\\s+"), " ").trim()
    return credit.takeIf { TAG.replace(it, "").isNotBlank() }
}

private fun webAddress(tag: String): String? {
    val match = HREF.find(tag)
    val address = match?.groupValues?.drop(1)?.firstOrNull(String::isNotEmpty)
    val uri = address?.replace("&amp;", "&")?.let { runCatching { URI(it.trim()) }.getOrNull() }
    return uri?.takeIf { it.scheme?.lowercase() in setOf("http", "https") && !it.host.isNullOrBlank() }?.toString()
}

/** Keeps entities such as `&copy;` and escapes everything else that could be read as markup. */
private fun escapedCreditText(text: String): String =
    text
        .replace(BARE_AMPERSAND, "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

private const val MAX_CREDIT_SOURCE_LENGTH = 2_000
private val TAG = Regex("<(/?[a-zA-Z][a-zA-Z0-9]*)[^>]*>")
private val HIDDEN_CONTENT = Regex("(?is)<(script|style)\\b.*?(</\\1\\s*>|$)|<!--.*?(-->|$)")
private val HREF = Regex("""(?i)\shref\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'>]+))""")
private val BARE_AMPERSAND = Regex("&(?!#?[a-zA-Z0-9]+;)")
private val BREAKING_TAGS = setOf("br", "p", "div", "li")
