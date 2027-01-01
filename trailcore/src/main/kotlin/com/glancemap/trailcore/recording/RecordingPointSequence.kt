package com.glancemap.trailcore.recording

/** Immutable snapshots share completed chunks while the recent points are revised. */
internal class RecordingPointSequence private constructor(
    private val chunks: List<List<RecordingPoint>>,
    override val size: Int,
) : AbstractList<RecordingPoint>(),
    RandomAccess {
    override fun get(index: Int): RecordingPoint {
        if (index !in 0 until size) throw IndexOutOfBoundsException("Point index out of bounds: $index")
        return chunks[index / CHUNK_SIZE][index % CHUNK_SIZE]
    }

    fun append(point: RecordingPoint): RecordingPointSequence {
        val updated = chunks.toMutableList()
        if (size % CHUNK_SIZE == 0) {
            updated.add(listOf(point))
        } else {
            updated[updated.lastIndex] = updated.last() + point
        }
        return RecordingPointSequence(updated, size + 1)
    }

    fun withPoint(
        index: Int,
        point: RecordingPoint,
    ): RecordingPointSequence {
        require(index in 0 until size) { "Point index out of bounds: $index" }
        val updated = chunks.toMutableList()
        val chunkIndex = index / CHUNK_SIZE
        val chunk = updated[chunkIndex].toMutableList()
        chunk[index % CHUNK_SIZE] = point
        updated[chunkIndex] = chunk
        return RecordingPointSequence(updated, size)
    }

    companion object {
        private const val CHUNK_SIZE = 256

        fun from(
            points: List<RecordingPoint>,
        ): RecordingPointSequence =
            if (points is RecordingPointSequence) {
                points
            } else {
                RecordingPointSequence(points.chunked(CHUNK_SIZE), points.size)
            }
    }
}
