package com.glancemap.glancemapcompanionapp.map.controls

import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.LocationDisabled
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.overlays.PhoneGpsRingState
import com.glancemap.glancemapcompanionapp.ui.theme.gpsOff
import kotlinx.coroutines.delay

@Composable
// Compose UI functions use uppercase names; the modifier slot is the sixth, conventional parameter.
@Suppress("LongParameterList")
internal fun PhoneMapModeButton(
    mode: PhoneMapMode,
    onClick: () -> Unit,
    autoRecenterEnabled: Boolean,
    onToggleAutoRecenter: () -> Unit,
    modifier: Modifier = Modifier,
    gpsRingState: PhoneGpsRingState = PhoneGpsRingState.GOOD,
) {
    val autoCenterStatus = stringResource(centerLabel(autoRecenterEnabled))
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        PhoneGpsRing(gpsRingState)
        PhoneMapModeButtonSurface(mode, onClick, autoRecenterEnabled, onToggleAutoRecenter, autoCenterStatus)
        // Outside the button's circular clip, on its rim, like the watch's recenter badge.
        if (autoRecenterEnabled) PhoneMapAutoBadge(Modifier.align(Alignment.TopEnd))
    }
}

/** The watch's "A" badge, for auto-center and auto full screen; the button's state description already says it. */
@Composable
internal fun PhoneMapAutoBadge(modifier: Modifier) {
    Box(
        modifier =
            modifier
                .size(16.dp)
                .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape)
                .padding(1.5.dp)
                .background(MaterialTheme.colorScheme.primary, CircleShape)
                .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.map_auto_center_badge),
            color = MaterialTheme.colorScheme.onPrimary,
            // Fixed size so a large font scale cannot overflow the disc.
            fontSize = with(LocalDensity.current) { 9.dp.toSp() },
            lineHeight = with(LocalDensity.current) { 9.dp.toSp() },
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun PhoneMapModeButtonSurface(
    mode: PhoneMapMode,
    onClick: () -> Unit,
    autoRecenterEnabled: Boolean,
    onToggleAutoRecenter: () -> Unit,
    autoCenterStatus: String,
) {
    val context = LocalContext.current
    val interactions = remember { MutableInteractionSource() }
    Surface(
        modifier =
            Modifier
                .phoneMapTouchArea(PHONE_MAP_MODE_LAYOUT_SIZE, PHONE_MAP_MODE_TOUCH_SIZE)
                .combinedClickable(
                    interactionSource = interactions,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                    onLongClick = {
                        onToggleAutoRecenter()
                        Toast.makeText(context, centerLabel(!autoRecenterEnabled), Toast.LENGTH_SHORT).show()
                    },
                    onLongClickLabel =
                        stringResource(
                            if (autoRecenterEnabled) {
                                R.string.map_auto_center_turn_off
                            } else {
                                R.string.map_auto_center_turn_on
                            },
                        ),
                ).semantics { stateDescription = autoCenterStatus }
                .padding((PHONE_MAP_MODE_TOUCH_SIZE - PHONE_MAP_MODE_DISC_SIZE) / 2)
                .clip(CircleShape)
                .indication(interactions, LocalIndication.current),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter =
                    when {
                        mode.isOffline -> rememberVectorPainter(Icons.Filled.LocationDisabled)
                        mode.isDetachedFromLocation -> rememberVectorPainter(Icons.Filled.MyLocation)
                        mode.orientation == PhoneMapOrientation.HEADING_UP ->
                            rememberVectorPainter(
                                Icons.Filled.Explore,
                            )
                        else -> painterResource(R.drawable.map_mode_north_up)
                    },
                contentDescription =
                    stringResource(
                        R.string.map_mode_content_description,
                        stringResource(mode.labelResource()),
                    ),
                tint = if (mode.isOffline) MaterialTheme.colorScheme.gpsOff else LocalContentColor.current,
            )
        }
    }
}

/** The watch's recenter ring: a blue pulse while searching, orange for caution, red when lost or unavailable. */
@Composable
private fun PhoneGpsRing(state: PhoneGpsRingState) {
    if (state == PhoneGpsRingState.GOOD) return
    var pulseOn by remember(state) { mutableStateOf(true) }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(state, lifecycleOwner) {
        pulseOn = true
        if (state != PhoneGpsRingState.SEARCHING) return@LaunchedEffect
        // Pulses only while the map is on screen, like the watch's interactive-screen rule.
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            try {
                while (true) {
                    delay(PHONE_GPS_RING_PULSE_MS)
                    pulseOn = !pulseOn
                }
            } finally {
                pulseOn = true
            }
        }
    }
    val colors = phoneGpsRingColors(state, pulseOn)
    Canvas(modifier = Modifier.size(46.dp)) {
        val strokePx = 2.dp.toPx()
        val radius = size.minDimension / 2f
        drawCircle(color = colors.glow, radius = radius)
        drawCircle(color = colors.ring, radius = radius - strokePx / 2f, style = Stroke(width = strokePx))
    }
}

private data class PhoneGpsRingColors(
    val ring: Color,
    val glow: Color,
)

/** The same colours as the watch's recenter button ring. */
private fun phoneGpsRingColors(
    state: PhoneGpsRingState,
    pulseOn: Boolean,
): PhoneGpsRingColors =
    when (state) {
        PhoneGpsRingState.SEARCHING ->
            PhoneGpsRingColors(
                ring = if (pulseOn) Color(0xFF81D4FA) else Color(0xFF81D4FA).copy(alpha = 0.32f),
                glow = Color(0xFF29B6F6).copy(alpha = if (pulseOn) 0.26f else 0.08f),
            )
        PhoneGpsRingState.CAUTION ->
            PhoneGpsRingColors(Color(0xFFFFB74D).copy(alpha = 0.92f), Color(0xFFFFA726).copy(alpha = 0.16f))
        PhoneGpsRingState.LOST,
        PhoneGpsRingState.UNAVAILABLE,
        -> PhoneGpsRingColors(Color(0xFFEF5350).copy(alpha = 0.95f), Color(0xFFE53935).copy(alpha = 0.18f))
        PhoneGpsRingState.GOOD -> PhoneGpsRingColors(Color.Transparent, Color.Transparent)
    }

@StringRes
private fun centerLabel(on: Boolean): Int =
    if (on) {
        R.string.map_auto_center_enabled
    } else {
        R.string.map_auto_center_disabled
    }

private val PHONE_MAP_MODE_DISC_SIZE = 40.dp

/** The room the button takes in the layout, which its ring and badge are placed in. */
private val PHONE_MAP_MODE_LAYOUT_SIZE = 48.dp

private const val PHONE_GPS_RING_PULSE_MS = 420L
