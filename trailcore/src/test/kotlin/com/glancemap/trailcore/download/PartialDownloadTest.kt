package com.glancemap.trailcore.download

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.HttpURLConnection
import java.net.URI

class PartialDownloadTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val replacedAt = 1_798_074_181_000L

    @Test
    fun aFileReplacedSinceThePartialMustStartAgain() {
        assertTrue(answer(lastModified = replacedAt).isNewerThan(partialFrom(replacedAt - 3_600_000L)))
    }

    @Test
    fun anUnchangedFileResumes() {
        assertFalse(answer(lastModified = replacedAt).isNewerThan(partialFrom(replacedAt + 3_600_000L)))
        assertFalse(answer(lastModified = null).isNewerThan(partialFrom(replacedAt)))
    }

    @Test
    fun onlyARangeAnswerCounts() {
        val partial = partialFrom(replacedAt - 3_600_000L)
        assertFalse(answer(lastModified = replacedAt, code = HttpURLConnection.HTTP_UNAVAILABLE).isNewerThan(partial))
    }

    private fun partialFrom(modifiedAt: Long): File {
        val partial = folder.newFile()
        check(partial.setLastModified(modifiedAt)) { "Could not date the partial file" }
        return partial
    }

    private fun answer(
        lastModified: Long?,
        code: Int = HttpURLConnection.HTTP_PARTIAL,
    ): HttpURLConnection =
        object : HttpURLConnection(URI("https://example.test/file").toURL()) {
            override fun getResponseCode(): Int = code

            override fun getHeaderFieldDate(
                name: String?,
                default: Long,
            ): Long = lastModified ?: default

            override fun disconnect() = Unit

            override fun usingProxy(): Boolean = false

            override fun connect() = Unit
        }
}
