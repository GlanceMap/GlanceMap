package com.glancemap.trailcore.geo

/** The first index whose distance is at least [target], or the size when none is. The distances never fall. */
fun List<Double>.firstIndexAtLeast(target: Double): Int = firstIndexWhere(size) { index -> this[index] >= target }

fun DoubleArray.firstIndexAtLeast(target: Double): Int = firstIndexWhere(size) { index -> this[index] >= target }

/** The first index whose distance is more than [target], or the size when none is. The distances never fall. */
fun List<Double>.firstIndexAbove(target: Double): Int = firstIndexWhere(size) { index -> this[index] > target }

/** Halves the range, so [matches] must stay true from the first index where it is. */
private inline fun firstIndexWhere(
    size: Int,
    matches: (Int) -> Boolean,
): Int {
    var low = 0
    var high = size
    while (low < high) {
        val middle = (low + high) ushr 1
        if (matches(middle)) high = middle else low = middle + 1
    }
    return low
}
