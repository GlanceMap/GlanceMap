package com.glancemap.glancemapcompanionapp.map.recording

import com.glancemap.glancemapcompanionapp.map.mapsforge.matches
import com.glancemap.trailcore.recording.RecordingPoint
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.google.gson.reflect.TypeToken
import java.io.File
import java.util.UUID

/** An atomic index commits the new draft only after all changed point chunks are durable. */
internal class PhoneRecordingDraftStore(
    private val directory: File,
) {
    private val legacyFile = File(directory, "phone-rec-draft.json")
    private val indexFile = File(directory, "phone-rec-draft-index.json")
    private val chunkDirectory = File(directory, "phone-rec-draft-points")
    private val unreadableDirectory = File(directory, "phone-rec-draft-unreadable")
    private val gson = Gson()
    private val pointListType = object : TypeToken<List<RecordingPoint>>() {}.type
    private var loaded = false
    private var savedPoints: List<RecordingPoint> = emptyList()
    private var savedChunks: List<String> = emptyList()

    /** Whether a draft was saved, without reading it: a recording that may need restoring. */
    fun hasSavedDraft(): Boolean = indexFile.exists() || legacyFile.isFile

    fun load(): PhoneRecordingDraft? {
        val draft =
            if (indexFile.exists()) {
                val index = indexFile.reader().use { gson.fromJson(it, DraftIndex::class.java) }
                requireNotNull(index) { "Recording draft index is empty" }
                require(index.version == 1) { "Unsupported recording draft index version" }
                val points =
                    index.chunks.flatMap { name ->
                        require(name.matches(CHUNK_NAME)) { "Invalid recording draft chunk name" }
                        File(chunkDirectory, name).reader().use { reader ->
                            requireNotNull(gson.fromJson<List<RecordingPoint>>(reader, pointListType))
                        }
                    }
                require(points.size == index.pointCount) { "Recording draft point count does not match its index" }
                savedChunks = index.chunks
                index.draft.copy(points = points)
            } else {
                legacyFile.takeIf(File::isFile)?.reader()?.use { gson.fromJson(it, PhoneRecordingDraft::class.java) }
            }
        savedPoints = draft?.points ?: emptyList()
        loaded = true
        return draft
    }

    fun save(draft: PhoneRecordingDraft) {
        if (!loaded) load()
        chunkDirectory.mkdirs()
        val chunks =
            draft.points.indices.step(CHUNK_SIZE).map { start ->
                val end = minOf(start + CHUNK_SIZE, draft.points.size)
                val oldName = savedChunks.getOrNull(start / CHUNK_SIZE)
                val oldChunkSize = (savedPoints.size - start).coerceIn(0, CHUNK_SIZE)
                val sameChunkSize = end - start == oldChunkSize
                val unchanged = sameChunkSize && (start until end).all { savedPoints[it] == draft.points[it] }
                if (oldName != null && unchanged) {
                    oldName
                } else {
                    val name = "${UUID.randomUUID()}.json"
                    writeAtomic(File(chunkDirectory, name), draft.points.subList(start, end))
                    name
                }
            }
        writeAtomic(indexFile, DraftIndex(draft.copy(points = emptyList()), chunks, draft.points.size))
        savedPoints = draft.points
        savedChunks = chunks
        deleteUnreferencedChunks(chunks.toSet())
    }

    /** Superseded tail chunks are removed only after the new index no longer references them. */
    private fun deleteUnreferencedChunks(referenced: Set<String>) {
        chunkDirectory.listFiles()?.forEach { file ->
            if (file.name !in referenced) file.delete()
        }
    }

    fun clear() {
        if (legacyFile.exists() && !legacyFile.delete()) return
        if (indexFile.exists() && !indexFile.delete()) return
        chunkDirectory.deleteRecursively()
        savedPoints = emptyList()
        savedChunks = emptyList()
        loaded = true
    }

    /**
     * Moves a draft [load] cannot read out of the way, replacing one moved earlier, so its points are not lost and a
     * new recording can be saved. The older single file goes first: it must not come back once the index is gone.
     */
    fun setAsideUnreadable(): Boolean {
        unreadableDirectory.deleteRecursively()
        unreadableDirectory.mkdirs()
        listOf(legacyFile, indexFile, chunkDirectory)
            .filter(File::exists)
            .all { it.renameTo(File(unreadableDirectory, it.name)) }
        if (hasSavedDraft()) return false
        savedPoints = emptyList()
        savedChunks = emptyList()
        loaded = true
        return true
    }

    private fun writeAtomic(
        file: File,
        value: Any,
    ) {
        file.parentFile?.mkdirs()
        val temporary = File(file.parentFile, "${file.name}.${UUID.randomUUID()}.tmp")
        try {
            temporary.outputStream().use { output ->
                val writer = output.writer(Charsets.UTF_8)
                gson.toJson(value, writer)
                writer.flush()
                output.fd.sync()
            }
            check(temporary.renameTo(file)) { "Could not replace recording draft" }
        } finally {
            temporary.delete()
        }
    }

    private data class DraftIndex(
        @field:SerializedName("draft")
        val draft: PhoneRecordingDraft,
        @field:SerializedName("chunks")
        val chunks: List<String>,
        @field:SerializedName("pointCount")
        val pointCount: Int,
        @field:SerializedName("version")
        val version: Int = 1,
    )

    private companion object {
        const val CHUNK_SIZE = 256
        val CHUNK_NAME = Regex("[0-9a-f-]{36}\\.json")
    }
}

/** A restored draft keeps its recording id when it is a valid UUID, otherwise it gets a new one. */
internal fun safeRecordingId(value: String?): String =
    runCatching { UUID.fromString(value ?: "") }
        .getOrElse { UUID.randomUUID() }
        .toString()
