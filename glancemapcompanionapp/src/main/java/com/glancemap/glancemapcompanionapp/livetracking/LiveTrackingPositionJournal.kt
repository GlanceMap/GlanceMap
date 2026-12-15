package com.glancemap.glancemapcompanionapp.livetracking

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.File
import java.io.RandomAccessFile
import java.util.TreeMap
import java.util.UUID

/** A durable append-only position queue; the legacy snapshot is imported before the first change. */
@Suppress("TooManyFunctions") // Queue persistence and its in-memory indexes share one transaction boundary.
internal class LiveTrackingPositionJournal(
    private val file: File,
    private val readLegacy: () -> String,
) {
    private data class FixKey(
        val url: String,
        val group: String,
        val password: String,
        val user: String,
        val time: Long,
        val latitude: Double,
        val longitude: Double,
    )

    private data class Entry(
        val raw: JsonElement,
        val point: ArkluzLocationUpdate?,
    )

    private val entries = linkedMapOf<Long, Entry>()
    private val order = TreeMap<Pair<Long, Long>, Long>(compareBy({ it.first }, { it.second }))
    private val ids = mutableMapOf<String, MutableSet<Long>>()
    private val fixes = mutableMapOf<FixKey, MutableSet<Long>>()
    private var nextId = 0L
    private var initialized = false
    private var eventsSinceCheckpoint = 0

    fun load(): List<ArkluzLocationUpdate> {
        ensureLoaded()
        return order.values.mapNotNull { entries[it]?.point }
    }

    fun validCount(): Int {
        ensureLoaded()
        return order.size
    }

    fun firstMatching(predicate: (ArkluzLocationUpdate) -> Boolean): ArkluzLocationUpdate? {
        ensureLoaded()
        return order.values.firstNotNullOfOrNull { entries[it]?.point?.takeIf(predicate) }
    }

    fun findById(id: String): ArkluzLocationUpdate? {
        ensureLoaded()
        return ids[id]?.mapNotNull { entries[it]?.point }?.minByOrNull { it.epochMilliseconds }
    }

    fun findSameFix(point: ArkluzLocationUpdate): ArkluzLocationUpdate? {
        ensureLoaded()
        return fixes[point.key()]?.firstNotNullOfOrNull { entries[it]?.point }
    }

    fun enqueue(update: ArkluzLocationUpdate): Int =
        mutate("stored", update) {
            removeMatching(update)
            add(update.toStoredJson())
        }

    fun acknowledge(update: ArkluzLocationUpdate): Int {
        ensureLoaded()
        if (matchingIds(update).isEmpty()) return entries.size
        return mutate("acknowledged", update) { removeMatching(update) }
    }

    fun markTransmissionFailed(update: ArkluzLocationUpdate) {
        ensureLoaded()
        if (fixes[update.key()].orEmpty().none { entries[it]?.point?.gsmSignalPercent != 0 }) return
        mutate("transmission_failed", update) { markFailed(update) }
    }

    @Suppress("TooGenericExceptionCaught") // Any write or indexing failure must invalidate the cached state.
    private inline fun mutate(
        event: String,
        update: ArkluzLocationUpdate,
        change: () -> Unit,
    ): Int {
        ensureLoaded()
        val record =
            JsonObject().apply {
                addProperty("event", event)
                add("point", update.toStoredJson())
            }
        try {
            append(record.toString())
            change()
            eventsSinceCheckpoint++
        } catch (error: Exception) {
            initialized = false
            recordLiveTrackingDelivery(LiveTrackingDeliveryDiagnostic("position_queue_write_failed"))
            throw LiveTrackingQueueException("Unable to save pending tracking data").apply { initCause(error) }
        }
        recordLiveTrackingDelivery(
            LiveTrackingDeliveryDiagnostic(
                "position_queue_$event",
                pointId = update.pointId,
                fixTimestampEpochMillis = update.epochMilliseconds,
                count = entries.size,
            ),
        )
        if (event == "stored" && entries.size > QUEUE_WARNING_SIZE) {
            recordLiveTrackingDelivery(LiveTrackingDeliveryDiagnostic("position_queue_large", count = entries.size))
        }
        if (eventsSinceCheckpoint >= COMPACT_AFTER_EVENTS && eventsSinceCheckpoint > entries.size) {
            runCatching { writeSnapshot(JsonArray().apply { entries.values.forEach { add(it.raw) } }) }
            eventsSinceCheckpoint = 0
        }
        return entries.size
    }

    @Suppress("NestedBlockDepth") // Recovery keeps frame validation and truncation in one ordered pass.
    private fun ensureLoaded() {
        if (initialized) return
        entries.clear()
        order.clear()
        ids.clear()
        fixes.clear()
        nextId = 0L
        eventsSinceCheckpoint = 0
        if (!file.exists()) initialize()
        RandomAccessFile(file, "rw").use { input ->
            var validEnd = 0L
            var first = true
            while (true) {
                val line = input.readLine() ?: break
                val end = input.filePointer
                input.seek(end - 1)
                val terminated = input.read() == '\n'.code
                input.seek(end)
                if (!terminated) {
                    if (first) throw unreadableQueue()
                    input.setLength(validEnd)
                    input.fd.sync()
                    return@use
                }
                val text = line.toByteArray(Charsets.ISO_8859_1).toString(Charsets.UTF_8)
                val json = parseJournalRecord(text)
                if (first) {
                    require(json.get("version")?.asInt == 1) { "Unsupported tracking queue version" }
                    json.getAsJsonArray("legacy").forEach(::add)
                    first = false
                } else {
                    applyEvent(json)
                }
                validEnd = end
            }
            if (first) throw unreadableQueue()
        }
        initialized = true
        val malformed = entries.size - order.size
        if (malformed > 0) {
            recordLiveTrackingDelivery(
                LiveTrackingDeliveryDiagnostic("position_queue_malformed_entries_retained", count = malformed),
            )
        }
    }

    private fun parseJournalRecord(text: String): JsonObject {
        val record = runCatching { JsonParser.parseString(text).asJsonObject }
        return record.getOrElse { throw unreadableQueue() }
    }

    private fun applyEvent(json: JsonObject) {
        eventsSinceCheckpoint++
        val record = json.getAsJsonObject("point")
        val point = record.toUncheckedLocationUpdate()
        when (json.get("event").asString) {
            "stored" -> {
                removeMatching(point)
                add(record)
            }
            "acknowledged" -> removeMatching(point)
            "transmission_failed" -> markFailed(point)
            else -> throw unreadableQueue()
        }
    }

    private fun unreadableQueue(): LiveTrackingQueueException {
        recordLiveTrackingDelivery(LiveTrackingDeliveryDiagnostic("position_queue_malformed_queue"))
        return LiveTrackingQueueException("Stored tracking data is unreadable; it has been preserved")
    }

    private fun initialize() {
        val legacy =
            runCatching { JsonParser.parseString(readLegacy()).asJsonArray }.getOrElse {
                throw unreadableQueue()
            }
        writeSnapshot(legacy)
    }

    private fun writeSnapshot(records: JsonArray) {
        file.parentFile?.mkdirs()
        val temporary = File(file.parentFile, "${file.name}.${UUID.randomUUID()}.tmp")
        try {
            val header =
                JsonObject().apply {
                    addProperty("version", 1)
                    add("legacy", records)
                }
            temporary.outputStream().use { output ->
                output.write((header.toString() + "\n").toByteArray(Charsets.UTF_8))
                output.fd.sync()
            }
            check(temporary.renameTo(file)) { "Could not initialize tracking queue" }
        } finally {
            temporary.delete()
        }
    }

    private fun append(value: String) {
        RandomAccessFile(file, "rw").use { output ->
            output.seek(output.length())
            output.write((value + "\n").toByteArray(Charsets.UTF_8))
            output.fd.sync()
        }
    }

    private fun add(raw: JsonElement) {
        val point = runCatching { raw.asJsonObject.toStoredLocationUpdate() }.getOrNull()
        val id = nextId++
        entries[id] = Entry(raw, point)
        if (point != null) {
            order[point.epochMilliseconds to id] = id
            point.pointId?.let { ids.getOrPut(it) { mutableSetOf() }.add(id) }
            fixes.getOrPut(point.key()) { mutableSetOf() }.add(id)
        }
    }

    private fun removeMatching(point: ArkluzLocationUpdate) {
        matchingIds(point).forEach { id ->
            val entry = entries.remove(id) ?: return@forEach
            val old = entry.point ?: return@forEach
            order.remove(old.epochMilliseconds to id)
            old.pointId?.let { removeIndex(ids, it, id) }
            removeIndex(fixes, old.key(), id)
        }
    }

    private fun <K> removeIndex(
        index: MutableMap<K, MutableSet<Long>>,
        key: K,
        id: Long,
    ) {
        val values = index[key] ?: return
        values.remove(id)
        if (values.isEmpty()) index.remove(key)
    }

    private fun matchingIds(point: ArkluzLocationUpdate): Set<Long> {
        val matchingIds = point.pointId?.let { ids[it].orEmpty() }.orEmpty()
        return fixes[point.key()].orEmpty() + matchingIds
    }

    private fun markFailed(point: ArkluzLocationUpdate) {
        fixes[point.key()].orEmpty().forEach { id ->
            val entry = entries[id] ?: return@forEach
            entry.raw.asJsonObject.addProperty("gsmSignalPercent", 0)
            entries[id] = entry.copy(point = entry.point?.copy(gsmSignalPercent = 0))
        }
    }

    private fun ArkluzLocationUpdate.key(): FixKey =
        FixKey(
            trackingUrl,
            group,
            participantPassword,
            userName,
            epochMilliseconds,
            if (latitude == 0.0) 0.0 else latitude,
            if (longitude == 0.0) 0.0 else longitude,
        )

    private companion object {
        const val COMPACT_AFTER_EVENTS = 256
        const val QUEUE_WARNING_SIZE = 500
    }
}
