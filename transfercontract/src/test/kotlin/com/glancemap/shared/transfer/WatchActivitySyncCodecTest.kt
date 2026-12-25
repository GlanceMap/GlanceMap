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
    fun `a renamed recording carries the checksums it had before`() {
        val earlier = listOf("a".repeat(64), "b".repeat(64))
        val renamed = activity.copy(earlierSha256s = earlier.map(String::uppercase))
        val decoded = codec.decodeListResult(codec.encodeListResult(WatchActivityListResult("req-2", listOf(renamed))))

        assertEquals(earlier, decoded?.activities?.single()?.earlierSha256s)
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
    fun `list result carries the planned routes' checksums once each and lowercased`() {
        val route = "A".repeat(64)
        val other = "0123456789abcdef".repeat(4)
        val result = WatchActivityListResult("r", listOf(activity), listOf(route, other, route.lowercase(), "short"))

        val decoded = codec.decodeListResult(codec.encodeListResult(result))

        assertEquals(listOf("a".repeat(64), other), decoded?.routeSha256s)
        assertEquals(1, decoded?.activities?.size)
    }

    @Test
    fun `a reply from a watch without route lines lists no routes`() {
        val encoded = String(codec.encodeListResult(WatchActivityListResult("r", listOf(activity))))

        assertEquals(false, encoded.contains("route="))
        assertEquals(emptyList<String>(), codec.decodeListResult(encoded.toByteArray())?.routeSha256s)
    }

    @Test
    fun `a full reply stays inside a Data Layer message`() {
        val activities =
            List(codec.MAX_LISTED_ACTIVITIES) {
                activity.copy(fileName = "Recording-2026-11-23-$it ${"x".repeat(40)}.gpx", sha256 = "f".repeat(64))
            }
        val routes = List(codec.MAX_LISTED_ROUTES + 10) { "%064x".format(it) }

        val encoded = codec.encodeListResult(WatchActivityListResult("r", activities, routes))

        assertEquals(codec.MAX_LISTED_ROUTES, codec.decodeListResult(encoded)?.routeSha256s?.size)
        assertEquals(true, encoded.size < DATA_LAYER_MESSAGE_LIMIT_BYTES)
    }

    @Test
    fun `long names and titles drop routes then the oldest recordings to fit a Data Layer message`() {
        val activities =
            List(codec.MAX_LISTED_ACTIVITIES) {
                activity.copy(
                    fileName = "Recording-2026-11-23-$it ${"x".repeat(80)}.gpx",
                    title = "Évening walk $it ${"y".repeat(80)}",
                    sha256 = "f".repeat(64),
                )
            }
        val routes = List(codec.MAX_LISTED_ROUTES) { "%064x".format(it) }

        val encoded = codec.encodeListResult(WatchActivityListResult("r", activities, routes))
        val decoded = codec.decodeListResult(encoded)

        assertEquals(true, encoded.size <= codec.MAX_REPLY_BYTES)
        assertEquals(emptyList<String>(), decoded?.routeSha256s)
        val kept = decoded?.activities.orEmpty()
        assertEquals(true, kept.size in 1 until activities.size)
        assertEquals(activities.take(kept.size), kept)
    }

    @Test
    fun `routes fill the room the recordings leave`() {
        val activities = List(10) { activity.copy(fileName = "R-$it.gpx", sha256 = "a".repeat(64)) }
        val routes = List(codec.MAX_LISTED_ROUTES) { "%064x".format(it) }

        val decoded = codec.decodeListResult(codec.encodeListResult(WatchActivityListResult("r", activities, routes)))

        assertEquals(activities, decoded?.activities)
        assertEquals(routes, decoded?.routeSha256s)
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

    private companion object {
        // MessageClient refuses payloads over 100 KB.
        const val DATA_LAYER_MESSAGE_LIMIT_BYTES = 100 * 1024
    }
}
