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
    fun theRequestChoosesTheOrderOfTheTiles() {
        buildMapterhornDemFile(request().decoding(1500f).copy(nextTile = { it.last() }), openConnection = ::serve)

        assertEquals(plan.tiles.reversed().map { it.url() }, requested)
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

    @Test
    fun theNextAreaReusesTheTilesOfTheCommonEdge() {
        buildSharing("N45E006", next = listOf("N45E007"))
        val kept = sharedFolder.list().orEmpty()
        assertTrue(kept.isNotEmpty())

        buildSharing("N45E007", next = emptyList())

        assertEquals(requested.size, requested.toSet().size)
        assertEquals(tilesOf("N45E006").size + tilesOf("N45E007").size - kept.size, requested.size)
        assertNothingStaged()
    }

    @Test
    fun tilesAreNotKeptForAreasAlreadyThereOrWithoutLand() {
        File(root, "N45").mkdirs()
        File(root, "N45/N45E007.hgt.zip").writeText("built earlier")
        File(root, "N45/N45E005.hgt.missing").createNewFile()

        buildSharing("N45E006", next = listOf("N45E005", "N45E007"))

        assertNothingStaged()
    }

    @Test
    fun anInterruptedNeighbourResumesWithTheSharedTiles() {
        buildSharing("N45E006", next = listOf("N45E007"))
        requested.clear()
        val stop = IOException("connection reset")

        val failure =
            runCatching {
                buildSharing("N45E007", next = emptyList()) { url ->
                    if (requested.size == 3) throw stop
                    serve(url)
                }
            }.exceptionOrNull()
        assertEquals(stop, failure)
        buildSharing("N45E007", next = emptyList())

        val column = tilesOf("N45E006").toSet()
        assertEquals(tilesOf("N45E007").filterNot { it in column }, requested)
        assertNothingStaged()
    }

    @Test
    fun aForcedAreaFetchesEveryTileAnew() {
        buildSharing("N45E006", next = listOf("N45E007"))
        requested.clear()

        discardMapterhornDemStaging(target("N45E007"), sharedMapterhornTiles(root, JOB))
        buildSharing("N45E007", next = emptyList())

        assertEquals(tilesOf("N45E007"), requested)
        assertNothingStaged()
    }

    @Test
    fun anUnreadableSharedTileIsFetchedAgain() {
        buildSharing("N45E006", next = listOf("N45E007"))
        val damaged = sharedFolder.listFiles()!!.minOf { it }.apply { writeText("damaged") }
        requested.clear()

        assertTrue(runCatching { buildSharing("N45E007", next = emptyList()) }.exceptionOrNull() is IOException)
        requested.clear()
        buildSharing("N45E007", next = emptyList())

        val (zoom, x, y) = damaged.nameWithoutExtension.split("-")
        assertEquals(listOf("https://tiles.mapterhorn.com/$zoom/$x/$y.webp"), requested)
        assertNothingStaged()
    }

    private val root: File by lazy { folder.newFolder("dem3") }
    private val sharedFolder: File get() = File(root, ".$JOB.tiles")

    private fun target(area: String) = File(File(root, area.take(3)).apply { mkdirs() }, "$area.hgt.zip")

    private fun tilesOf(area: String) = MapterhornHgtPlan.of(area, HgtResolution.STANDARD)!!.tiles.map { it.url() }

    private fun buildSharing(
        area: String,
        next: List<String>,
        openConnection: (URL) -> HttpURLConnection = ::serve,
    ) {
        val request =
            request(area).copy(
                shared = sharedMapterhornTiles(root, JOB, next),
                decode = { file -> if (file.readText() == "damaged") null else flat(1500f) },
            )
        buildMapterhornDemFile(request, openConnection = openConnection)
        validateDemTileFile(request.target)
    }

    private fun assertNothingStaged() {
        assertEquals(emptyList<File>(), root.walkTopDown().filter { it.name.startsWith(".") }.toList())
    }

    private fun request(area: String = "N45E006") =
        MapterhornDemBuildRequest(
            tileId = area,
            source = DemSource.MAPSFORGE_DEM3,
            target = target(area),
            demRoot = root,
            userAgent = "GlanceMap-test",
        )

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

    private companion object {
        const val JOB = "test"
    }
}
