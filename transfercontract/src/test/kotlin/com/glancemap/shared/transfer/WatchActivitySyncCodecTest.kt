package com.glancemap.shared.transfer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WatchActivitySyncCodecTest {
    private val codec = WatchActivitySyncCodec

    private val activity =
        WatchActivityEntry(
            fileName = "Recording-2026-11-23 Brévent.gpx",
            title = "Brévent\tafternoon",
            recordedAtEpochMillis = 1_763_900_000_000L,
            distanceMeters = 9_100.5,
            durationSeconds = 11_100.0,
            sizeBytes = 182_044L,
            sha256 = "ABCDEF0123",
        )

    @Test
    fun `list request round trips the auto setting`() {
        val request = WatchActivityListRequest(requestId = "req-1", autoImport = true)

        assertEquals(request, codec.decodeListRequest(codec.encodeListRequest(request)))
        assertEquals(
            false,
            WatchActivitySyncCodec
                .decodeListRequest(codec.encodeListRequest(request.copy(autoImport = false)))
                ?.autoImport,
        )
    }

    @Test
    fun `list result round trips names with tabs and lowercases the checksum`() {
        val untitled =
            activity.copy(fileName = "Recording-2.gpx", title = null, distanceMeters = null, durationSeconds = null)
        val decoded =
            codec.decodeListResult(
                codec.encodeListResult(WatchActivityListResult("req-2", listOf(activity, untitled))),
            )

        assertEquals("req-2", decoded?.requestId)
        assertEquals(
            listOf(activity.copy(sha256 = "abcdef0123"), untitled.copy(sha256 = "abcdef0123")),
            decoded?.activities,
        )
    }

    @Test
    fun `list result skips a malformed row and keeps the others`() {
        val encoded = String(codec.encodeListResult(WatchActivityListResult("req-3", listOf(activity))))
        val decoded = codec.decodeListResult((encoded + "\nactivity=broken").toByteArray())

        assertEquals(1, decoded?.activities?.size)
    }

    @Test
    fun `list result keeps at most the listed limit`() {
        val many = List(codec.MAX_LISTED_ACTIVITIES + 5) { activity.copy(fileName = "R-$it.gpx") }
        val decoded =
            codec.decodeListResult(codec.encodeListResult(WatchActivityListResult("r", many)))

        assertEquals(codec.MAX_LISTED_ACTIVITIES, decoded?.activities?.size)
    }

    @Test
    fun `send request round trips file names once each`() {
        val names = listOf("a b.gpx", "Recording=1.gpx", "a b.gpx", "")

        assertEquals(
            listOf("a b.gpx", "Recording=1.gpx"),
            codec.decodeSendRequest(codec.encodeSendRequest(names)),
        )
    }

    @Test
    fun `codec rejects payloads without a supported version or id`() {
        assertNull(codec.decodeListRequest("id=YQ\nauto=1".toByteArray()))
        assertNull(codec.decodeListRequest("version=1\nauto=1".toByteArray()))
        assertNull(codec.decodeListResult("version=9\nid=YQ".toByteArray()))
        assertNull(codec.decodeSendRequest(byteArrayOf()))
    }
}
