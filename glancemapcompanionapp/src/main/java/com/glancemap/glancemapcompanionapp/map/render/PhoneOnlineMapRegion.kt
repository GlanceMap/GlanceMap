package com.glancemap.glancemapcompanionapp.map.render

/**
 * The regions with maps of their own inside a country, and those maps, the most useful one first. [outline] is a
 * rough border as `latitude,longitude` pairs, simplified from OpenStreetMap to a few kilometres: enough to tell that
 * the phone is there, which the providers' rectangular bounds are not (Bavaria's also holds Stuttgart and Innsbruck).
 */
internal enum class PhoneOnlineMapRegion(
    val maps: List<PhoneOnlineMapSource>,
    outline: String,
) {
    BAVARIA(
        listOf(PhoneOnlineMapSource.BAYERN_TOPO, PhoneOnlineMapSource.BAYERN_ORTHOPHOTO),
        "47.56,10.45 47.40,11.27 47.59,11.64 47.61,12.20 47.70,12.16 47.74,12.26 47.63,12.50 " +
            "47.67,12.78 47.56,12.79 47.46,13.01 47.69,13.08 47.72,12.91 47.85,13.00 48.13,12.76 " +
            "48.32,13.33 48.59,13.51 48.51,13.73 48.77,13.84 49.43,12.66 49.75,12.40 49.92,12.55 " +
            "50.06,12.26 50.42,11.93 50.37,11.52 50.52,11.35 50.48,11.25 50.27,11.25 50.39,10.83 " +
            "50.33,10.71 50.25,10.85 50.20,10.72 50.56,10.11 50.42,9.96 50.42,9.76 50.23,9.66 " +
            "50.24,9.50 50.09,9.51 50.15,9.22 50.05,8.98 49.74,9.15 49.60,9.07 49.65,9.41 " +
            "49.74,9.30 49.79,9.42 49.73,9.80 49.56,9.81 49.51,10.12 49.20,10.12 48.92,10.46 " +
            "48.69,10.50 48.70,10.27 48.52,10.31 48.37,9.97 48.10,10.14 47.68,10.13 47.68,9.84 " +
            "47.54,9.56 47.55,9.97 47.35,10.10 47.38,10.24 47.28,10.17 47.27,10.23 47.38,10.44",
    ),
    CATALONIA(
        listOf(PhoneOnlineMapSource.ICGC_TOPO),
        "40.75,0.16 40.63,0.28 40.52,0.51 40.62,0.60 40.64,0.69 40.64,0.75 40.58,0.59 " +
            "40.56,0.68 40.72,0.88 40.77,0.73 40.79,0.71 40.81,0.70 41.04,0.99 41.05,1.17 " +
            "41.13,1.30 41.13,1.40 41.18,1.51 41.30,2.15 41.35,2.15 41.46,2.27 41.87,3.18 " +
            "41.96,3.23 42.22,3.12 42.32,3.32 42.36,3.16 42.39,3.15 42.44,3.17 42.48,2.95 " +
            "42.33,2.53 42.44,2.26 42.35,2.02 42.45,1.94 42.50,1.73 42.44,1.46 42.72,1.36 " +
            "42.86,0.68 42.75,0.64 42.61,0.77 42.49,0.69 42.32,0.77 42.00,0.66 41.94,0.56 " +
            "41.87,0.61 41.68,0.33 41.54,0.45 41.48,0.34 41.24,0.38 41.13,0.20 40.97,0.29 " +
            "40.82,0.28",
    ),
    PIEDMONT(
        listOf(PhoneOnlineMapSource.PIEDMONT_TOPO),
        "45.11,6.63 45.02,6.75 44.91,6.75 44.82,7.03 44.69,7.08 44.68,6.96 44.53,6.86 " +
            "44.43,6.95 44.36,6.89 44.24,7.01 44.12,7.36 44.18,7.65 44.06,7.71 44.14,7.76 " +
            "44.10,8.01 44.18,8.10 44.30,8.06 44.53,8.25 44.46,8.36 44.58,8.71 44.49,8.79 " +
            "44.56,8.92 44.68,8.93 44.60,9.21 44.75,9.21 45.05,8.90 45.05,8.82 45.01,8.77 " +
            "45.04,8.71 45.02,8.66 45.20,8.52 45.36,8.55 45.29,8.69 45.35,8.76 45.38,8.72 " +
            "45.39,8.84 45.78,8.55 45.90,8.57 46.03,8.73 46.25,8.44 46.46,8.45 46.27,8.09 " +
            "46.15,8.16 45.97,7.88 45.59,7.90 45.58,7.49 45.47,7.22 45.52,7.13 45.45,7.10 " +
            "45.40,7.19 45.24,7.13",
    ),
    SOUTH_TYROL(
        listOf(PhoneOnlineMapSource.SOUTH_TYROL_TOPO),
        "46.68,10.38 46.62,10.49 46.51,10.46 46.44,10.63 46.49,10.76 46.44,11.07 46.51,11.03 " +
            "46.50,11.20 46.34,11.20 46.28,11.14 46.22,11.21 46.30,11.34 46.26,11.40 46.30,11.36 " +
            "46.36,11.48 46.35,11.55 46.50,11.64 46.53,12.00 46.67,12.07 46.59,12.19 46.68,12.48 " +
            "46.78,12.28 46.88,12.27 46.91,12.14 47.01,12.12 47.07,12.24 47.09,12.19 46.97,11.75 " +
            "47.01,11.63 46.97,11.16 46.77,11.02 46.79,10.73 46.82,10.76 46.88,10.67 46.86,10.48",
    ),
    NEW_SOUTH_WALES(
        listOf(PhoneOnlineMapSource.NSW_TOPO),
        "-29.00,141.00 -34.06,141.02 -34.22,141.51 -34.10,142.04 -34.34,142.40 -34.76,142.52 -34.55,142.79 " +
            "-34.79,143.35 -35.19,143.39 -36.12,144.73 -36.07,144.98 -35.85,144.99 -35.80,145.54 -35.99,145.81 " +
            "-35.96,146.50 -36.12,146.94 -35.94,147.40 -36.00,147.91 -36.60,148.22 -36.80,148.11 -37.53,150.03 " +
            "-36.83,150.00 -36.27,150.29 -35.90,150.22 -35.24,150.61 -35.21,150.79 -35.08,150.90 -34.85,150.81 " +
            "-34.33,150.99 -34.02,151.30 -32.91,151.86 -32.48,152.61 -32.14,152.57 -31.49,152.99 -30.94,153.16 " +
            "-30.51,153.09 -30.22,153.32 -29.96,153.32 -29.94,153.45 -29.87,153.33 -29.31,153.40 -28.63,153.70 " +
            "-28.14,153.60 -28.36,153.11 -28.26,152.46 -28.52,151.96 -28.91,152.01 -28.87,151.71 -29.18,151.39 " +
            "-28.74,151.01 -28.54,150.29 -28.57,149.50 -29.00,148.96",
    ),
    ;

    private val latitudes: List<Double>
    private val longitudes: List<Double>

    init {
        val points = outline.split(' ').map { point -> point.split(',').map(String::toDouble) }
        latitudes = points.map { it.first() }
        longitudes = points.map { it.last() }
    }

    /** Counts the border crossings east of the point: an odd number means it is inside. */
    fun contains(
        latitude: Double,
        longitude: Double,
    ): Boolean {
        var inside = false
        var previous = latitudes.lastIndex
        for (index in latitudes.indices) {
            val from = latitudes[previous]
            val to = latitudes[index]
            if ((from > latitude) != (to > latitude)) {
                val along = (latitude - from) / (to - from)
                val crossing = longitudes[previous] + along * (longitudes[index] - longitudes[previous])
                if (longitude < crossing) inside = !inside
            }
            previous = index
        }
        return inside
    }

    companion object {
        fun at(
            latitude: Double,
            longitude: Double,
        ): PhoneOnlineMapRegion? = entries.firstOrNull { it.contains(latitude, longitude) }
    }
}
