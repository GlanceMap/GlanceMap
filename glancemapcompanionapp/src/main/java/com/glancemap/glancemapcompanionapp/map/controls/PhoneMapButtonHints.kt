package com.glancemap.glancemapcompanionapp.map.controls

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdsClick
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Swipe
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.overlays.LocalPhoneMapTopOverlays
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapCardStyle
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapFloatingCard
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapHintHeader
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapHintRow
import com.glancemap.glancemapcompanionapp.map.popups.phoneMapResultCardPlacement
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import kotlinx.coroutines.flow.first

/** A long press that nothing on screen shows, on a map button or on the map, and the texts that explain it once. */
internal enum class PhoneMapButtonHint(
    val seenKey: String,
    val icon: ImageVector,
    @param:StringRes val title: Int,
    @param:StringRes val hold: Int,
    @param:StringRes val tap: Int? = null,
    @param:StringRes val slide: Int? = null,
) {
    CENTER(
        "center_seen",
        Icons.Filled.MyLocation,
        R.string.map_button_hint_center_title,
        R.string.map_button_hint_center_hold,
        tap = R.string.map_button_hint_center_tap,
    ),
    FULLSCREEN(
        "fullscreen_seen",
        Icons.Filled.FullscreenExit,
        R.string.map_button_hint_fullscreen_title,
        R.string.map_button_hint_fullscreen_hold,
        tap = R.string.map_button_hint_fullscreen_tap,
    ),
    MAGNIFIER(
        "magnifier_seen",
        Icons.Filled.ZoomIn,
        R.string.map_layer_quick_magnifier,
        R.string.map_button_hint_magnifier_hold,
        slide = R.string.map_button_hint_magnifier_slide,
    ),
}

internal class PhoneMapButtonHintStore(
    private val preferences: SharedPreferences,
) {
    fun seen(hint: PhoneMapButtonHint): Boolean = preferences.getBoolean(hint.seenKey, false)

    fun markSeen(hint: PhoneMapButtonHint) = preferences.edit().putBoolean(hint.seenKey, true).apply()
}

/** Which button hint is open. Each is shown until it was closed once, or its long press was used. */
@Stable
internal class PhoneMapButtonHintsState(
    private val seen: (PhoneMapButtonHint) -> Boolean,
    private val markSeen: (PhoneMapButtonHint) -> Unit,
) {
    var open by mutableStateOf<PhoneMapButtonHint?>(null)
        private set

    /** Opens [hint] unless it is done with; with another card in its place it waits for the next occasion. */
    fun offer(
        hint: PhoneMapButtonHint,
        otherCardOpen: Boolean,
    ) {
        if (open == null && !otherCardOpen && !seen(hint)) open = hint
    }

    /** Got it, or the hint no longer applies: it does not come back. */
    fun close(hint: PhoneMapButtonHint) {
        if (open != hint) return
        markSeen(hint)
        open = null
    }

    /** The long press is on, so whoever set it knows it. */
    fun longPressUsed(hint: PhoneMapButtonHint) {
        if (!seen(hint)) markSeen(hint)
        if (open == hint) open = null
    }
}

@Composable
internal fun rememberPhoneMapButtonHints(): PhoneMapButtonHintsState {
    val context = LocalContext.current
    return remember(context) {
        val store =
            PhoneMapButtonHintStore(
                context.applicationContext.getSharedPreferences("phone_map_button_hints", Context.MODE_PRIVATE),
            )
        PhoneMapButtonHintsState(store::seen, store::markSeen)
    }
}

/**
 * The open hint's card, in the place and style of the Measure hint. The centre button offers its hint on a tap;
 * the full-screen button's opens here, the first time full screen is entered, and the magnifier's when its shortcut
 * is first switched on, as soon as no other card is in its place.
 */
@Composable
internal fun BoxScope.PhoneMapButtonHints(
    hints: PhoneMapButtonHintsState,
    mapSettings: PhoneMapSettings,
    fullscreen: PhoneMapFullscreenState?,
) {
    val topCards = LocalPhoneMapTopOverlays.current
    val fullscreenActive = fullscreen?.active == true
    val autoFullscreenOn = fullscreen?.autoOn == true
    val autoCenterOn = mapSettings.autoRecenterEnabled
    LaunchedEffect(hints, mapSettings.magnifierEnabled) {
        if (mapSettings.magnifierEnabled) {
            snapshotFlow { topCards.lowestBottomPx == null && hints.open == null }.first { free -> free }
            hints.offer(PhoneMapButtonHint.MAGNIFIER, otherCardOpen = false)
        } else {
            hints.close(PhoneMapButtonHint.MAGNIFIER)
        }
    }
    LaunchedEffect(hints, autoCenterOn) {
        if (autoCenterOn) hints.longPressUsed(PhoneMapButtonHint.CENTER)
    }
    LaunchedEffect(hints, fullscreenActive, autoFullscreenOn) {
        when {
            autoFullscreenOn -> hints.longPressUsed(PhoneMapButtonHint.FULLSCREEN)
            fullscreenActive -> hints.offer(PhoneMapButtonHint.FULLSCREEN, topCards.lowestBottomPx != null)
            else -> hints.close(PhoneMapButtonHint.FULLSCREEN)
        }
    }
    hints.open?.let { hint -> PhoneMapButtonHintCard(hint, onDismiss = { hints.close(hint) }) }
}

@Composable
private fun BoxScope.PhoneMapButtonHintCard(
    hint: PhoneMapButtonHint,
    onDismiss: () -> Unit,
) {
    PhoneMapFloatingCard(
        alignment = Alignment.TopCenter,
        modifier = Modifier.phoneMapResultCardPlacement().testTag("map-button-hint"),
        style = PhoneMapCardStyle(verticalSpacing = 8, contentPadding = 12),
    ) {
        PhoneMapHintHeader(hint.title, R.string.map_measure_hint_got_it, onDismiss) {
            HintIcon(hint.icon, 22.dp, MaterialTheme.colorScheme.onPrimaryContainer)
        }
        hint.tap?.let { tap ->
            PhoneMapHintRow(R.string.map_button_hint_tap, tap) {
                HintIcon(Icons.Filled.AdsClick, 20.dp, MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        PhoneMapHintRow(R.string.map_button_hint_hold, hint.hold) {
            HintIcon(Icons.Filled.TouchApp, 20.dp, MaterialTheme.colorScheme.onSurfaceVariant)
        }
        hint.slide?.let { slide ->
            PhoneMapHintRow(R.string.map_button_hint_slide, slide) {
                HintIcon(Icons.Filled.Swipe, 20.dp, MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun HintIcon(
    icon: ImageVector,
    size: Dp,
    tint: Color,
) {
    Icon(icon, contentDescription = null, modifier = Modifier.size(size), tint = tint)
}
