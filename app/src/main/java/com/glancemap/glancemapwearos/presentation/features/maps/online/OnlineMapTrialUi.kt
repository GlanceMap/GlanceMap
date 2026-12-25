package com.glancemap.glancemapwearos.presentation.features.maps.online

import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.AnchorType
import androidx.wear.compose.foundation.ArcPaddingValues
import androidx.wear.compose.foundation.CurvedDirection
import androidx.wear.compose.foundation.CurvedLayout
import androidx.wear.compose.foundation.CurvedModifier
import androidx.wear.compose.foundation.CurvedTextStyle
import androidx.wear.compose.foundation.background
import androidx.wear.compose.foundation.basicCurvedText
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.padding
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.Text
import com.glancemap.glancemapwearos.BuildConfig
import com.glancemap.glancemapwearos.core.maps.OnlineMap
import com.glancemap.glancemapwearos.core.maps.listedOnlineMaps
import com.glancemap.glancemapwearos.core.maps.onlineMapForRow
import com.glancemap.glancemapwearos.core.maps.onlineMapOf
import com.glancemap.glancemapwearos.presentation.features.settings.SettingsPickerChip
import com.glancemap.glancemapwearos.presentation.ui.CompactIconHitTargetButton
import com.glancemap.glancemapwearos.presentation.ui.cappedFontScale
import kotlinx.coroutines.delay

private const val CREDIT_VISIBLE_MS = 6_000L
private const val CREDIT_END_ANGLE = 110f
private val CREDIT_EDGE = 4.dp
private val CREDIT_LINE = 18.dp

/** As wide as the elevation and routing icons of the other rows. */
private val ARROW_SLOT_WIDTH = 44.dp

/** What the online part of the Maps list shows. */
internal class OnlineMapRows(
    selectedMap: String?,
    shownMap: String?,
    hiddenMapIds: Set<String>,
    lastUsedId: String?,
) {
    val chosen = onlineMapOf(selectedMap)
    val listed = listedOnlineMaps(hiddenMapIds, chosen)
    val rowMap = onlineMapForRow(listed, chosen, lastUsedId)

    /** True while the online map stands in for the chosen map file, whose switch stays on. */
    val standsIn = chosen == null && onlineMapOf(shownMap) != null
}

/**
 * The first row of the Maps list: a switch like any map's, and an arrow that opens the other online maps.
 * Trial builds only, so the texts are not translated.
 */
internal fun ScalingLazyListScope.onlineMapTrialItems(
    rows: OnlineMapRows,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onUse: (OnlineMap) -> Unit,
    onSwitchOff: () -> Unit,
) {
    val rowMap = rows.rowMap
    if (!BuildConfig.WATCH_ONLINE_MAP_TRIAL || rowMap == null) return
    item {
        OnlineMapRow(
            map = rowMap,
            rows = rows,
            expanded = expanded,
            onCheckedChange = { if (it) onUse(rowMap) else onSwitchOff() },
            onExpandedChange = onExpandedChange,
        )
    }
    if (!expanded) return
    items(rows.listed) { map ->
        SettingsPickerChip(
            label = map.displayName,
            secondaryLabel = map.credit.replace('\n', ' '),
            iconImageVector = null,
            selected = map == rows.chosen,
            onClick = {
                onUse(map)
                onExpandedChange(false)
            },
        )
    }
}

@Composable
private fun OnlineMapRow(
    map: OnlineMap,
    rows: OnlineMapRows,
    expanded: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onExpandedChange: (Boolean) -> Unit,
) {
    val status = if (rows.standsIn) "In use outside your maps" else "Online"
    Row(verticalAlignment = Alignment.CenterVertically) {
        SwitchButton(
            modifier = Modifier.weight(1f),
            checked = map == rows.chosen,
            onCheckedChange = onCheckedChange,
            label = { Text(map.displayName, modifier = Modifier.basicMarquee(), maxLines = 1) },
            secondaryLabel = { Text(status, modifier = Modifier.basicMarquee(), maxLines = 1) },
        )
        Box(Modifier.width(ARROW_SLOT_WIDTH), contentAlignment = Alignment.Center) {
            CompactIconHitTargetButton(
                onClick = { onExpandedChange(!expanded) },
                visualSize = 26.dp,
                containerColor = Color.Black.copy(alpha = 0.72f),
                contentColor = Color.White,
            ) {
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Close online maps" else "Choose online map",
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

/** Names the map's makers for a few seconds; the Maps list always shows the same credit. */
@Composable
internal fun OnlineMapCredit(selectedMap: String?) {
    val map = onlineMapOf(selectedMap) ?: return
    if (isFullCreditVisible(map)) cappedFontScale { OnlineMapNote(map.credit, bottom = 44.dp) }
}

/** True for the first seconds that [map] is shown. */
@Composable
private fun isFullCreditVisible(map: OnlineMap): Boolean {
    var visible by remember(map) { mutableStateOf(true) }
    LaunchedEffect(map) {
        delay(CREDIT_VISIBLE_MS)
        visible = false
    }
    return visible
}

/**
 * Keeps the credit of a map that must always show one along the lower left edge, as far from it as the time is.
 * During guidance the distance left has that place, and the credit moves one line further in.
 */
@Composable
internal fun PermanentMapCredit(
    shownMap: String?,
    aboveGuidanceProgress: Boolean,
) {
    val map = onlineMapOf(shownMap)?.takeIf { it.permanentCredit != null } ?: return
    // The full credit names the same makers and needs the room.
    if (isFullCreditVisible(map)) return
    val edge = if (aboveGuidanceProgress) CREDIT_EDGE + CREDIT_LINE else CREDIT_EDGE
    // The credit is English on every watch, and stays small whatever the text size.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        cappedFontScale {
            CurvedLayout(
                modifier = Modifier.fillMaxSize(),
                anchor = CREDIT_END_ANGLE,
                anchorType = AnchorType.End,
                angularDirection = CurvedDirection.Angular.Reversed,
            ) {
                basicCurvedText(
                    text = map.permanentCredit.orEmpty(),
                    style = CurvedTextStyle(color = Color.White, fontSize = 9.sp),
                    modifier =
                        CurvedModifier
                            .padding(ArcPaddingValues(outer = edge))
                            .background(Color.Black.copy(alpha = 0.6f), cap = StrokeCap.Round)
                            .padding(radial = 1.dp, angular = 1.dp),
                )
            }
        }
    }
}

@Composable
internal fun OnlineMapNote(
    text: String,
    bottom: Dp,
) {
    Box(Modifier.fillMaxSize().padding(bottom = bottom), contentAlignment = Alignment.BottomCenter) {
        Text(
            text = text,
            modifier =
                Modifier
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            color = Color.White,
            fontSize = 8.sp,
            lineHeight = 10.sp,
            textAlign = TextAlign.Center,
        )
    }
}
