package com.glancemap.glancemapcompanionapp.discovery.bavaria

import android.content.Context
import android.net.ConnectivityManager
import androidx.core.content.edit
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDownloadDiagnostics
import com.glancemap.glancemapcompanionapp.discovery.TrailOrigin
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundleHttpClient
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundlePhase
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineRemoteFileRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

/** The last answer to "is there a newer file?". */
internal enum class BavariaCheck { RUNNING, NEWEST, NEWER, FAILED }

internal data class BavariaTrailsState(
    /** The trails in use; null when there are none on the phone. */
    val file: BavariaTrailFile? = null,
    val bytes: Long = 0,
    /** What is going on now. */
    val step: BavariaStep? = null,
    val problem: BavariaProblem? = null,
    /** A stopped download can go on from here. */
    val partialBytes: Long = 0,
    val check: BavariaCheck? = null,
    /** The hiker does not want to see the offer in Find trails. */
    val declined: Boolean = false,
) {
    /** There is something to say besides the offer itself. */
    val hasNews: Boolean
        get() = file != null || step != null || problem != null || partialBytes > 0
}

/**
 * The downloaded trails of Bavaria for the whole app: one download at a time, which goes on while the app is in the
 * background and is taken up again when Android stopped it.
 */
internal class BavariaTrails private constructor(
    private val context: Context,
) {
    private val transfer = BavariaHttp(context)
    private val download =
        BavariaDownload(
            File(context.filesDir, "bavaria-trails"),
            transfer,
            log = { PhoneDownloadDiagnostics.log(TAG, it) },
        )
    private val preferences = context.getSharedPreferences("bavaria_trails", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Held by whatever changes the files. */
    private val files = Mutex()
    private val mutableState = MutableStateFlow(BavariaTrailsState())
    val state = mutableState.asStateFlow()
    private val mutableReady = MutableStateFlow(emptySet<TrailOrigin>())

    /** [TrailOrigin.BAVARIA] while its trails are on the phone. */
    val ready = mutableReady.asStateFlow()

    init {
        scope.launch { files.withLock { readFiles() } }
    }

    /** Also takes up a stopped download, even while Android would wait with it. */
    fun start() {
        if (state.value.step != null) return
        preferences.edit { remove(DECLINED) }
        mutableState.update { it.copy(step = BavariaStep.Waiting, problem = null, check = null, declined = false) }
        WorkManager.getInstance(context).enqueueUniqueWork(
            WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<BavariaTrailsWorker>().build(),
        )
    }

    /** Stops the download and forgets what it has. */
    fun cancel() {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        transfer.stop()
        scope.launch {
            files.withLock {
                download.discard()
                readFiles()
            }
        }
    }

    fun delete() {
        scope.launch {
            files.withLock {
                download.delete()
                readFiles()
            }
        }
    }

    fun checkForNewer() {
        mutableState.update { it.copy(check = BavariaCheck.RUNNING) }
        scope.launch {
            val check =
                when (download.hasNewer()) {
                    true -> BavariaCheck.NEWER
                    false -> BavariaCheck.NEWEST
                    null -> BavariaCheck.FAILED
                }
            // A download or a removal meanwhile makes the answer old.
            mutableState.update { if (it.check == BavariaCheck.RUNNING) it.copy(check = check) else it }
        }
    }

    fun decline() {
        preferences.edit { putBoolean(DECLINED, true) }
        mutableState.update { it.copy(declined = true) }
    }

    /** For the worker. A stop by Android leaves the files as they are for the next run. */
    suspend fun run() {
        files.withLock {
            var problem: BavariaProblem? = null
            try {
                download.run { step -> mutableState.update { it.copy(step = step, problem = null) } }
            } catch (failure: BavariaDownloadException) {
                PhoneDownloadDiagnostics.error(TAG, "Stopped problem=${failure.problem}", failure.cause)
                problem = failure.problem
            } finally {
                readFiles(problem)
            }
        }
    }

    private fun readFiles(problem: BavariaProblem? = null) {
        val file = download.installed()
        mutableState.value =
            BavariaTrailsState(
                file = file,
                bytes = download.installedBytes(),
                problem = problem,
                partialBytes = download.partialBytes(),
                declined = preferences.getBoolean(DECLINED, false),
            )
        mutableReady.value = if (file == null) emptySet() else setOf(TrailOrigin.BAVARIA)
    }

    companion object {
        @Volatile private var instance: BavariaTrails? = null

        fun get(context: Context): BavariaTrails =
            instance ?: synchronized(this) {
                instance ?: BavariaTrails(context.applicationContext).also { instance = it }
            }

        private const val TAG = "BavariaTrails"
        private const val WORK_NAME = "bavaria-trails"
        private const val DECLINED = "declined"
    }
}

/** The size told before the server is asked anything. */
internal const val BAVARIA_DOWNLOAD_BYTES = 79_000_000L
internal const val BAVARIA_KEPT_BYTES = 5_000_000L

internal fun Context.isOnMeteredNetwork(): Boolean {
    val connection = getSystemService(ConnectivityManager::class.java)
    return connection?.isActiveNetworkMetered == true
}

internal class BavariaTrailsWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        BavariaTrails.get(applicationContext).run()
        return Result.success()
    }
}

private class BavariaHttp(
    context: Context,
) : BavariaTransfer {
    private val http = PhoneOfflineBundleHttpClient(context, userAgent = "GlanceMapCompanion/1")

    fun stop() = http.cancelActiveConnections()

    override suspend fun published(): BavariaRemoteFile? {
        val remote = http.fetchRemoteMetadataOrNull(PhoneOfflineRemoteFileRequest(ARCHIVE_URL, "wanderwege_shape.zip"))
        val bytes = remote?.contentLengthBytes
        val changed = remote?.lastModifiedMillis
        return if (bytes == null || changed == null) null else BavariaRemoteFile(bytes, changed)
    }

    override suspend fun download(
        partial: File,
        onBytes: (Long) -> Unit,
    ) {
        http.downloadToTemporary(
            url = ARCHIVE_URL,
            temporary = partial,
            phase = PhoneOfflineBundlePhase.DOWNLOADING_MAP,
            resetPartial = false,
            onProgress = { onBytes(it.bytesDownloaded) },
        )
    }

    private companion object {
        const val ARCHIVE_URL = "https://geodaten.bayern.de/odd/m/2/freizeitwege/wanderwege/shape/wanderwege_shape.zip"
    }
}
