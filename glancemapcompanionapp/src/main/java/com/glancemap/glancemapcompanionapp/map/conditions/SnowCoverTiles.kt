package com.glancemap.glancemapcompanionapp.map.conditions

import okhttp3.Call
import okhttp3.Callback
import okhttp3.Dispatcher
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.net.HttpURLConnection
import java.time.LocalDate
import java.util.concurrent.CompletableFuture

/**
 * Answers the map's requests for snow tiles: downloads the same tile of the last days from both satellites, up to
 * [SNOW_DAYS] days back but no further than needed, and draws what [SnowLookBack] makes of them. A tile takes ten or
 * twenty small downloads (about 200 KB over the Alps), so they run side by side on a client of their own.
 */
internal object SnowCoverTiles : Interceptor {
    private val http by lazy {
        OkHttpClient
            .Builder()
            .dispatcher(Dispatcher().apply { maxRequestsPerHost = PARALLEL_DOWNLOADS })
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                chain.proceed(request.header("User-Agent", "GlanceMapCompanion/1").build())
            }.build()
    }
    private val pictures = recent<String, ByteArray>(KEPT_PICTURES)

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.url.host != SNOW_TILE_HOST) return chain.proceed(request)
        val png = snowTilePath(request.url.encodedPath)?.let { (day, tile) -> tilePng(chain.call(), day, tile) }
        return conditionsTileAnswer(request, png, ANSWER_SECONDS)
    }

    private fun tilePng(
        call: Call,
        newest: LocalDate,
        tile: RadarMapTile,
    ): ByteArray {
        val lookBack = SnowLookBack(tile)
        val days = (0L until SNOW_DAYS).map(newest::minusDays).filter(lookBack::canBeSeenOn)
        for (round in days.chunked(DAYS_PER_ROUND)) {
            if (lookBack.decided) break
            if (call.isCanceled()) throw IOException("Snow tile no longer needed")
            // The last two days can still gain pictures, so they are not kept.
            val waiting =
                round.map { day ->
                    val final = day < newest.minusDays(1)
                    day to snowSatellites.map { picture(snowSourceUrl(it, day, tile), keep = final) }
                }
            waiting.forEach { (day, answers) -> lookBack.add(day, answers.mapNotNull(::await)) }
        }
        return conditionsTilePng(lookBack.colors(), tile.size)
    }

    /** A missing picture must not pass for cloud: without it the tile fails and is asked for again. */
    private fun await(answer: CompletableFuture<ByteArray?>): ByteArray? {
        val picture = runCatching { answer.get() }
        return picture.getOrElse { throw IOException("Snow tile unavailable", it) }
    }

    /** Null when the satellite has no picture for that day. */
    private fun picture(
        url: String,
        keep: Boolean,
    ): CompletableFuture<ByteArray?> {
        synchronized(pictures) { pictures[url] }?.let { return CompletableFuture.completedFuture(it) }
        val answer = CompletableFuture<ByteArray?>()
        http.newCall(Request.Builder().url(url).build()).enqueue(
            object : Callback {
                override fun onFailure(
                    call: Call,
                    e: IOException,
                ) {
                    answer.completeExceptionally(e)
                }

                override fun onResponse(
                    call: Call,
                    response: Response,
                ) {
                    runCatching { response.use(::snowPicture) }
                        .onSuccess { cells ->
                            if (keep && cells != null) synchronized(pictures) { pictures[url] = cells }
                            answer.complete(cells)
                        }.onFailure(answer::completeExceptionally)
                }
            },
        )
        return answer
    }

    private fun snowPicture(response: Response): ByteArray? {
        if (response.code == HttpURLConnection.HTTP_NOT_FOUND) return null
        if (!response.isSuccessful) throw IOException("Snow tile unavailable")
        return readSnowPicture(response.body.bytes())
    }
}

private const val DAYS_PER_ROUND = 5
private const val PARALLEL_DOWNLOADS = 10

/** 64 KB each. They serve a tile that failed half way and is asked for again. */
private const val KEPT_PICTURES = 40

/** Pictures of the current day keep arriving, so MapLibre asks for a tile again after an hour. */
private const val ANSWER_SECONDS = 3_600L
