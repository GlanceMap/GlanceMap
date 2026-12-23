package com.glancemap.glancemapcompanionapp.map.offline.bundle

import android.content.Context
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDownloadDiagnostics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.util.Collections

private const val IO_RETRY_DELAY_MILLIS = 2_000L
private const val CONNECT_TIMEOUT_MILLIS = 20_000
private const val READ_TIMEOUT_MILLIS = 30_000
private const val USER_AGENT = "GlanceMap-Android-OAM-Downloader/1.0 https://www.openandromaps.org"
private const val MAX_RANGE_RESTARTS = 2
private const val PROGRESS_STEP_BYTES = 256L * 1024L

/**
 * HTTP transfers for phone offline bundles: resumable GET downloads into `.part` files and
 * HEAD metadata checks. Tracks open connections so a bundle cancel can disconnect them.
 */
internal class PhoneOfflineBundleHttpClient(
    context: Context,
    private val userAgent: String = USER_AGENT,
) {
    private val applicationContext = context.applicationContext
    private val activeConnections = Collections.synchronizedSet(mutableSetOf<HttpURLConnection>())

    fun cancelActiveConnections() {
        val connections = synchronized(activeConnections) { activeConnections.toList() }
        connections.forEach { connection -> runCatching(connection::disconnect) }
    }

    @Suppress("LongParameterList") // Keeps the existing explicit inputs unchanged.
    suspend fun downloadToTemporary(
        url: String,
        temporary: File,
        phase: PhoneOfflineBundlePhase,
        resetPartial: Boolean,
        onProgress: (PhoneOfflineBundleProgress) -> Unit,
        onResponseMetadata: ((HttpURLConnection, Long?) -> Unit)? = null,
    ): Long {
        if (resetPartial) temporary.delete()
        temporary.parentFile?.mkdirs()
        return retryPhoneOfflineBundleTransfer(
            temporary = temporary,
            onRetry = { retryCount, resumeOffset, error ->
                PhoneDownloadDiagnostics.warn(
                    "Bundle",
                    "Reconnecting stage=$phase file=${temporary.name} retry=$retryCount " +
                        "offset=$resumeOffset exception=${error.javaClass.simpleName}",
                )
                onProgress(
                    PhoneOfflineBundleProgress(
                        phase = phase,
                        bytesDownloaded = resumeOffset,
                        detail = applicationContext.getString(R.string.offline_bundle_reconnecting),
                    ),
                )
                delay(IO_RETRY_DELAY_MILLIS * retryCount)
            },
        ) {
            downloadToTemporaryAttempt(url, temporary, phase, onProgress, onResponseMetadata)
        }
    }

    @Suppress(
        "CyclomaticComplexMethod",
        "LongMethod",
        "LoopWithTooManyJumpStatements",
        "NestedBlockDepth",
        "ThrowsCount",
    ) // Handles the small HTTP response matrix needed for safe resume.
    private suspend fun downloadToTemporaryAttempt(
        url: String,
        temporary: File,
        phase: PhoneOfflineBundlePhase,
        onProgress: (PhoneOfflineBundleProgress) -> Unit,
        onResponseMetadata: ((HttpURLConnection, Long?) -> Unit)?,
    ): Long {
        var rangeRestartCount = 0
        while (true) {
            currentCoroutineContext().ensureActive()
            val resumeOffset = temporary.length().takeIf { it > 0L } ?: 0L
            val connection = openConnection(url, resumeOffset)
            activeConnections += connection
            try {
                val responseCode = connection.responseCode
                if (resumeOffset > 0L && responseCode == HttpURLConnection.HTTP_OK) {
                    if (!temporary.delete()) {
                        throw PhoneOfflineBundleDownloadException(PhoneOfflineBundleFailure.STORAGE)
                    }
                    rangeRestartCount += 1
                    if (rangeRestartCount > MAX_RANGE_RESTARTS) {
                        throw PhoneOfflineBundleDownloadException(PhoneOfflineBundleFailure.HTTP)
                    }
                    continue
                }
                if (resumeOffset > 0L && responseCode == 416) {
                    if (!temporary.delete()) {
                        throw PhoneOfflineBundleDownloadException(PhoneOfflineBundleFailure.STORAGE)
                    }
                    rangeRestartCount += 1
                    if (rangeRestartCount > MAX_RANGE_RESTARTS) {
                        throw PhoneOfflineBundleDownloadException(PhoneOfflineBundleFailure.HTTP)
                    }
                    continue
                }
                if (responseCode != HttpURLConnection.HTTP_OK && responseCode != HttpURLConnection.HTTP_PARTIAL) {
                    throw PhoneOfflineHttpException(responseCode, url)
                }
                val append = resumeOffset > 0L && responseCode == HttpURLConnection.HTTP_PARTIAL
                val initialBytes = if (append) resumeOffset else 0L
                if (!append && resumeOffset > 0L && !temporary.delete()) {
                    throw PhoneOfflineBundleDownloadException(PhoneOfflineBundleFailure.STORAGE)
                }
                val responseBytes = connection.contentLengthLong.takeIf { it > 0L }
                val totalBytes = responseBytes?.let { it + initialBytes }
                onResponseMetadata?.invoke(connection, totalBytes)
                onProgress(
                    PhoneOfflineBundleProgress(
                        phase = phase,
                        bytesDownloaded = initialBytes,
                        totalBytes = totalBytes,
                    ),
                )
                connection.inputStream.use { input ->
                    FileOutputStream(temporary, append).use { output ->
                        input.copyWithProgress(output, responseBytes) { bytes ->
                            onProgress(
                                PhoneOfflineBundleProgress(
                                    phase = phase,
                                    bytesDownloaded = initialBytes + bytes,
                                    totalBytes = totalBytes,
                                ),
                            )
                        }
                    }
                }
                if (totalBytes != null && temporary.length() != totalBytes) {
                    throw IOException(
                        applicationContext.getString(
                            R.string.offline_bundle_incomplete_download_for_value_value_value_bytes,
                            temporary.name,
                            temporary.length(),
                            totalBytes,
                        ),
                    )
                }
                return temporary.length()
            } finally {
                activeConnections -= connection
                connection.disconnect()
            }
        }
    }

    suspend fun fetchRemoteMetadataOrNull(
        request: PhoneOfflineRemoteFileRequest,
    ): PhoneOfflineRemoteFileMetadata? =
        runCatching {
            withContext(Dispatchers.IO) {
                val connection =
                    (URI(request.url).toURL().openConnection() as HttpURLConnection).apply {
                        requestMethod = "HEAD"
                        connectTimeout = CONNECT_TIMEOUT_MILLIS
                        readTimeout = READ_TIMEOUT_MILLIS
                        instanceFollowRedirects = true
                        useCaches = false
                        setRequestProperty("Accept-Encoding", "identity")
                        setRequestProperty("User-Agent", userAgent)
                    }
                activeConnections += connection
                try {
                    val responseCode = connection.responseCode
                    if (responseCode == HttpURLConnection.HTTP_NOT_FOUND) {
                        connection.phoneOfflineRemoteMetadata(
                            request.url,
                            request.fileName,
                            httpStatusCode = responseCode,
                        )
                    } else {
                        if (responseCode !in
                            200..399
                        ) {
                            throw IOException(
                                applicationContext.getString(
                                    R.string.offline_bundle_http_value_for_value,
                                    responseCode,
                                    request.url,
                                ),
                            )
                        }
                        connection.phoneOfflineRemoteMetadata(request.url, request.fileName)
                    }
                } finally {
                    activeConnections -= connection
                    connection.disconnect()
                }
            }
        }.onFailure { if (it is CancellationException) throw it }.getOrNull()

    private fun openConnection(
        url: String,
        resumeOffset: Long = 0L,
    ): HttpURLConnection =
        (URI(url).toURL().openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MILLIS
            readTimeout = READ_TIMEOUT_MILLIS
            instanceFollowRedirects = true
            useCaches = false
            setRequestProperty("Accept-Encoding", "identity")
            setRequestProperty("User-Agent", userAgent)
            if (resumeOffset > 0L) setRequestProperty("Range", "bytes=$resumeOffset-")
        }
}

internal fun HttpURLConnection.phoneOfflineRemoteMetadata(
    url: String,
    fileName: String,
    contentLengthOverride: Long? = null,
    httpStatusCode: Int? = null,
): PhoneOfflineRemoteFileMetadata =
    PhoneOfflineRemoteFileMetadata(
        url = url,
        fileName = fileName,
        entityTag = getHeaderField("ETag")?.takeIf(String::isNotBlank),
        lastModifiedMillis = getHeaderFieldDate("Last-Modified", -1L).takeIf { it >= 0L },
        contentLengthBytes = contentLengthOverride ?: contentLengthLong.takeIf { it > 0L },
        httpStatusCode = httpStatusCode,
    )

internal class PhoneOfflineBundleDownloadException(
    val reason: PhoneOfflineBundleFailure,
) : IOException()

internal class PhoneOfflineHttpException(
    val statusCode: Int,
    url: String,
) : IOException("HTTP $statusCode for $url")

internal fun isPhoneOfflineRemoteUnavailable(
    error: Throwable,
): Boolean = error is PhoneOfflineHttpException && isPhoneOfflineRemoteUnavailableStatus(error.statusCode)

internal fun isPhoneOfflineRemoteUnavailableStatus(
    statusCode: Int,
): Boolean = statusCode == HttpURLConnection.HTTP_NOT_FOUND

internal fun downloadFailure(
    reason: PhoneOfflineBundleFailure,
): Nothing = throw PhoneOfflineBundleDownloadException(reason)

internal suspend fun InputStream.copyWithProgress(
    output: OutputStream,
    totalBytes: Long?,
    onBytesCopied: (Long) -> Unit,
) {
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var copied = 0L
    var lastReported = 0L
    while (true) {
        currentCoroutineContext().ensureActive()
        val count = read(buffer)
        if (count < 0) break
        output.write(buffer, 0, count)
        copied += count
        if (copied - lastReported >= PROGRESS_STEP_BYTES || copied == totalBytes) {
            lastReported = copied
            onBytesCopied(copied)
        }
    }
    if (copied != lastReported) onBytesCopied(copied)
}
