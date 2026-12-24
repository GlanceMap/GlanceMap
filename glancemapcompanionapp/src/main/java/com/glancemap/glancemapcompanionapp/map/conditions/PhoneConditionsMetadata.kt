package com.glancemap.glancemapcompanionapp.map.conditions

import org.w3c.dom.Document
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.StringReader
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.xml.parsers.DocumentBuilderFactory

/** Read the latest explicit frame advertised for the selected NWS product. */
internal fun parseNoaaRadarFrame(xml: String): Instant? = parseWmsFrame(xml, "conus_bref_qcd")

/** The latest time a WMS advertises for the layer called [name], from a list of times or of start/end/step ranges. */
internal fun parseWmsFrame(
    xml: String,
    name: String,
): Instant? =
    runCatching {
        val document = parseConditionsXml(xml)
        val layers = document.getElementsByTagNameNS("*", "Layer")
        (0 until layers.length)
            .asSequence()
            .mapNotNull { layers.item(it) as? Element }
            .firstOrNull { layer ->
                layer.directChildren().any { it.localName == "Name" && it.textContent.trim() == name }
            }?.directChildren()
            ?.firstOrNull { it.localName == "Dimension" && it.getAttribute("name") == "time" }
            ?.textContent
            ?.split(',')
            ?.map { period -> period.trim().split('/').let { it.getOrNull(1) ?: it.first() } }
            ?.mapNotNull { runCatching { Instant.parse(it) }.getOrNull() }
            ?.maxOrNull()
    }.getOrNull()

/** The latest day NASA lists for a layer, unless it is too old. */
internal fun parseNasaDay(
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
        usableNasaDay(latest, today)
    }.getOrNull()

internal fun usableNasaDay(
    day: LocalDate?,
    today: LocalDate,
): LocalDate? = day?.takeIf { !it.isAfter(today) && ChronoUnit.DAYS.between(it, today) <= NASA_MAX_DAYS }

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

/** The radar must not pass for current weather when it is older than this. */
internal val NOAA_RADAR_MAX_AGE: Duration = Duration.ofMinutes(10)
internal const val NASA_MAX_DAYS = 7L

internal fun usableNoaaRadarFrame(
    frame: Instant?,
    now: Instant,
): Instant? = frame?.takeIf { !it.isAfter(now) && Duration.between(it, now) <= NOAA_RADAR_MAX_AGE }
