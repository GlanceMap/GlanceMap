package com.glancemap.glancemapcompanionapp.map.poi

import java.net.URI
import java.util.Locale

/** One run of a POI description: plain text, or a tappable link shown as its label. */
internal sealed interface PoiDescriptionPart {
    data class Text(
        val text: String,
    ) : PoiDescriptionPart

    data class Link(
        val label: String,
        /** Only `http`, `https`, `tel` or `mailto`, opened through the normal Android intents. */
        val uri: String,
    ) : PoiDescriptionPart
}

/**
 * Reads an imported POI description as plain text with links. HTML entities are decoded, line
 * breaks kept, BBCode `[url=X]label[/url]` becomes a link named "label", and bare web addresses,
 * phone numbers and email addresses become links. Nothing is ever read as HTML or script: a tag
 * stays literal text, and a link to any other scheme stays its plain label.
 */
internal fun parsePoiDescription(raw: String?): List<PoiDescriptionPart> {
    val text = normalizePoiDescription(raw.orEmpty())
    if (text.isEmpty()) return emptyList()
    val parts = mutableListOf<PoiDescriptionPart>()
    var start = 0
    BBCODE_URL.findAll(text).forEach { match ->
        parts += autoLinkParts(text.substring(start, match.range.first))
        val label = match.groupValues[2].trim()
        val target = match.groups[1]?.value?.trim() ?: label
        parts +=
            if (target.isSafeWebUrl()) {
                PoiDescriptionPart.Link(label = label.ifEmpty { target }, uri = target)
            } else {
                PoiDescriptionPart.Text(label)
            }
        start = match.range.last + 1
    }
    parts += autoLinkParts(text.substring(start))
    return parts.mergeTexts()
}

/** The description on one line, as the collapsed card shows it: links read as their labels. */
internal fun List<PoiDescriptionPart>.collapsedText(): String =
    joinToString("") { part ->
        when (part) {
            is PoiDescriptionPart.Text -> part.text
            is PoiDescriptionPart.Link -> part.label
        }
    }.replace(WHITESPACE_RUN, " ").trim()

/** `https://www.refuges.info/point/1` → `refuges.info`; null for anything but a web address. */
internal fun poiSourceHost(url: String?): String? =
    url
        ?.trim()
        ?.takeIf { it.isSafeWebUrl() }
        ?.let { runCatching { URI(it).host }.getOrNull() }
        ?.lowercase(Locale.ROOT)
        ?.removePrefix("www.")
        ?.takeIf { it.isNotBlank() }

private fun normalizePoiDescription(raw: String): String {
    val decoded =
        decodeHtmlEntities(raw)
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .replace('\u2028', '\n')
            .replace(HTML_LINE_BREAK, "\n")
            .replace(BBCODE_STYLE, "")
    return decoded
        .split('\n')
        .joinToString("\n") { line -> line.replace(HORIZONTAL_SPACE_RUN, " ").trim() }
        .replace(BLANK_LINE_RUN, "\n\n")
        .trim()
}

private fun decodeHtmlEntities(text: String): String =
    HTML_ENTITY.replace(text) { match ->
        val name = match.groupValues[1]
        val codePoint =
            when {
                name.startsWith("#x", ignoreCase = true) -> name.drop(2).toIntOrNull(HEX_RADIX)
                name.startsWith("#") -> name.drop(1).toIntOrNull()
                else -> NAMED_ENTITIES[name.lowercase(Locale.ROOT)]
            }
        codePoint
            ?.takeIf { Character.isValidCodePoint(it) && it != 0 }
            ?.let { String(Character.toChars(it)) }
            ?: match.value
    }

/** Splits plain text into text and the web, phone and email links found in it. */
private fun autoLinkParts(text: String): List<PoiDescriptionPart> {
    val parts = mutableListOf<PoiDescriptionPart>()
    var start = 0
    while (start < text.length) {
        val found = AUTO_LINKERS.mapNotNull { linker -> linker.find(text, start) }.minByOrNull { it.range.first }
        if (found == null) break
        parts += PoiDescriptionPart.Text(text.substring(start, found.range.first))
        parts += found.part
        start = found.range.last + 1
    }
    parts += PoiDescriptionPart.Text(text.substring(start))
    return parts
}

private fun List<PoiDescriptionPart>.mergeTexts(): List<PoiDescriptionPart> {
    val merged = mutableListOf<PoiDescriptionPart>()
    forEach { part ->
        val last = merged.lastOrNull()
        when {
            part is PoiDescriptionPart.Text && part.text.isEmpty() -> Unit
            part is PoiDescriptionPart.Text && last is PoiDescriptionPart.Text ->
                merged[merged.lastIndex] = PoiDescriptionPart.Text(last.text + part.text)
            else -> merged += part
        }
    }
    return merged
}

private fun String.isSafeWebUrl(): Boolean = SAFE_WEB_URL.matches(this)

/** A link found in plain text: where it sits and what it becomes. */
private class FoundLink(
    val range: IntRange,
    val part: PoiDescriptionPart,
)

/** Finds one kind of link from a position, skipping candidates that turn out not to be links. */
private fun interface AutoLinker {
    fun find(
        text: String,
        from: Int,
    ): FoundLink?
}

private val webLinker =
    AutoLinker { text, from ->
        BARE_URL.find(text, from)?.let { match ->
            val url = match.value.trimUrlEnd()
            FoundLink(match.range.first until match.range.first + url.length, PoiDescriptionPart.Link(url, url))
        }
    }

private val emailLinker =
    AutoLinker { text, from ->
        EMAIL.find(text, from)?.let { match ->
            FoundLink(match.range, PoiDescriptionPart.Link(match.value, "mailto:${match.value}"))
        }
    }

/** International numbers (`+376 875 712`) anywhere, and local ones (`04 76 …`) after a phone label. */
private val phoneLinker =
    AutoLinker { text, from ->
        sequenceOf(INTERNATIONAL_PHONE, LABELLED_PHONE)
            .flatMap { regex -> regex.findAll(text, from) }
            .mapNotNull { match ->
                val number = match.groups[PHONE_GROUP] ?: return@mapNotNull null
                phoneUri(number.value)?.let { uri ->
                    FoundLink(number.range, PoiDescriptionPart.Link(number.value, uri))
                }
            }.minByOrNull { it.range.first }
    }

private val AUTO_LINKERS = listOf(webLinker, emailLinker, phoneLinker)

private fun phoneUri(number: String): String? {
    val digits = number.filter(Char::isDigit)
    if (digits.length !in PHONE_DIGITS) return null
    return if (number.startsWith("+")) "tel:+$digits" else "tel:$digits"
}

private fun String.trimUrlEnd(): String {
    var url = trimEnd { it in URL_TRAILING_PUNCTUATION }
    while (url.endsWith(")") && url.count { it == '(' } < url.count { it == ')' }) {
        url = url.dropLast(1).trimEnd { it in URL_TRAILING_PUNCTUATION }
    }
    return url
}

private const val HEX_RADIX = 16

/** The number in both phone patterns (group 1; named groups need Android 8 and later). */
private const val PHONE_GROUP = 1
private val PHONE_DIGITS = 8..15
private const val URL_TRAILING_PUNCTUATION = ".,;:!?'\""

private val NAMED_ENTITIES =
    mapOf(
        "amp" to '&'.code,
        "lt" to '<'.code,
        "gt" to '>'.code,
        "quot" to '"'.code,
        "apos" to '\''.code,
        "nbsp" to ' '.code,
        "rsquo" to '’'.code,
        "lsquo" to '‘'.code,
        "laquo" to '«'.code,
        "raquo" to '»'.code,
        "hellip" to '…'.code,
        "eacute" to 'é'.code,
        "egrave" to 'è'.code,
        "agrave" to 'à'.code,
        "ccedil" to 'ç'.code,
    )

private val HTML_ENTITY = Regex("&(#[0-9]{1,7}|#[xX][0-9a-fA-F]{1,6}|[a-zA-Z]{2,8});")
private val HTML_LINE_BREAK = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)
private val BBCODE_STYLE = Regex("\\[/?[biu]]", RegexOption.IGNORE_CASE)
private val BBCODE_URL =
    Regex("\\[url(?:=([^\\]\\s]+))?](.*?)\\[/url]", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val SAFE_WEB_URL = Regex("https?://[^\\s/?#]+[^\\s]*", RegexOption.IGNORE_CASE)
private val BARE_URL = Regex("https?://[^\\s<>\"\\[\\]]+", RegexOption.IGNORE_CASE)
private val EMAIL = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,}")
private val INTERNATIONAL_PHONE = Regex("(?<![\\w+])(\\+\\d[\\d \\u00A0.()-]{6,}\\d)")
private val LABELLED_PHONE =
    Regex(
        "(?:t[ée]l(?:[ée]phone|[ée]fono|efono|efon)?|phone|portable|mobile|gsm|handy|cell)\\.?\\s*:?\\s*" +
            "(\\(?0\\d[\\d \\u00A0.()/-]{5,}\\d)",
        RegexOption.IGNORE_CASE,
    )
private val WHITESPACE_RUN = Regex("\\s+")
private val HORIZONTAL_SPACE_RUN = Regex("[ \\t\\u000B\\f\\u00A0]+")
private val BLANK_LINE_RUN = Regex("\n{3,}")
