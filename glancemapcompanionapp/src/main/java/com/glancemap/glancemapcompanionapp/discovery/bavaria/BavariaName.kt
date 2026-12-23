package com.glancemap.glancemapcompanionapp.discovery.bavaria

import com.glancemap.glancemapcompanionapp.discovery.TrailSign
import com.glancemap.glancemapcompanionapp.discovery.TrailSignColor

/** What a published name says: the trail's own name, and its sign where the name spells that out. */
internal class BavariaName(
    val title: String,
    val sign: TrailSign?,
)

/**
 * Many trails are named after their sign, "weiß auf rot W2 (Achrundweg)", or only have its number, "642". The sign is
 * read only when it is a number or a short code; symbols such as "Kreuz" cannot be drawn, so those names stay whole.
 */
internal fun bavariaName(name: String): BavariaName {
    val parts = namePattern.matchEntire(name)
    val colors = parts?.let { listOf(it.groupValues[1], it.groupValues[2]).filter(String::isNotEmpty) }.orEmpty()
    val known = colors.mapNotNull(signColors::get)
    if (parts == null || known.size != colors.size) return BavariaName(name, null)
    val code = parts.groupValues[3]
    val sign = TrailSign(code, background = known.getOrNull(1), text = known.getOrNull(0))
    return BavariaName(parts.groupValues[4].ifBlank { code }, sign)
}

/** "text colour auf background colour", then the code, then the name in brackets. */
private val namePattern = Regex("(?:(\\p{Ll}+) auf (\\p{Ll}+) )?(\\p{Lu}{0,3} ?[0-9]{1,3}\\p{Ll}?)(?: \\((.+)\\))?")

private val signColors =
    mapOf(
        "blau" to TrailSignColor.BLUE,
        "braun" to TrailSignColor.BROWN,
        "gelb" to TrailSignColor.YELLOW,
        "grau" to TrailSignColor.GRAY,
        "grün" to TrailSignColor.GREEN,
        "orange" to TrailSignColor.ORANGE,
        "rot" to TrailSignColor.RED,
        "schwarz" to TrailSignColor.BLACK,
        "violett" to TrailSignColor.PURPLE,
        "weiß" to TrailSignColor.WHITE,
    )
