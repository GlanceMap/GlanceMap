package com.glancemap.glancemapcompanionapp.health

import com.glancemap.glancemapcompanionapp.testing.InMemorySharedPreferences
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Duration
import java.time.Instant

/** Made-up recordings only. */
class HealthConnectAutoSendTest {
    private val preferences = InMemorySharedPreferences()
    private val library = mutableMapOf<String, StoredHealthRecording>()
    private val destination = FakeDestination()
    private var scheduled = 0
    private var clock = SWITCHED_ON
    private var autoSend = create()

    private fun create() =
        HealthConnectAutoSend(
            store = HealthConnectAutoSendStore(preferences),
            recording = { id -> library[id] ?: StoredHealthRecording.Deleted },
            destination = destination,
            schedule = { scheduled++ },
            now = { clock.toEpochMilli() },
        )

    private class FakeDestination : HealthSendDestination {
        var access = true
        var result: () -> HealthShareResult = { HealthShareResult.Sent(emptyList()) }
        val titles = mutableListOf<String>()
        val ids = mutableListOf<String>()

        override suspend fun canWrite() = access

        override suspend fun send(
            file: HealthActivityFile,
            title: String,
        ): HealthShareResult {
            titles += title
            ids += healthActivityId(file.activity)
            return result()
        }
    }

    private val state get() = autoSend.state.value

    private fun store(
        id: String,
        start: Instant = SWITCHED_ON,
        length: Duration = Duration.ofMinutes(30),
        fromWatch: Boolean = false,
        activeSeconds: Long? = null,
    ) {
        library[id] = StoredHealthRecording.Found(recordingGpx(start, length, activeSeconds), id)
        autoSend.onRecordingStored(id, fromWatch)
    }

    private fun send() = runBlocking { autoSend.sendPending() }

    private fun openAppLater() {
        clock = clock.plusMillis(HEALTH_SEND_RETRY_GAP_MILLIS)
        autoSend.retry()
        send()
    }

    @Test
    fun nothingIsSentUntilTheUserTurnsItOn() {
        assertFalse(state.isEnabled)
        store("before")
        assertTrue(state.pending.isEmpty())
        assertEquals(0, scheduled)
        autoSend.setEnabled(true)
        send()
        assertTrue(destination.titles.isEmpty())
    }

    @Test
    fun aNewRecordingIsSentOnceAndSilently() {
        autoSend.setEnabled(true)
        store("phone")
        assertEquals(1, scheduled)
        send()
        send()
        openAppLater()
        assertEquals(listOf("phone"), destination.titles)
        assertTrue(state.pending.isEmpty())
        assertFalse(state.failureToShow)
    }

    @Test
    fun onlyWatchRecordingsFinishedAfterTheSwitchAreSent() {
        autoSend.setEnabled(true)
        store("last week", start = SWITCHED_ON.minus(Duration.ofDays(7)), fromWatch = true)
        store("under way", start = SWITCHED_ON.minus(Duration.ofMinutes(10)), fromWatch = true)
        send()
        assertEquals(listOf("under way"), destination.titles)
        assertTrue(state.pending.isEmpty())
        assertFalse(state.failureToShow)
    }

    @Test
    fun aPhoneRecordingFinishedWhileOnIsNewWhateverItsLastPoint() {
        autoSend.setEnabled(true)
        // Paused before the switch was turned on, saved after it.
        store("paused", start = SWITCHED_ON.minus(Duration.ofHours(2)))
        send()
        assertEquals(listOf("paused"), destination.titles)
    }

    @Test
    fun turningOffForgetsPendingSendsAndTurningOnAgainStartsFromThen() {
        autoSend.setEnabled(true)
        store("waiting")
        autoSend.setEnabled(false)
        assertTrue(state.pending.isEmpty())
        clock = clock.plus(Duration.ofHours(1))
        autoSend.setEnabled(true)
        store("made while on before", start = SWITCHED_ON, fromWatch = true)
        send()
        assertTrue(destination.titles.isEmpty())
    }

    @Test
    fun turningOffDuringASendKeepsItOffAndForgotten() {
        autoSend.setEnabled(true)
        store("phone")
        destination.result = {
            autoSend.setEnabled(false)
            HealthShareResult.Failure.INVALID_ACTIVITY
        }
        send()
        assertEquals(HealthAutoSendState(asked = true), state)
    }

    @Test
    fun recordingsUnderAMinuteAreLeftOut() {
        autoSend.setEnabled(true)
        store("59 s", length = Duration.ofSeconds(59))
        store("mostly paused", activeSeconds = 20)
        store("60 s", length = Duration.ofSeconds(60))
        send()
        assertEquals(listOf("60 s"), destination.titles)
        assertFalse(state.failureToShow)
    }

    @Test
    fun aFailureIsRetriedWhenTheAppOpensAndGivenUpWithOneMessage() {
        autoSend.setEnabled(true)
        store("phone")
        destination.result = { HealthShareResult.Failure.FAILED }
        send()
        // Opening the app again at once is not another try.
        autoSend.retry()
        send()
        assertEquals(1, destination.titles.size)
        repeat(HEALTH_SEND_MAX_ATTEMPTS - 2) { openAppLater() }
        assertFalse(state.failureToShow)
        assertEquals(1, state.pending.size)
        openAppLater()
        assertTrue(state.failureToShow && state.lastFailed)
        autoSend.failureShown()
        repeat(3) { openAppLater() }
        assertEquals(HEALTH_SEND_MAX_ATTEMPTS, destination.titles.size)
        assertTrue(state.pending.isEmpty())
        assertFalse(state.failureToShow)
    }

    @Test
    fun aRetryThatWorksIsSilent() {
        autoSend.setEnabled(true)
        store("phone")
        destination.result = { throw IOException("busy") }
        send()
        destination.result = { HealthShareResult.Sent(emptyList()) }
        openAppLater()
        assertEquals(2, destination.titles.size)
        assertTrue(state.pending.isEmpty())
        assertFalse(state.failureToShow || state.lastFailed)
    }

    @Test
    fun pendingSendsAndTheirTriesSurviveARestart() {
        autoSend.setEnabled(true)
        store("watch", fromWatch = true)
        destination.result = { HealthShareResult.Failure.FAILED }
        send()
        val before = state
        autoSend = create()
        assertEquals(before, state)
        assertEquals(1, state.pending.single().attempts)
        assertTrue(state.pending.single().fromWatch)
    }

    @Test
    fun aFileThatEndsTheAppEveryTimeIsGivenUp() {
        autoSend.setEnabled(true)
        store("phone")
        destination.result = { throw OutOfMemoryError() }
        repeat(HEALTH_SEND_MAX_ATTEMPTS) {
            runCatching { send() }
            clock = clock.plusMillis(HEALTH_SEND_RETRY_GAP_MILLIS)
            autoSend = create()
        }
        assertEquals(HEALTH_SEND_MAX_ATTEMPTS, destination.titles.size)
        send()
        assertEquals(HEALTH_SEND_MAX_ATTEMPTS, destination.titles.size)
        assertTrue(state.failureToShow)
    }

    @Test
    fun missingAccessWaitsWithoutUsingTriesOrNagging() {
        autoSend.setEnabled(true)
        destination.access = false
        store("phone")
        repeat(HEALTH_SEND_MAX_ATTEMPTS * 2) { openAppLater() }
        destination.access = true
        // Access can also go between the check and the send.
        destination.result = { HealthShareResult.Failure.PERMISSION_REQUIRED }
        repeat(HEALTH_SEND_MAX_ATTEMPTS * 2) { openAppLater() }
        assertEquals(0, state.pending.single().attempts)
        assertFalse(state.failureToShow)
        destination.result = { HealthShareResult.Sent(emptyList()) }
        openAppLater()
        assertTrue(state.pending.isEmpty())
    }

    @Test
    fun aSendThatWaitedTooLongIsDropped() {
        autoSend.setEnabled(true)
        store("phone")
        clock = clock.plusMillis(HEALTH_SEND_MAX_AGE_MILLIS + 1)
        send()
        assertTrue(destination.titles.isEmpty() && state.pending.isEmpty())
        assertFalse(state.failureToShow)
    }

    @Test
    fun aDeletedRecordingIsForgottenQuietlyAndAMissingLibraryIsNotADeletion() {
        autoSend.setEnabled(true)
        store("deleted")
        library -= "deleted"
        store("on the SD card")
        library["on the SD card"] = StoredHealthRecording.Unavailable
        send()
        assertEquals(listOf("on the SD card"), state.pending.map { it.routeId })
        assertFalse(state.failureToShow)
    }

    @Test
    fun partialPermissionsAreListedInTheSettingOnly() {
        autoSend.setEnabled(true)
        store("phone")
        destination.result = { HealthShareResult.Sent(listOf(HealthDataType.ROUTE, HealthDataType.HEART_RATE)) }
        send()
        autoSend = create()
        assertEquals(listOf(HealthDataType.ROUTE, HealthDataType.HEART_RATE), state.notSent)
        assertFalse(state.failureToShow)
        assertTrue(state.pending.isEmpty())
    }

    @Test
    fun theSameRecordingKeepsItsIdentifierWhenSentAgainOrRenamed() {
        autoSend.setEnabled(true)
        store("phone")
        send()
        val gpx = (library.getValue("phone") as StoredHealthRecording.Found).gpx
        library["phone"] = StoredHealthRecording.Found(gpx, "New name")
        // The save was repeated, for example after an interrupted one.
        autoSend.onRecordingStored("phone", fromWatch = false)
        send()
        assertEquals(listOf("phone", "New name"), destination.titles)
        val manual = healthActivityId(requireNotNull(readHealthActivityFile(gpx)).activity)
        assertEquals(setOf(manual), destination.ids.toSet())
    }

    @Test
    fun aFileWithoutTimesFailsOnThePhoneAndIsSkippedFromTheWatch() {
        autoSend.setEnabled(true)
        library["watch"] = StoredHealthRecording.Found("<gpx/>".toByteArray(), "watch")
        autoSend.onRecordingStored("watch", fromWatch = true)
        send()
        assertFalse(state.failureToShow)
        library["phone"] = StoredHealthRecording.Found("<gpx/>".toByteArray(), "phone")
        autoSend.onRecordingStored("phone", fromWatch = false)
        send()
        assertTrue(state.failureToShow)
        assertTrue(state.pending.isEmpty())
    }

    @Test
    fun theQuestionIsAskedOnceAndNotWhenAlreadyOn() {
        assertTrue(autoSend.takeQuestion())
        assertFalse(autoSend.takeQuestion())
        assertNull(state.enabledSinceMillis)
        autoSend = create()
        assertFalse(autoSend.takeQuestion())
    }

    private fun recordingGpx(
        start: Instant,
        length: Duration,
        activeSeconds: Long?,
    ): ByteArray {
        val points =
            listOf(start, start.plus(length)).mapIndexed { index, time ->
                """<trkpt lat="45.${index + 1}" lon="6.1"><ele>900</ele><time>$time</time></trkpt>"""
            }
        val duration = activeSeconds?.let { "<gmap:durationSeconds>$it</gmap:durationSeconds>" }.orEmpty()
        return (
            """<gpx version="1.1" xmlns="http://www.topografix.com/GPX/1/1" """ +
                """xmlns:gmap="https://glancemap.app/gpx/extensions/1"><metadata><extensions>""" +
                "<gmap:activityType>recording</gmap:activityType>$duration</extensions></metadata>" +
                "<trk><name>Test</name><type>HIKE</type><trkseg>${points.joinToString("")}</trkseg></trk></gpx>"
        ).toByteArray()
    }

    private companion object {
        val SWITCHED_ON: Instant = Instant.parse("2026-01-02T10:00:00Z")
    }
}
