package com.glancemap.glancemapwearos.presentation.features.maps.theme

import com.glancemap.glancemapwearos.core.maps.DemSource
import com.glancemap.trailcore.dem.HgtResolution
import com.glancemap.trailcore.dem.MAPTERHORN_TILE_SIZE
import com.glancemap.trailcore.dem.MapterhornHgtPlan
import com.glancemap.trailcore.dem.isCurrentMapterhornHgt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipFile

class MapterhornDemBuildTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val plan = MapterhornHgtPlan.of("N45E006", HgtResolution.STANDARD)!!
    private val requested = mutableListOf<String>()

    @Test
    fun buildsAStandardFileUnderTheOldNameWithTheSourceMarker() {
        val request = request()

        buildMapterhornDemFile(request.decoding(1500f), openConnection = ::serve)

        assertEquals(plan.tiles.map { it.url() }, requested)
        assertTrue(isCurrentMapterhornHgt(request.target))
        ZipFile(request.target).use { zip ->
            assertEquals(
                1201L * 1201L * 2L,
                zip
                    .entries()
                    .toList()
                    .single()
                    .size,
            )
        }
        validateDemTileFile(request.target)
        assertFalse(File(request.target.parentFile, ".N45E006.hgt.zip.tiles").exists())
        assertFalse(File(request.target.parentFile, ".N45E006.hgt.zip.part").exists())
    }

    @Test
    fun anInterruptedBuildResumesWithTheTilesStillMissing() {
        val request = request()
        val failAfter = 4
        val failure =
            runCatching {
                buildMapterhornDemFile(
                    request.decoding(1500f),
                    openConnection = { url ->
                        if (requested.size == failAfter) throw IOException("connection reset")
                        serve(url)
                    },
                )
            }.exceptionOrNull()
        assertTrue(failure is IOException)
        requested.clear()

        buildMapterhornDemFile(request.decoding(1500f), openConnection = ::serve)

        assertEquals(plan.tiles.drop(failAfter).map { it.url() }, requested)
        validateDemTileFile(request.target)
    }

    @Test
    fun seaOnlyAreaIsMarkedMissingLikeAnOld404() {
        val request = request()

        val failure =
            runCatching { buildMapterhornDemFile(request.decoding(0f), openConnection = ::serve) }
                .exceptionOrNull()

        assertTrue(failure is FileNotFoundException)
        assertTrue(failure!!.message!!.contains("HTTP 404"))
        assertFalse(request.target.exists())
        assertTrue(File(request.target.parentFile, "N45E006.hgt.missing").isFile)
    }

    @Test
    fun areaWithoutAnyTileIsMarkedMissing() {
        val request = request()

        val failure =
            runCatching {
                val nothing = request.copy(decode = { null })
                buildMapterhornDemFile(nothing, openConnection = { url -> serve(url, code = 404) })
            }.exceptionOrNull()

        assertTrue(failure is FileNotFoundException)
        assertTrue(File(request.target.parentFile, "N45E006.hgt.missing").isFile)
    }

    private fun request(): MapterhornDemBuildRequest {
        val root = folder.newFolder("dem3")
        return MapterhornDemBuildRequest(
            tileId = "N45E006",
            source = DemSource.MAPSFORGE_DEM3,
            target = File(File(root, "N45").apply { mkdirs() }, "N45E006.hgt.zip"),
            demRoot = root,
            userAgent = "GlanceMap-test",
        )
    }

    private fun serve(
        url: URL,
        code: Int = HttpURLConnection.HTTP_OK,
    ): HttpURLConnection {
        requested += url.toString()
        return FakeConnection(url, code)
    }

    private fun flat(height: Float) = FloatArray(MAPTERHORN_TILE_SIZE * MAPTERHORN_TILE_SIZE) { height }

    private class FakeConnection(
        url: URL,
        private val code: Int,
    ) : HttpURLConnection(url) {
        private val payload = byteArrayOf(1, 2, 3, 4)

        override fun getResponseCode(): Int = code

        override fun getContentLengthLong(): Long = payload.size.toLong()

        override fun getInputStream() = ByteArrayInputStream(payload)

        override fun disconnect() = Unit

        override fun usingProxy(): Boolean = false

        override fun connect() = Unit
    }

    private fun MapterhornDemBuildRequest.decoding(height: Float) = copy(decode = { flat(height) })
}
