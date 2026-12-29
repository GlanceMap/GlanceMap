package com.glancemap.glancemapcompanionapp.library

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.online.PhoneOnlineMapPreviewTiles
import com.glancemap.glancemapcompanionapp.map.online.onlineMapPreviewTile
import com.glancemap.glancemapcompanionapp.map.online.previewTileUrl
import com.glancemap.glancemapcompanionapp.map.render.PhoneMapRendererCatalog
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsMapsActions
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsMapsState

private val ONLINE_PREVIEW_SIZE = 104.dp
private val ONLINE_PREVIEW_SHAPE = RoundedCornerShape(12.dp)
private val ONLINE_SCROLL_FADE_WIDTH = 48.dp

@Composable
internal fun LibraryOnlineMapCarousel(
    sources: List<PhoneOnlineMapSource>,
    state: MapToolsMapsState,
    actions: MapToolsMapsActions,
) {
    val listState = rememberLazyListState()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box {
            LazyRow(
                state = listState,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().testTag("library-online-carousel"),
            ) {
                items(sources, key = { it.name }) { source ->
                    LibraryOnlineMapCard(
                        source = source,
                        state = state,
                        selected = state.source == PhoneMapSource.Online && state.selectedOnlineSource == source,
                        onSelect = actions.onSelectOnline,
                    )
                }
            }
            // Fades the cut-off card so the row reads as scrollable; gone once the end is reached.
            if (listState.canScrollForward) {
                val background = MaterialTheme.colorScheme.background
                Box(Modifier.matchParentSize(), contentAlignment = Alignment.CenterEnd) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .width(ONLINE_SCROLL_FADE_WIDTH)
                            .background(Brush.horizontalGradient(listOf(Color.Transparent, background))),
                    )
                }
            }
        }
        Text(
            stringResource(R.string.library_online_previews_attribution),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = PREVIEW_CREDIT_SIZE),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LibraryOnlineMapCard(
    source: PhoneOnlineMapSource,
    state: MapToolsMapsState,
    selected: Boolean,
    onSelect: (PhoneOnlineMapSource) -> Unit,
) {
    val enabled = !state.isLoading
    val label = PhoneMapRendererCatalog.onlineSourceLabel(source)
    val colors = MaterialTheme.colorScheme
    Column(
        modifier =
            Modifier
                .width(ONLINE_PREVIEW_SIZE)
                .selectable(selected, enabled, Role.RadioButton) { onSelect(source) }
                .testTag("library-online-${source.name}")
                .alpha(if (enabled) 1f else 0.6f),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            Modifier
                .size(ONLINE_PREVIEW_SIZE)
                .clip(ONLINE_PREVIEW_SHAPE)
                .border(
                    width = if (selected) 3.dp else 1.dp,
                    color = if (selected) colors.primary else colors.outlineVariant,
                    shape = ONLINE_PREVIEW_SHAPE,
                ),
        ) {
            LibraryOnlineMapPreview(source, label, state)
            if (selected) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = null,
                    tint = colors.onPrimary,
                    modifier =
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .size(22.dp)
                            .background(colors.primary, CircleShape)
                            .padding(3.dp),
                )
            }
        }
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = if (selected) colors.primary else colors.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * One tile around the map's current centre. Vector-style providers have no tile image and keep the lettered
 * placeholder: drawing their style here (MapLibre's `MapSnapshotter`) can block the main thread for seconds.
 */
@Composable
private fun LibraryOnlineMapPreview(
    source: PhoneOnlineMapSource,
    label: String,
    state: MapToolsMapsState,
) {
    val context = LocalContext.current.applicationContext
    val provider = PhoneMapRendererCatalog.providerForOnlineSource(source)
    // The map moves in small steps, but the tile at its centre rarely changes.
    val url by remember(provider, state.previewCenter) {
        derivedStateOf {
            val center = state.previewCenter()
            val tile = provider?.let { onlineMapPreviewTile(it, center.latitude, center.longitude) }
            tile?.let { provider.previewTileUrl(it) }
        }
    }
    val bitmap by produceState(url?.let(PhoneOnlineMapPreviewTiles::cached), url) {
        val wanted = url
        if (value == null && wanted != null) value = PhoneOnlineMapPreviewTiles.load(context, wanted)
    }
    val loaded = bitmap
    if (loaded != null) {
        Image(
            loaded.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    } else {
        Box(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                label.take(1),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The preview credit stays readable but quieter than the map names above it. */
private val PREVIEW_CREDIT_SIZE = 10.sp
