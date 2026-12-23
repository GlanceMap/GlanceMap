package com.glancemap.glancemapcompanionapp.discovery.bavaria

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException

/** What the server says about its file before anything is downloaded. */
internal data class BavariaRemoteFile(
    val bytes: Long,
    val publishedAt: Long,
)

/** The two requests of the download; tests answer them from memory. */
internal interface BavariaTransfer {
    /** Null when the server cannot be reached. */
    suspend fun published(): BavariaRemoteFile?

    /** Adds what is missing to [partial], which may already hold the first bytes. */
    suspend fun download(
        partial: File,
        onBytes: (Long) -> Unit,
    )
}

internal sealed interface BavariaStep {
    data object Waiting : BavariaStep

    data class Downloading(
        val bytes: Long,
        val total: Long,
    ) : BavariaStep

    data class Converting(
        val share: Float,
    ) : BavariaStep
}

internal enum class BavariaProblem { NETWORK, SPACE, FILE }

internal class BavariaDownloadException(
    val problem: BavariaProblem,
    cause: Throwable? = null,
) : IOException("Bavaria trails: $problem", cause)

/**
 * Downloads the published ZIP, converts it and puts the result in place. Every state on the way is a file of its own,
 * so after a failure or a killed app the next [run] goes on where the last one ended. The trails in use are replaced
 * only by a finished file.
 */
internal class BavariaDownload(
    private val folder: File,
    private val transfer: BavariaTransfer,
    private val usableBytes: () -> Long = { folder.usableSpace },
    private val log: (String) -> Unit = {},
    private val nowMillis: () -> Long = System::currentTimeMillis,
) {
    private val trails = File(folder, "trails.bin")
    private val converted = File(folder, "trails.new")
    private val archive = File(folder, "download.zip")
    private val partial = File(folder, "download.part")

    /** Which version of the remote file [archive] and [partial] belong to. */
    private val version = File(folder, "download.txt")

    fun installed(): BavariaTrailFile? = BavariaTrailFile.open(trails)

    fun installedBytes() = trails.length()

    /** What a stopped download left; it goes on from there. */
    fun partialBytes() = maxOf(partial.length(), archive.length())

    fun delete() {
        trails.delete()
    }

    /** Forgets a stopped download. The trails in use stay. */
    fun discard() {
        listOf(converted, archive, partial, version).forEach(File::delete)
    }

    /** True when the server has another file than the one in use; null when that cannot be told now. */
    suspend fun hasNewer(): Boolean? {
        val remote = transfer.published() ?: return null
        return installed()?.let { it.publishedAt != remote.publishedAt }
    }

    suspend fun run(onStep: (BavariaStep) -> Unit) {
        onStep(BavariaStep.Waiting)
        folder.mkdirs()
        val startedAt = nowMillis()
        val remote = currentVersion()
        if (!archive.exists()) fetch(remote, onStep)
        val fetchedAt = nowMillis()
        val count = convert(remote, onStep)
        log(
            "Ready trails=$count bytes=${trails.length()} downloadMs=${fetchedAt - startedAt} " +
                "convertMs=${nowMillis() - fetchedAt}",
        )
    }

    /** The version to fetch. What is left of another one is dropped, as the two cannot be put together. */
    private suspend fun currentVersion(): BavariaRemoteFile {
        val known = version.takeIf(File::exists)?.readText()?.toRemoteFile()
        val remote = transfer.published()
        // A whole archive can still be converted without a network.
        if (remote == null && known != null && archive.exists()) return known
        if (remote == null) throw BavariaDownloadException(BavariaProblem.NETWORK)
        checkDownload(remote.bytes in 1..MAX_DOWNLOAD_BYTES, BavariaProblem.FILE)
        if (remote != known) {
            discard()
            val written = runCatching { version.writeText("${remote.bytes} ${remote.publishedAt}") }
            checkDownload(written.isSuccess, BavariaProblem.SPACE, written.exceptionOrNull())
        }
        return remote
    }

    private suspend fun fetch(
        remote: BavariaRemoteFile,
        onStep: (BavariaStep) -> Unit,
    ) {
        if (partial.length() > remote.bytes) partial.delete()
        val missing = remote.bytes - partial.length()
        checkDownload(usableBytes() >= missing + CONVERSION_BYTES, BavariaProblem.SPACE)
        try {
            if (missing > 0) transfer.download(partial) { onStep(BavariaStep.Downloading(it, remote.bytes)) }
        } catch (failure: IOException) {
            currentCoroutineContext().ensureActive()
            val full = usableBytes() < CONVERSION_BYTES
            throw BavariaDownloadException(if (full) BavariaProblem.SPACE else BavariaProblem.NETWORK, failure)
        }
        val whole = partial.length() == remote.bytes
        // Else the server changed its file meanwhile.
        if (!whole) discard()
        checkDownload(whole, BavariaProblem.NETWORK)
        checkDownload(partial.renameTo(archive), BavariaProblem.SPACE)
    }

    @Suppress("TooGenericExceptionCaught") // A damaged archive throws whatever the ZIP reader throws.
    private suspend fun convert(
        remote: BavariaRemoteFile,
        onStep: (BavariaStep) -> Unit,
    ): Int {
        val context = currentCoroutineContext()
        val converter =
            BavariaConverter { share ->
                context.ensureActive()
                onStep(BavariaStep.Converting(share))
            }
        val count =
            try {
                converter.convert(archive, converted, remote.publishedAt)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                log("Conversion failed exception=${failure.javaClass.simpleName}")
                val full = usableBytes() < CONVERSION_BYTES / 2
                // With room again the same archive can be converted; a bad one is fetched anew.
                if (full) converted.delete() else discard()
                throw BavariaDownloadException(if (full) BavariaProblem.SPACE else BavariaProblem.FILE, failure)
            }
        context.ensureActive()
        // Also replaces the older file in one step.
        checkDownload(converted.renameTo(trails), BavariaProblem.SPACE)
        discard()
        return count
    }

    private companion object {
        /** Several times today's size; anything larger is not this file. */
        const val MAX_DOWNLOAD_BYTES = 400_000_000L

        /** Room for the converted file, and some to spare for the phone. */
        const val CONVERSION_BYTES = 50_000_000L
    }
}

private fun String.toRemoteFile(): BavariaRemoteFile? {
    val numbers = trim().split(' ').mapNotNull(String::toLongOrNull)
    return if (numbers.size == 2) BavariaRemoteFile(numbers[0], numbers[1]) else null
}

/** Stops the download with [problem] unless all is [well]. */
private fun checkDownload(
    well: Boolean,
    problem: BavariaProblem,
    cause: Throwable? = null,
) {
    if (!well) throw BavariaDownloadException(problem, cause)
}
