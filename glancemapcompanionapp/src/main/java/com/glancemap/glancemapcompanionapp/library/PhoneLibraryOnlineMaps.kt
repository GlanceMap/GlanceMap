package com.glancemap.glancemapcompanionapp.library

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.MapToolsMapsActions
import com.glancemap.glancemapcompanionapp.map.MapToolsMapsState
import com.glancemap.glancemapcompanionapp.map.PhoneMapRendererCatalog
import com.glancemap.glancemapcompanionapp.map.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.PhoneOnlineMapPreviewTiles
import com.glancemap.glancemapcompanionapp.map.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.onlineMapPreviewTile
import com.glancemap.glancemapcompanionapp.map.previewTileUrl

private val ONLINE_PREVIEW_SIZE = 104.dp
private val ONLINE_PREVIEW_SHAPE = RoundedCornerShape(12.dp)

@Composable
internal fun libraryOnlineMapCarousel(
    sources: List<PhoneOnlineMapSource>,
    state: MapToolsMapsState,
    actions: MapToolsMapsActions,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("library-online-carousel"),
        ) {
            items(sources, key = { it.name }) { source ->
                libraryOnlineMapCard(
                    source = source,
                    state = state,
                    selected = state.source == PhoneMapSource.Online && state.selectedOnlineSource == source,
                    onSelect = actions.onSelectOnline,
                )
            }
        }
        Text(
            stringResource(R.string.library_online_previews_attribution),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun libraryOnlineMapCard(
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
            libraryOnlineMapPreview(source, label, state)
            if (selected) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = null,
                    tint = colors.onPrimary,
                    modifier =
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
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

/** One tile around the map's current centre; providers without raster tiles show their initial instead. */
@Composable
private fun libraryOnlineMapPreview(
    source: PhoneOnlineMapSource,
    label: String,
    state: MapToolsMapsState,
) {
    val context = LocalContext.current.applicationContext
    val center = state.previewCenter
    val url =
        PhoneMapRendererCatalog.providerForOnlineSource(source)?.let { provider ->
            provider.previewTileUrl(onlineMapPreviewTile(provider, center.latitude, center.longitude))
        }
    val bitmap by produceState(url?.let(PhoneOnlineMapPreviewTiles::cached), url) {
        if (url != null && value == null) value = PhoneOnlineMapPreviewTiles.load(context, url)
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
