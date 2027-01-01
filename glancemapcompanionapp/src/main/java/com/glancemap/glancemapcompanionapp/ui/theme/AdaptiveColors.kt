package com.glancemap.glancemapcompanionapp.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

// Colours with a meaning of their own that Material has no role for, readable on the surfaces of both themes.

private val ColorScheme.isDark: Boolean get() = surface.luminance() < 0.5f

/** Text for something that worked or is reachable, such as a connected watch. */
internal val ColorScheme.success: Color get() = if (isDark) Color(0xFF81C784) else Color(0xFF236B29)

/** Faint fill behind [success] text. */
internal val ColorScheme.successContainer: Color get() = success.copy(alpha = 0.1f)

/** The map mode button's icon while the phone's GPS is off. */
internal val ColorScheme.gpsOff: Color get() = if (isDark) Color(0xFFFF8A80) else Color(0xFFD32F2F)

/** The 0 degree line and its label on the Activity graph. */
internal val ColorScheme.freezingLevel: Color get() = if (isDark) Color(0xFF85B7EB) else Color(0xFF185FA5)

/** Shading behind the hours after sunset: navy darkens a light graph, a lighter indigo shows on a dark one. */
internal val ColorScheme.nightShade: Color
    get() = if (isDark) Color(0xFF7C8CD8).copy(alpha = .28f) else Color(0xFF1B2547).copy(alpha = .32f)
