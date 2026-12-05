package com.glancemap.glancemapcompanionapp.library

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiIcon
import com.glancemap.glancemapcompanionapp.map.poi.phoneMapPoiBadgeBitmap

/** "My creation" before the first saved place: says what goes there and opens Add POI. */
@Composable
internal fun LibraryMyCreationEmptyRow(onAdd: () -> Unit) {
    OutlinedCard(onClick = onAdd, modifier = Modifier.fillMaxWidth().testTag("library-poi-my-creation-empty")) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            LibraryPoiTypeBadge(PhoneMapPoiIcon.CUSTOM, 28.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.library_poi_my_creation_empty),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    stringResource(R.string.library_poi_my_creation_empty_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.map_tool_shortcut_add_poi))
        }
    }
}

/** The same coloured badge the map draws for this icon, so a list row matches its marker. */
@Composable
internal fun LibraryPoiTypeBadge(
    icon: PhoneMapPoiIcon,
    size: Dp,
) {
    val context = LocalContext.current
    val sizePx = with(LocalDensity.current) { size.roundToPx() }
    val bitmap =
        remember(icon, sizePx) {
            libraryPoiBadgeCache.getOrPut(icon to sizePx) {
                context.phoneMapPoiBadgeBitmap(icon, sizePx).asImageBitmap()
            }
        }
    Image(bitmap, contentDescription = null, modifier = Modifier.size(size))
}

/** Decoding a badge's SVG once per icon and size keeps long POI lists smooth; the UI thread owns it. */
private val libraryPoiBadgeCache = mutableMapOf<Pair<PhoneMapPoiIcon, Int>, ImageBitmap>()
