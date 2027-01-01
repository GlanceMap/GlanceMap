package com.glancemap.glancemapwearos.presentation.features.recording

import com.glancemap.glancemapwearos.data.repository.internal.writeDurably
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * The points of a recovery draft in files of [BLOCK_SIZE]. A block whose points did not change keeps its file, so
 * a save writes the newest points only. New blocks get new names and old ones go after [commit], so the draft
 * saved before stays complete until the new one replaces it.
 */
internal class RecordingDraftPointBlocks(
    private val directory: File,
) {
    class Written(
        val names: List<String>,
        val bytesWritten: Int,
    )

    private var savedPoints: List<RecordedTracePoint> = emptyList()
    private var savedNames: List<String> = emptyList()

    fun write(
        points: List<RecordedTracePoint>,
        toJson: (RecordedTracePoint) -> JSONObject,
    ): Written {
        directory.mkdirs()
        var bytesWritten = 0
        val names =
            points.indices.step(BLOCK_SIZE).map { start ->
                val end = minOf(start + BLOCK_SIZE, points.size)
                savedNames.getOrNull(start / BLOCK_SIZE)?.takeIf { points.sameAsSaved(start, end) }
                    ?: "${UUID.randomUUID()}.json".also { name ->
                        val file = File(directory, name)
                        val block = JSONArray()
                        for (index in start until end) block.put(toJson(points[index]))
                        file.writeDurably { output -> output.write(block.toString().toByteArray(Charsets.UTF_8)) }
                        bytesWritten += file.length().toInt()
                    }
            }
        return Written(names, bytesWritten)
    }

    /** Call once the draft naming these blocks has replaced the previous one. */
    fun commit(
        points: List<RecordedTracePoint>,
        names: List<String>,
    ) {
        savedPoints = points
        savedNames = names
        val kept = names.toSet()
        directory.listFiles()?.forEach { file -> if (file.name !in kept) file.delete() }
    }

    /** A block that cannot be read leaves a gap in the track instead of losing the whole recording. */
    fun read(
        names: List<String>,
        parse: (JSONArray) -> List<RecordedTracePoint>,
    ): List<RecordedTracePoint> {
        val points = ArrayList<RecordedTracePoint>(names.size * BLOCK_SIZE)
        var afterGap = false
        names.forEach { name ->
            val block = runCatching { parse(JSONArray(File(directory, File(name).name).readText())) }.getOrNull()
            if (block.isNullOrEmpty()) {
                afterGap = true
            } else {
                points += if (afterGap) block.first().copy(startsNewSegment = true) else block.first()
                points += block.subList(1, block.size)
                afterGap = false
            }
        }
        return points
    }

    fun clear() {
        directory.deleteRecursively()
        savedPoints = emptyList()
        savedNames = emptyList()
    }

    private fun List<RecordedTracePoint>.sameAsSaved(
        start: Int,
        end: Int,
    ): Boolean =
        minOf(savedPoints.size, start + BLOCK_SIZE) == end &&
            (start until end).all { index -> this[index] == savedPoints[index] }

    private companion object {
        const val BLOCK_SIZE = 256
    }
}
