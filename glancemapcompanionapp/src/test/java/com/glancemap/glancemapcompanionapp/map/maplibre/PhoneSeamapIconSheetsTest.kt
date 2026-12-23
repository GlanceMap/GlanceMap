package com.glancemap.glancemapcompanionapp.map.maplibre

import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneSeamapIconSheetsTest {
    @Test
    fun theIconSheetIsKeptForADayWithItsContentAndTagUnchanged() {
        listOf("png", "json").forEach { type ->
            answer("https://tiles.openwaters.io/seamap/sprites/freenauticalchart@2x.$type").use { response ->
                assertEquals(SEAMAP_ICON_SHEET_CACHE_CONTROL, response.header("Cache-Control"))
                assertEquals("\"tag\"", response.header("ETag"))
                assertEquals("sheet", response.body.string())
            }
        }
        answer("https://tiles.openwaters.io/seamap/sprites/freenauticalchart@2x.png", code = 304).use {
            assertEquals(SEAMAP_ICON_SHEET_CACHE_CONTROL, it.header("Cache-Control"))
        }
    }

    @Test
    fun failuresAndEverythingElseKeepTheServersLifetime() {
        answer("https://tiles.openwaters.io/seamap/sprites/freenauticalchart@2x.png", code = 503).use {
            assertEquals(SERVER_LIFETIME, it.header("Cache-Control"))
        }
        listOf(
            "https://tiles.openwaters.io/seamap/style.json",
            "https://tiles.openwaters.io/seamap/5/16/11",
            "https://example.org/seamap/sprites/freenauticalchart@2x.png",
        ).forEach { url -> answer(url).use { assertEquals(SERVER_LIFETIME, it.header("Cache-Control")) } }
    }

    private fun answer(
        url: String,
        code: Int = 200,
    ): Response {
        val server =
            Interceptor { chain ->
                Response
                    .Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message("fixture")
                    .header("Cache-Control", SERVER_LIFETIME)
                    .header("ETag", "\"tag\"")
                    .body("sheet".toResponseBody(null))
                    .build()
            }
        val client =
            OkHttpClient
                .Builder()
                .addInterceptor(PhoneSeamapIconSheets)
                .addInterceptor(server)
                .build()
        return client.newCall(Request.Builder().url(url).build()).execute()
    }

    private companion object {
        const val SERVER_LIFETIME = "public, max-age=0, must-revalidate"
    }
}
