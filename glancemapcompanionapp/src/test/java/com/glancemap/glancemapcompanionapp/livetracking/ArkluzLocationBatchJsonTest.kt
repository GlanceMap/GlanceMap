package com.glancemap.glancemapcompanionapp.livetracking

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ArkluzLocationBatchJsonTest {
    @Test
    fun usesTheJsonApiOnlyOnTheDevelopmentEndpoint() {
        assertTrue(usesArkluzJsonBatch(ArkluzTrackingEndpoint.DEVELOPMENT.url))
        assertTrue(usesArkluzJsonBatch(" ${ArkluzTrackingEndpoint.DEVELOPMENT.url}/ "))
        assertFalse(usesArkluzJsonBatch(ArkluzTrackingEndpoint.PRODUCTION.url))
        assertFalse(usesArkluzJsonBatch(""))
    }

    @Test
    fun buildsSessionFieldsAndPointsWithDocumentedUnits() {
        val json =
            parse(
                listOf(
                    update(epochMilliseconds = 1_750_000_000_999, altitudeMeters = 1234.56, speed = 1.5f),
                    update(epochMilliseconds = 1_750_000_060_000, alertEmails = "a@example.com,b@example.com"),
                ),
            )

        assertEquals("Alpes", json["group"].asString)
        assertEquals("André", json["user"].asString)
        assertEquals("placeholder", json["pass"].asString)
        assertEquals("a@example.com,b@example.com", json["alert"].asString)
        assertEquals(15, json["alarm"].asInt)
        assertFalse(json.has("email"))
        assertFalse(json.has("action"))
        val points = json["points"].asJsonArray
        assertEquals(2, points.size())
        val first = points[0].asJsonObject
        assertEquals(1_750_000_000L, first["time"].asLong)
        assertEquals(1234.6, first["alt"].asDouble, 0.0)
        assertEquals(1.5, first["speed"].asDouble, 0.0)
        assertEquals(45.0, first["lat"].asDouble, 0.0)
        assertEquals(6.0, first["lon"].asDouble, 0.0)
        assertEquals(5.0, first["acc"].asDouble, 0.0)
        assertEquals(80, first["battery"].asInt)
        assertEquals(-1, first["gsm_signal"].asInt)
        val second = points[1].asJsonObject
        assertEquals(1_750_000_060L, second["time"].asLong)
        assertFalse(second.has("alt"))
        assertFalse(second.has("speed"))
    }

    @Test
    fun sendsASessionActionWithItsSinglePointAndDateId() {
        val json = parse(listOf(update(pause = true, dateId = "42")))

        assertEquals("pause", json["action"].asString)
        assertEquals("42", json["date_id"].asString)
        assertEquals(1, json["points"].asJsonArray.size())
        assertEquals("start", parse(listOf(update(start = true)))["action"].asString)
        assertEquals("stop", parse(listOf(update(stop = true)))["action"].asString)
        assertEquals("resume", parse(listOf(update(resume = true)))["action"].asString)
    }

    @Test
    fun neverBuildsAnEmptyOrMixedActionBatch() {
        assertThrows(IllegalArgumentException::class.java) { buildArkluzLocationBatchJson(emptyList()) }
        assertThrows(IllegalArgumentException::class.java) {
            buildArkluzLocationBatchJson(listOf(update(start = true), update()))
        }
    }

    @Test
    fun replayBatchKeepsQueueOrderOneSessionAndTheSizeCap() {
        val queue =
            (0 until 30).map { update(epochMilliseconds = 1_750_000_000_000 + it * 60_000L, pointId = "p$it") } +
                update(pointId = "other", userName = "Someone else")

        val batch = selectArkluzReplayBatch(queue, canReplay = { it.pointId != "p0" })

        assertEquals(LIVE_TRACKING_POSITION_REPLAY_BATCH_SIZE, batch.size)
        assertEquals("p1", batch.first().pointId)
        assertEquals("p25", batch.last().pointId)
        val tail = selectArkluzReplayBatch(queue.drop(26), canReplay = { true })
        assertEquals(listOf("p26", "p27", "p28", "p29"), tail.map { it.pointId })
        assertTrue(selectArkluzReplayBatch(queue, canReplay = { false }).isEmpty())
    }

    private fun parse(updates: List<ArkluzLocationUpdate>): JsonObject {
        val body = buildArkluzLocationBatchJson(updates)
        return JsonParser.parseString(body).asJsonObject
    }

    @Suppress("LongParameterList")
    private fun update(
        epochMilliseconds: Long = 1_750_000_000_000,
        altitudeMeters: Double? = null,
        speed: Float? = null,
        alertEmails: String = "",
        userName: String = "André",
        start: Boolean = false,
        stop: Boolean = false,
        pause: Boolean = false,
        resume: Boolean = false,
        dateId: String? = null,
        pointId: String? = null,
    ) = ArkluzLocationUpdate(
        trackingUrl = ArkluzTrackingEndpoint.DEVELOPMENT.url,
        latitude = 45.0,
        longitude = 6.0,
        altitudeMeters = altitudeMeters,
        speedMetersPerSecond = speed,
        accuracyMeters = 5f,
        epochMilliseconds = epochMilliseconds,
        batteryPercent = 80,
        gsmSignalPercent = -1,
        group = "Alpes",
        participantPassword = "placeholder",
        userName = userName,
        notificationEmails = "",
        alertEmails = alertEmails,
        stuckAlarmMinutes = "15",
        start = start,
        stop = stop,
        pause = pause,
        resume = resume,
        dateId = dateId,
        pointId = pointId,
    )
}
