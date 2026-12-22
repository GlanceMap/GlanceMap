package com.glancemap.glancemapcompanionapp.discovery

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The trail's sign, as it looks on the way; decorative for screen readers, which get the title. */
@Composable
internal fun TrailSignBadge(sign: TrailSign?) {
    val background = sign?.background?.argb?.let(::Color) ?: Color.White
    Box(
        Modifier
            .size(SIGN_SIZE)
            .clip(signShape)
            .background(background)
            .border(1.dp, MaterialTheme.colorScheme.outline, signShape)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        if (sign?.label.isNullOrBlank()) {
            Column {
                sign?.stripes.orEmpty().forEach { stripe ->
                    Box(Modifier.size(width = 22.dp, height = 9.dp).background(Color(stripe.argb)))
                }
            }
        } else {
            Text(
                sign.label,
                color = signTextColor(sign),
                fontSize = if (sign.label.length > SHORT_LABEL) 10.sp else 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}

/** The painted text colour, unless it would disappear on the background. */
private fun signTextColor(sign: TrailSign): Color {
    val background = sign.background ?: TrailSignColor.WHITE
    val text = sign.text?.takeIf { it != background }
    val light = background in setOf(TrailSignColor.WHITE, TrailSignColor.YELLOW, TrailSignColor.ORANGE)
    return Color((text ?: if (light) TrailSignColor.BLACK else TrailSignColor.WHITE).argb)
}

internal val SIGN_SIZE = 36.dp
internal val signShape = RoundedCornerShape(8.dp)
private const val SHORT_LABEL = 3
