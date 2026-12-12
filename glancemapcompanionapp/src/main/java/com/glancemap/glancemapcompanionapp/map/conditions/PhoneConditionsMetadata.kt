package com.glancemap.glancemapcompanionapp.map.conditions

import org.w3c.dom.Document
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.StringReader
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/** Read the latest explicit frame advertised for the selected NWS product. */
internal fun parseNoaaRadarFrame(xml: String): Instant? =
    runCatching {
        val document = parseConditionsXml(xml)
        val layers = document.getElementsByTagNameNS("*", "Layer")
        (0 until layers.length)
            .asSequence()
            .mapNotNull { layers.item(it) as? Element }
            .firstOrNull { layer ->
                layer.directChildren().any { it.localName == "Name" && it.textContent.trim() == "conus_bref_qcd" }
            }?.directChildren()
            ?.firstOrNull { it.localName == "Dimension" && it.getAttribute("name") == "time" }
            ?.textContent
            ?.split(',')
            ?.mapNotNull { runCatching { Instant.parse(it.trim()) }.getOrNull() }
            ?.maxOrNull()
    }.getOrNull()

internal fun parseNasaThermalDay(
    xml: String,
    today: LocalDate,
): LocalDate? =
    runCatching {
        val dimensions = parseConditionsXml(xml).getElementsByTagNameNS("*", "DimensionDomain")
        val domain =
            (0 until dimensions.length)
                .asSequence()
                .mapNotNull { dimensions.item(it) as? Element }
                .firstOrNull { dimension ->
                    dimension.directChildren().any { it.localName == "Identifier" && it.textContent.trim() == "time" }
                }?.directChildren()
                ?.firstOrNull { it.localName == "Domain" }
                ?.textContent
        val latest =
            domain
                ?.split(',')
                ?.mapNotNull { period -> runCatching { LocalDate.parse(period.trim().split('/')[1]) }.getOrNull() }
                ?.maxOrNull()
        usableNasaThermalDay(latest, today)
    }.getOrNull()

internal fun usableNasaThermalDay(
    day: LocalDate?,
    today: LocalDate,
): LocalDate? = day?.takeIf { !it.isAfter(today) && ChronoUnit.DAYS.between(it, today) <= 7 }

private fun parseConditionsXml(xml: String): Document {
    // Android's XML factory does not support JAXP security features; DTDs are unnecessary here.
    require(!xml.contains("<!DOCTYPE", ignoreCase = true))
    val factory = DocumentBuilderFactory.newInstance()
    factory.isNamespaceAware = true
    val builder = factory.newDocumentBuilder()
    builder.setEntityResolver { _, _ -> InputSource(StringReader("")) }
    return builder.parse(InputSource(StringReader(xml)))
}

private fun Element.directChildren(): List<Element> {
    val nodes = childNodes
    return (0 until nodes.length).mapNotNull { nodes.item(it) as? Element }
}

internal fun usableNoaaRadarFrame(
    frame: Instant?,
    now: Instant,
): Instant? = frame?.takeIf { !it.isAfter(now) && Duration.between(it, now) <= Duration.ofMinutes(10) }

internal fun radarPollDelayMillis(
    frame: Instant?,
    now: Instant,
): Long =
    frame
        ?.let {
            Duration
                .between(now, it.plusSeconds(600))
                .toMillis()
                .plus(1)
                .coerceIn(1, 15_000)
        }
        ?: 15_000

internal fun phoneConditionsFrameLabel(
    frame: Instant,
    is24Hour: Boolean,
    locale: Locale,
): String {
    val pattern = if (is24Hour) "yyyy-MM-dd HH:mm:ss" else "yyyy-MM-dd h:mm:ss a"
    return DateTimeFormatter
        .ofPattern(pattern, locale)
        .withZone(ZoneOffset.UTC)
        .format(frame)
}
