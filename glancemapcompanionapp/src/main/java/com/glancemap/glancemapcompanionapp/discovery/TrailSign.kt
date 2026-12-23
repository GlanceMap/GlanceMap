package com.glancemap.glancemapcompanionapp.discovery

import com.google.gson.JsonObject

/** The colours trail signs are painted in. */
internal enum class TrailSignColor(
    val argb: Long,
) {
    BLACK(0xFF1B1B1B),
    BLUE(0xFF1565C0),
    BROWN(0xFF795548),
    GRAY(0xFF9E9E9E),
    GREEN(0xFF2E7D32),
    ORANGE(0xFFEF6C00),
    PURPLE(0xFF7B1FA2),
    RED(0xFFC62828),
    WHITE(0xFFFFFFFF),
    YELLOW(0xFFFFCA28),
}

/** A small likeness of the sign painted along a trail: its number or letters, and its colours. */
internal data class TrailSign(
    val label: String,
    val background: TrailSignColor? = null,
    val text: TrailSignColor? = null,
    /** Painted stripes from top to bottom, such as the white and red of a French GR. */
    val stripes: List<TrailSignColor> = emptyList(),
)

/** The painted text colour, unless it would disappear on the background. */
internal val TrailSign.labelColor: TrailSignColor
    get() {
        val behind = background ?: TrailSignColor.WHITE
        val light = behind in setOf(TrailSignColor.WHITE, TrailSignColor.YELLOW, TrailSignColor.ORANGE)
        return text?.takeIf { it != behind } ?: if (light) TrailSignColor.BLACK else TrailSignColor.WHITE
    }

/**
 * Reads the provider's symbol name, such as `osmc_LOC_yellow_00520057_black`: source, network, background, shapes,
 * the label as UTF-16 hexadecimal, and the label's colour. Unknown parts are left out.
 */
internal fun JsonObject.waymarkedSign(): TrailSign? {
    val symbol = trailText("symbol_id").split('_')
    val parts = symbol.drop(2)
    val labelAt = parts.indexOfFirst { it.matches(signLabelPattern) }
    val shapes = if (labelAt < 0) parts else parts.take(labelAt)
    val background = shapes.firstOrNull()?.signColor()
    val label =
        trailText("ref").ifBlank {
            if (labelAt < 0) "" else parts[labelAt].chunked(4) { it.toString().toInt(16).toChar() }.joinToString("")
        }
    val sign =
        TrailSign(
            // A cut number would be another trail's number.
            label = label.takeIf { it.length <= SIGN_LABEL_LIMIT }.orEmpty(),
            // The numbered signs of Swiss routes are green, which their symbol name leaves out.
            background = background ?: TrailSignColor.GREEN.takeIf { symbol.first() == "swiss" },
            text = if (labelAt < 0) null else parts.getOrNull(labelAt + 1)?.signColor(),
            stripes = shapes.drop(1).mapNotNull { it.signColor() }.take(2),
        )
    return sign.takeUnless { it.label.isBlank() && it.background == null && it.stripes.isEmpty() }
}

private const val SIGN_LABEL_LIMIT = 6
private val signLabelPattern = Regex("([0-9a-f]{4})+")

private fun String.signColor(): TrailSignColor? {
    val name = substringBefore('-').uppercase()
    return TrailSignColor.entries.firstOrNull { it.name == name }
}
