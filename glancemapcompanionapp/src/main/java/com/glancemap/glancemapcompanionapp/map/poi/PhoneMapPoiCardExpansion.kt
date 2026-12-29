package com.glancemap.glancemapcompanionapp.map.poi

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.LinkInteractionListener
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/**
 * Whether one POI card shows its whole description, and what that description says. A card
 * opens collapsed, exactly as before; a description cut by the two collapsed lines, or one with a
 * source page to open, lets a tap on the card expand it. Empty descriptions never expand.
 */
@Stable
internal class PhoneMapPoiCardExpansion(
    val parts: List<PoiDescriptionPart>,
    val sourceUrl: String?,
) {
    val sourceHost: String? = poiSourceHost(sourceUrl)
    val collapsedText: String = parts.collapsedText()
    var expanded by mutableStateOf(false)

    /** Whether the collapsed two lines cut the text, as last measured. */
    var overflows by mutableStateOf(false)

    val expandable: Boolean get() = parts.isNotEmpty() && (overflows || sourceHost != null)

    fun toggle() {
        expanded = !expanded
    }
}

/** A new POI starts collapsed; back collapses an expanded card before anything else. */
@Composable
internal fun rememberPhoneMapPoiCardExpansion(poi: PhoneMapPoi): PhoneMapPoiCardExpansion {
    val website = poi.details?.website
    val expansion =
        remember(poi.id, poi.description, website) {
            PhoneMapPoiCardExpansion(parsePoiDescription(poi.description), website?.trim())
        }
    BackHandler(enabled = expansion.expanded) { expansion.expanded = false }
    return expansion
}

/** Makes the card body a toggle, and caps the expanded card so the map always shows below it. */
@Composable
internal fun phoneMapPoiCardModifier(expansion: PhoneMapPoiCardExpansion): Modifier {
    val label =
        stringResource(if (expansion.expanded) R.string.map_popup_poi_collapse else R.string.map_popup_poi_expand)
    val maxHeight = phoneMapPoiExpandedMaxHeight()
    if (!expansion.expandable) return Modifier
    return Modifier
        .then(if (expansion.expanded) Modifier.heightIn(max = maxHeight) else Modifier)
        .clickable(
            interactionSource = null,
            indication = null,
            onClickLabel = label,
            role = Role.Button,
            onClick = expansion::toggle,
        )
}

/** Two cut lines when collapsed, as before; the whole text, scrolling inside the card, when expanded. */
@Composable
internal fun ColumnScope.PhoneMapPoiCardDescription(expansion: PhoneMapPoiCardExpansion) {
    val hintColor = MaterialTheme.colorScheme.onSurfaceVariant
    if (!expansion.expanded) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = expansion.collapsedText,
                style = MaterialTheme.typography.bodySmall,
                maxLines = COLLAPSED_LINES,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { layout -> expansion.overflows = layout.hasVisualOverflow },
                modifier = Modifier.weight(1f),
            )
            if (expansion.expandable) {
                Icon(
                    Icons.Filled.ExpandMore,
                    contentDescription = null,
                    tint = hintColor,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        return
    }
    Column(
        modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(text = rememberPoiDescriptionText(expansion.parts), style = MaterialTheme.typography.bodyMedium)
        val host = expansion.sourceHost
        val url = expansion.sourceUrl
        if (host != null && url != null) PhoneMapPoiSourceLink(host, url)
    }
    Icon(
        Icons.Filled.ExpandLess,
        contentDescription = null,
        tint = hintColor,
        modifier = Modifier.align(Alignment.End).size(20.dp),
    )
}

/** "Open on refuges.info": the page the POI was imported from. */
@Composable
private fun PhoneMapPoiSourceLink(
    host: String,
    url: String,
) {
    val uriHandler = LocalUriHandler.current
    TextButton(
        onClick = { uriHandler.openSafely(url) },
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
    ) {
        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(stringResource(R.string.map_popup_poi_source_link, host))
    }
}

@Composable
private fun rememberPoiDescriptionText(parts: List<PoiDescriptionPart>): AnnotatedString {
    val uriHandler = LocalUriHandler.current
    val linkColor = MaterialTheme.colorScheme.primary
    return remember(parts, uriHandler, linkColor) {
        val styles = TextLinkStyles(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))
        buildAnnotatedString {
            parts.forEach { part ->
                when (part) {
                    is PoiDescriptionPart.Text -> append(part.text)
                    is PoiDescriptionPart.Link -> {
                        val open = LinkInteractionListener { uriHandler.openSafely(part.uri) }
                        withLink(LinkAnnotation.Url(part.uri, styles, open)) { append(part.label) }
                    }
                }
            }
        }
    }
}

/** At most 60% of the window between the system bars, so the expanded card never covers the map. */
@Composable
private fun phoneMapPoiExpandedMaxHeight(): Dp {
    val density = LocalDensity.current
    val windowHeight = LocalWindowInfo.current.containerSize.height
    val bars = WindowInsets.systemBars
    val visible = windowHeight - bars.getTop(density) - bars.getBottom(density)
    return with(density) { (visible.coerceAtLeast(0) * EXPANDED_HEIGHT_FRACTION).toDp() }
}

/** Opens a web, phone or email link; a phone without an app for it simply does nothing. */
private fun UriHandler.openSafely(uri: String) {
    runCatching { openUri(uri) }
}

private const val COLLAPSED_LINES = 2
private const val EXPANDED_HEIGHT_FRACTION = 0.6f
