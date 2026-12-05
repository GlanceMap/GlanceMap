package com.glancemap.glancemapcompanionapp.map.layers

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.filepicker.CompanionPageHeader
import com.glancemap.glancemapcompanionapp.filepicker.SectionCard
import com.glancemap.glancemapcompanionapp.layout.CompanionAdaptiveSpec
import com.glancemap.glancemapcompanionapp.map.PhoneMapLegendView
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeCatalog

internal data class ThemeLegendLink(
    val label: String,
    val url: String,
)

internal data class ThemeLegendSource(
    val label: String,
    val links: List<ThemeLegendLink>,
)

/** The legend sources and what the Map legend screen has selected, kept while the home screen lives. */
@Stable
internal class PhoneMapLegendState(
    val sources: List<ThemeLegendSource>,
) {
    var selected by mutableStateOf(sources.first())
    var menuOpen by mutableStateOf(false)
}

@Composable
internal fun rememberPhoneMapLegendState(): PhoneMapLegendState {
    val labels =
        ThemeLegendLabels(
            pdf = stringResource(R.string.map_legend_action_open_pdf),
            website = stringResource(R.string.map_legend_action_open_website),
            dayPdf = stringResource(R.string.map_legend_action_open_day_pdf),
            nightPdf = stringResource(R.string.map_legend_action_open_night_pdf),
            discussion = stringResource(R.string.map_legend_action_open_discussion),
        )
    val sources = remember(labels) { phoneThemeLegendSources(labels) }
    return remember(sources) { PhoneMapLegendState(sources) }
}

private data class ThemeLegendLabels(
    val pdf: String,
    val website: String,
    val dayPdf: String,
    val nightPdf: String,
    val discussion: String,
)

private enum class ThemeLegendLinkKind { PDF, WEBSITE, DAY_PDF, NIGHT_PDF, DISCUSSION }

private val phoneThemeLegendTable: List<Pair<String, List<Pair<ThemeLegendLinkKind, String>>>> =
    listOf(
        "Elevate" to
            listOf(
                ThemeLegendLinkKind.PDF to "https://www.openandromaps.org/wp-content/users/tobias/Elevate.pdf",
                ThemeLegendLinkKind.WEBSITE to "https://www.openandromaps.org/en/legend/elevate-mountain-hike-theme",
            ),
        "Elevate Winter" to
            listOf(
                ThemeLegendLinkKind.PDF to "https://www.openandromaps.org/wp-content/users/tobias/Elevate.pdf",
                ThemeLegendLinkKind.WEBSITE to
                    "https://www.senotto.de/Tipps_Tricks/GPS/OAM_Winter/OAM_Elevate_Winter.htm",
            ),
        "Hike, Ride & Sight" to
            listOf(
                ThemeLegendLinkKind.PDF to "http://j.seydoux.free.fr/locus/Hike,%20Ride%20&%20Sight!.pdf",
                ThemeLegendLinkKind.WEBSITE to "http://j.seydoux.free.fr/locus/hrs.html",
            ),
        "Voluntary" to
            listOf(
                ThemeLegendLinkKind.PDF to
                    "https://ftp.gwdg.de/pub/misc/openstreetmap/openandromaps/themes/voluntary/downloads/" +
                    "Voluntary%20Key.pdf",
                ThemeLegendLinkKind.WEBSITE to "https://voluntary.nichesite.org/",
            ),
        "OS Map" to
            listOf(
                ThemeLegendLinkKind.DAY_PDF to
                    "https://drive.google.com/uc?export=download&id=1PE0eBzJnGMbDs9a_V_uhQQa0db5RK-Zs",
                ThemeLegendLinkKind.NIGHT_PDF to
                    "https://drive.google.com/uc?export=download&id=1OwAeuBtYN-XxjGkpOs3SrdYAUwYXDets",
                ThemeLegendLinkKind.DISCUSSION to "https://forum.locusmap.eu/index.php?topic=7000.msg59948#msg59948",
            ),
        "OpenHiking" to
            listOf(ThemeLegendLinkKind.WEBSITE to "https://www.openhiking.eu/en/downloads/mapsforge-maps"),
        "French Kiss" to listOf(ThemeLegendLinkKind.WEBSITE to "https://xctrack.org/AboutMaps.html"),
        "Tiramisu" to
            listOf(
                ThemeLegendLinkKind.PDF to
                    "https://raw.githubusercontent.com/IgorMagellan/Tiramisu/main/Tiramisu_3_Legend.pdf",
                ThemeLegendLinkKind.WEBSITE to "https://github.com/IgorMagellan/Tiramisu",
            ),
        "Mapsforge" to
            listOf(
                ThemeLegendLinkKind.WEBSITE to
                    "https://github.com/mapsforge/mapsforge/tree/master/" +
                    "mapsforge-themes/src/main/resources/assets",
            ),
    )

private fun phoneThemeLegendSources(labels: ThemeLegendLabels): List<ThemeLegendSource> =
    phoneThemeLegendTable.map { (label, links) ->
        ThemeLegendSource(
            label = label,
            links =
                links.map { (kind, url) ->
                    val linkLabel =
                        when (kind) {
                            ThemeLegendLinkKind.PDF -> labels.pdf
                            ThemeLegendLinkKind.WEBSITE -> labels.website
                            ThemeLegendLinkKind.DAY_PDF -> labels.dayPdf
                            ThemeLegendLinkKind.NIGHT_PDF -> labels.nightPdf
                            ThemeLegendLinkKind.DISCUSSION -> labels.discussion
                        }
                    ThemeLegendLink(label = linkLabel, url = url)
                },
        )
    }

/** The Map legend home area: the theme of each map on screen, or a theme picked by hand, and its links. */
@Composable
internal fun PhoneMapLegendDestination(
    adaptive: CompanionAdaptiveSpec,
    legend: PhoneMapLegendState,
    mapLegendViews: List<PhoneMapLegendView>,
    onOpenHelp: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val mapViews =
        mapLegendViews.map { view ->
            val themeLabel = view.themeId?.let { PhoneOfflineThemeCatalog.themeFor(it).label }
            view.label to
                ThemeLegendSource(
                    label = view.sourceLabel,
                    links =
                        legend.sources
                            .firstOrNull { it.label == themeLabel }
                            ?.links
                            .orEmpty(),
                )
        }
    val scrollState = rememberScrollState()
    var selectedViewIndex by rememberSaveable(mapViews) { mutableIntStateOf(0) }
    val effectiveThemeLegend = mapViews.getOrNull(selectedViewIndex)?.second ?: legend.selected

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(adaptive.sectionGap),
    ) {
        CompanionPageHeader(
            adaptive = adaptive,
            title = stringResource(R.string.map_legend_title),
            onBack = onBack,
            onOpenHelp = onOpenHelp,
        )
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(adaptive.sectionGap),
        ) {
            SectionCard(
                title = stringResource(R.string.map_legend_theme_label),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val intro =
                        if (mapViews.isEmpty()) R.string.map_legend_intro else R.string.map_legend_selected_map_intro
                    Text(text = stringResource(intro), style = MaterialTheme.typography.bodySmall)
                    if (mapViews.isNotEmpty()) {
                        MapLegendViewPicker(mapViews, selectedViewIndex) { selectedViewIndex = it }
                        Text(effectiveThemeLegend.label, style = MaterialTheme.typography.titleSmall)
                    } else {
                        MapLegendThemeDropdown(legend)
                    }
                    MapLegendLinks(effectiveThemeLegend) { openCompanionUrl(context, it) }
                }
            }
        }
    }
}

@Composable
private fun MapLegendViewPicker(
    mapViews: List<Pair<String, ThemeLegendSource>>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    if (mapViews.size <= 1) return
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        mapViews.forEachIndexed { index, (label, _) ->
            FilterChip(
                selected = selectedIndex == index,
                onClick = { onSelect(index) },
                label = { Text(label) },
            )
        }
    }
}

@Composable
private fun MapLegendThemeDropdown(legend: PhoneMapLegendState) {
    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { legend.menuOpen = true },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = legend.selected.label,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                imageVector = Icons.Default.UnfoldMore,
                contentDescription = stringResource(R.string.map_legend_select_theme_content_description),
            )
        }
        DropdownMenu(
            expanded = legend.menuOpen,
            onDismissRequest = { legend.menuOpen = false },
        ) {
            legend.sources.forEach { source ->
                DropdownMenuItem(
                    text = { Text(source.label) },
                    onClick = {
                        legend.selected = source
                        legend.menuOpen = false
                    },
                )
            }
        }
    }
}

@Composable
private fun MapLegendLinks(
    legend: ThemeLegendSource,
    onOpenLink: (String) -> Unit,
) {
    if (legend.links.isEmpty()) {
        Text(
            text = stringResource(R.string.map_legend_no_public_link),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        legend.links.forEach { link ->
            OutlinedButton(
                onClick = { onOpenLink(link.url) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(link.label)
            }
        }
    }
}

private fun openCompanionUrl(
    context: Context,
    url: String,
) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }.onFailure { error ->
        Log.w("FilePickerScreen", "Unable to open URL: $url", error)
        Toast.makeText(context, context.getString(R.string.briefing_unable_to_open_link), Toast.LENGTH_SHORT).show()
    }
}
