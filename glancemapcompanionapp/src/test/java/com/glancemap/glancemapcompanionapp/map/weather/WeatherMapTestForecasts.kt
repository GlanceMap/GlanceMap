package com.glancemap.glancemapcompanionapp.map.weather

internal const val TEST_START_SECONDS = 1_798_110_000L

internal fun testGrid(
    rows: Int = 6,
    columns: Int = 8,
    step: Double = 0.02,
): WeatherMapGrid = WeatherMapGrid(47.0, 11.0, step, step, rows, columns)

/** A forecast whose value at each frame, row and column is chosen by [condition], in mm/h. */
internal fun testForecast(
    grid: WeatherMapGrid = testGrid(),
    frames: Int = 4,
    fetchedAtEpochMillis: Long = 1_000L,
    condition: (frame: Int, row: Int, column: Int) -> WeatherMapCondition,
): WeatherMapForecast {
    val values =
        (0 until frames).flatMap { frame ->
            (0 until grid.size).map { condition(frame, it / grid.columns, it % grid.columns) }
        }
    return WeatherMapForecast(
        grid = grid,
        fetchedAtEpochMillis = fetchedAtEpochMillis,
        firstStampEpochSeconds = TEST_START_SECONDS + WEATHER_MAP_QUARTER_SECONDS,
        stepSeconds = WEATHER_MAP_QUARTER_SECONDS,
        values =
            WeatherMapValues(
                rates = FloatArray(values.size) { values[it].millimetersPerHour.toFloat() },
                kinds = ByteArray(values.size) { values[it].kind?.ordinal?.toByte() ?: WeatherMapValues.NO_KIND },
            ),
    )
}

internal fun rain(millimetersPerHour: Double) = WeatherMapCondition(WeatherMapKind.RAIN, millimetersPerHour)

internal fun snow(millimetersPerHour: Double) = WeatherMapCondition(WeatherMapKind.SNOW, millimetersPerHour)
