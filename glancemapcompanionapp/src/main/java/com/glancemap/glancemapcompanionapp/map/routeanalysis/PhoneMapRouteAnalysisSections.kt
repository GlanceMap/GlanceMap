package com.glancemap.glancemapcompanionapp.map.routeanalysis

import java.util.Locale
import kotlin.math.roundToInt

/** A point the route analyser card measures between, in the order used to break ties at the same distance. */
internal enum class PhoneMapRouteAnalysisMark { START, POINT_A, POINT_B, YOU, END }

/** One row of the card: the stretch of track from [from] to [to], which follow each other along the track. */
internal data class PhoneMapRouteAnalysisSection(
    val from: PhoneMapRouteAnalysisMark,
    val to: PhoneMapRouteAnalysisMark,
    val leg: PhoneMapRouteAnalysisLeg,
)

/**
 * The consecutive sections between the start, point A, point B (when set), your position ([youFromStart], when you
 * are on the track) and the end, in track order. Each mark's totals from the start come from the legs the analysis
 * already computed, so the card keeps the existing distance, climb and ETA model.
 */
internal fun phoneMapRouteAnalysisSections(
    analysis: PhoneMapRouteAnalysis,
    youFromStart: PhoneMapRouteAnalysisLeg? = null,
): List<PhoneMapRouteAnalysisSection> {
    val total = analysis.startToA + analysis.aToEnd
    val marks =
        buildList {
            add(PhoneMapRouteAnalysisMark.START to PhoneMapRouteAnalysisLeg(0.0, 0.0, 0.0, 0.0))
            add(PhoneMapRouteAnalysisMark.POINT_A to analysis.startToA)
            analysis.bToEnd?.let { add(PhoneMapRouteAnalysisMark.POINT_B to total - it) }
            youFromStart?.let { add(PhoneMapRouteAnalysisMark.YOU to it) }
            add(PhoneMapRouteAnalysisMark.END to total)
        }.sortedWith(compareBy({ it.second.distanceMeters }, { it.first.ordinal }))
    return marks.zipWithNext { (from, fromLeg), (to, toLeg) ->
        PhoneMapRouteAnalysisSection(from, to, toLeg - fromLeg)
    }
}

/**
 * The row to highlight: the one that starts at your position when you are on the track, otherwise the one between
 * A and B, otherwise A to the end. -1 when there is none.
 */
internal fun phoneMapRouteAnalysisHighlightIndex(sections: List<PhoneMapRouteAnalysisSection>): Int {
    val fromYou = sections.indexOfFirst { it.from == PhoneMapRouteAnalysisMark.YOU }
    val betweenAAndB =
        sections.indexOfFirst {
            setOf(it.from, it.to) == setOf(PhoneMapRouteAnalysisMark.POINT_A, PhoneMapRouteAnalysisMark.POINT_B)
        }
    return when {
        fromYou >= 0 -> fromYou
        betweenAAndB >= 0 -> betweenAAndB
        else -> sections.indexOfFirst { it.from == PhoneMapRouteAnalysisMark.POINT_A }
    }
}

/** The mark's letter, with the localised start and end letters; null for your position, which shows an icon. */
internal fun PhoneMapRouteAnalysisMark.letter(
    start: String,
    end: String,
): String? =
    when (this) {
        PhoneMapRouteAnalysisMark.START -> start
        PhoneMapRouteAnalysisMark.POINT_A -> "A"
        PhoneMapRouteAnalysisMark.POINT_B -> "B"
        PhoneMapRouteAnalysisMark.END -> end
        PhoneMapRouteAnalysisMark.YOU -> null
    }

/** The row's label as text, such as "S → A"; [you] stands for your position (the screen reader text). */
internal fun phoneMapRouteAnalysisSectionLabel(
    section: PhoneMapRouteAnalysisSection,
    start: String,
    end: String,
    you: String,
): String = "${section.from.letter(start, end) ?: you} → ${section.to.letter(start, end) ?: you}"

/** A section's time as h:mm, such as "1:49" or "0:25", so it never wraps. */
internal fun formatPhoneMapRouteAnalysisDuration(seconds: Double): String {
    if (!seconds.isFinite() || seconds < 0.0) return "—"
    val totalMinutes = (seconds / 60.0).roundToInt()
    return String.format(Locale.ROOT, "%d:%02d", totalMinutes / 60, totalMinutes % 60)
}

/** Climb or descent as a bare whole number in metres or feet; the unit is clear from the distance column. */
internal fun formatPhoneMapRouteAnalysisClimb(
    meters: Double,
    isMetric: Boolean,
): String =
    if (meters.isFinite()) {
        (if (isMetric) meters else meters * FEET_PER_METER).roundToInt().toString()
    } else {
        "—"
    }

private operator fun PhoneMapRouteAnalysisLeg.plus(other: PhoneMapRouteAnalysisLeg): PhoneMapRouteAnalysisLeg =
    PhoneMapRouteAnalysisLeg(
        distanceMeters = distanceMeters + other.distanceMeters,
        ascentMeters = ascentMeters + other.ascentMeters,
        descentMeters = descentMeters + other.descentMeters,
        durationSeconds = durationSeconds + other.durationSeconds,
    )

private operator fun PhoneMapRouteAnalysisLeg.minus(other: PhoneMapRouteAnalysisLeg): PhoneMapRouteAnalysisLeg =
    PhoneMapRouteAnalysisLeg(
        distanceMeters = (distanceMeters - other.distanceMeters).coerceAtLeast(0.0),
        ascentMeters = (ascentMeters - other.ascentMeters).coerceAtLeast(0.0),
        descentMeters = (descentMeters - other.descentMeters).coerceAtLeast(0.0),
        durationSeconds = (durationSeconds - other.durationSeconds).coerceAtLeast(0.0),
    )

private const val FEET_PER_METER = 3.28084
