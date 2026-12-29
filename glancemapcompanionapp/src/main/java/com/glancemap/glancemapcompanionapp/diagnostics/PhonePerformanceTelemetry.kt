package com.glancemap.glancemapcompanionapp.diagnostics

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.view.FrameMetrics
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.math.roundToLong

internal const val PHONE_FRAMES_TAG = "PhoneFrames"
internal const val PHONE_ONLINE_MAP_TAG = "PhoneOnlineMap"

/** The map's periodic capture checkpoint (every 5 s) also writes the summaries, so a window is 5 s at most. */
private const val SUMMARY_WINDOW_NANOS = 5_000_000_000L

/** Frames this soon after the last camera move count as drawn while the map moves. */
private const val MAP_MOVING_HOLD_NANOS = 500_000_000L
private const val NANOS_PER_MS = 1_000_000.0
private const val MIN_REFRESH_HZ = 30f
private const val BYTES_PER_KB = 1024L
private const val BYTES_PER_MB = 1024L * 1024L

/**
 * Smoothness telemetry inside a user-started debug capture, so a walk through the app on a slow phone
 * shows where it stutters. While a capture runs (and battery-only mode is off) the activity's window
 * reports every drawn frame on a background thread. Frames are grouped by the open screen ([setScreen])
 * and whether the map was moving ([noteMapMoving]); every 10 s one `event=frames` line per group gives
 * the count of slow and frozen frames, the worst frame and the 90th percentile. A screen change logs
 * `event=screen_open` with the time to its first drawn frame, and a show/hide toggle `event=toggle`.
 * Online map requests (`event=requests`) are counted alongside. Nothing is registered, and nothing is
 * logged, without a capture.
 */
internal object PhonePerformanceTelemetry {
    private val lock = Any()
    private val buckets = LinkedHashMap<String, PhoneFrameStats>()
    private var budgetMs = 1_000.0 / 60.0
    private var screen = "map"
    private var pendingMarkAtNanos = 0L
    private var pendingMark: String? = null
    private var movingRenderer: String? = null
    private var movingAtNanos = Long.MIN_VALUE
    private var windowStartNanos = 0L
    private var sessionId: Long? = null
    private var removeStopListener: (() -> Unit)? = null
    private var requests = PhoneOnlineRequestStats()
    private val handler: Handler by lazy {
        Handler(HandlerThread("phone-frame-telemetry").apply { start() }.looper)
    }

    private val watchdog by lazy {
        PhoneMainThreadWatchdog(
            checks = handler,
            describeScreen = {
                val now = System.nanoTime()
                synchronized(lock) { screenAndMap(screen, movingRenderer, now - movingAtNanos) }
            },
            log = { message -> if (isCollecting()) PhoneDebugCapture.log(PHONE_FRAMES_TAG, message) },
        )
    }

    /** True while frames and requests are being collected. */
    fun isCollecting(): Boolean = PhoneDebugCapture.isActive() && !PhoneBatteryTelemetry.isBatteryOnly()

    /** Listens to the activity's frames only while a capture runs and the activity is started. */
    fun attach(activity: ComponentActivity) {
        val listener = Window.OnFrameMetricsAvailableListener { _, metrics, _ -> onFrame(metrics) }
        activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.STARTED) {
                try {
                    PhoneDebugCapture.state
                        .map { it.active }
                        .distinctUntilChanged()
                        .collect { active ->
                            runCatching { activity.window.removeOnFrameMetricsAvailableListener(listener) }
                            watchdog.stop()
                            if (active && !PhoneBatteryTelemetry.isBatteryOnly()) {
                                budgetMs = 1_000.0 / refreshRate(activity)
                                logPhoneDevice(activity, budgetMs)
                                activity.window.addOnFrameMetricsAvailableListener(listener, handler)
                                watchdog.start()
                            }
                        }
                } finally {
                    watchdog.stop()
                }
            }
            runCatching { activity.window.removeOnFrameMetricsAvailableListener(listener) }
        }
    }

    /** The open screen, as [phonePerformanceScreenName] names it; a change starts a screen-open timing. */
    fun setScreen(name: String) {
        synchronized(lock) {
            if (name == screen) return
            screen = name
            if (isCollecting()) {
                pendingMark = "event=screen_open screen=$name"
                pendingMarkAtNanos = System.nanoTime()
            }
        }
    }

    /** A show/hide toggle; logs `event=toggle name=…` with the time until the next frame is drawn. */
    fun markToggle(name: String) {
        if (!isCollecting()) return
        synchronized(lock) {
            pendingMark = "event=toggle name=$name"
            pendingMarkAtNanos = System.nanoTime()
        }
    }

    /** A camera move on [renderer]; frames drawn within half a second count as drawn while the map moves. */
    fun noteMapMoving(renderer: String) {
        if (!isCollecting()) return
        synchronized(lock) {
            movingRenderer = renderer
            movingAtNanos = System.nanoTime()
        }
    }

    /** One online map request (tile, style, glyph or sprite) through MapLibre's HTTP client. */
    fun recordOnlineRequest(
        durationMs: Long,
        failed: Boolean,
        bytes: Long,
        cancelled: Boolean = false,
    ) {
        if (!isCollecting()) return
        synchronized(lock) { requests.add(durationMs, failed, bytes, cancelled) }
    }

    /** Writes the partial window, for the capture's stop and checkpoint. */
    fun checkpoint() {
        synchronized(lock) { flushLocked(System.nanoTime()) }
    }

    private fun onFrame(metrics: FrameMetrics) {
        val active = PhoneDebugCapture.activeSessionId() ?: return
        if (PhoneBatteryTelemetry.isBatteryOnly()) return
        val totalNanos = metrics.getMetric(FrameMetrics.TOTAL_DURATION)
        val vsyncNanos = metrics.getMetric(FrameMetrics.INTENDED_VSYNC_TIMESTAMP)
        synchronized(lock) {
            if (sessionId != active) startSessionLocked(active, vsyncNanos)
            val key = screenAndMap(screen, movingRenderer, vsyncNanos - movingAtNanos)
            val totalMs = totalNanos / NANOS_PER_MS
            val stages = phoneFrameStages(metrics)
            val built = phoneFrameBuilds.take(vsyncNanos + (stages.mainThreadMs * NANOS_PER_MS).roundToLong())
            buckets.getOrPut(key) { PhoneFrameStats(budgetMs) }.add(totalMs, stages, built)
            if (totalMs >= PHONE_FROZEN_FRAME_MS) {
                logFrames(sessionId, "event=frozen_frame $key total_ms=${totalMs.roundToLong()} ${stages.describe()}")
            }
            val mark = pendingMark
            if (mark != null && vsyncNanos >= pendingMarkAtNanos) {
                val firstFrameMs = ((vsyncNanos + totalNanos - pendingMarkAtNanos) / NANOS_PER_MS).roundToLong()
                logFrames(sessionId, "$mark first_frame_ms=${firstFrameMs.coerceAtLeast(0L)}")
                pendingMark = null
            }
            if (vsyncNanos - windowStartNanos >= SUMMARY_WINDOW_NANOS) flushLocked(vsyncNanos)
        }
    }

    private fun startSessionLocked(
        active: Long,
        nowNanos: Long,
    ) {
        sessionId = active
        buckets.clear()
        requests = PhoneOnlineRequestStats()
        phoneFrameBuilds.clear()
        windowStartNanos = nowNanos
        if (removeStopListener == null) removeStopListener = PhoneDebugCapture.addBeforeStopListener(::checkpoint)
        logFrames(
            sessionId,
            "event=frames_start window_s=${SUMMARY_WINDOW_NANOS / 1_000_000_000L} budget_ms=${budgetMs.roundToInt()}",
        )
    }

    private fun flushLocked(nowNanos: Long) {
        if (sessionId == null || sessionId != PhoneDebugCapture.activeSessionId()) return
        buckets.forEach { (key, stats) -> stats.describe()?.let { logFrames(sessionId, "event=frames $key $it") } }
        buckets.clear()
        requests.describe()?.let { PhoneDebugCapture.log(PHONE_ONLINE_MAP_TAG, "event=requests $it") }
        requests = PhoneOnlineRequestStats()
        windowStartNanos = nowNanos
    }
}

/** The group a frame or a freeze belongs to; [renderer] last moved the map [sinceMovedNanos] ago. */
private fun screenAndMap(
    screen: String,
    renderer: String?,
    sinceMovedNanos: Long,
): String {
    val moving = renderer?.takeIf { sinceMovedNanos <= MAP_MOVING_HOLD_NANOS }
    return "screen=$screen map=${moving?.let { "moving_$it" } ?: "still"}"
}

private fun logFrames(
    sessionId: Long?,
    message: String,
) {
    PhoneDebugCapture.log(PHONE_FRAMES_TAG, message, expectedSessionId = sessionId)
}

@Suppress("DEPRECATION") // Display.getRefreshRate through the window manager is the API 26–29 path.
private fun refreshRate(activity: ComponentActivity): Float {
    val display =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) activity.display else activity.windowManager.defaultDisplay
    return display?.refreshRate?.takeIf { it >= MIN_REFRESH_HZ } ?: 60f
}

/** The phone's memory, cores and screen, so captures from different phones can be compared. */
private fun logPhoneDevice(
    context: Context,
    budgetMs: Double,
) {
    val manager = context.getSystemService(ActivityManager::class.java) ?: return
    val memory = ActivityManager.MemoryInfo().also(manager::getMemoryInfo)
    val metrics = context.resources.displayMetrics
    PhoneDebugCapture.log(
        PHONE_FRAMES_TAG,
        "event=device ram_mb=${memory.totalMem / BYTES_PER_MB} low_ram=${manager.isLowRamDevice} " +
            "app_heap_mb=${manager.memoryClass} cores=${Runtime.getRuntime().availableProcessors()} " +
            "screen_dp=${(metrics.widthPixels / metrics.density).roundToInt()}x" +
            "${(metrics.heightPixels / metrics.density).roundToInt()} density=${metrics.density} " +
            "refresh_hz=${(1_000.0 / budgetMs).roundToInt()}",
    )
}

/** Online map requests in one summary window: count, failures, time and size. */
internal class PhoneOnlineRequestStats {
    private var count = 0
    private var failed = 0
    private var cancelled = 0
    private var totalMs = 0L
    private var maxMs = 0L
    private var bytes = 0L

    /** A cancelled request is counted apart and left out of the timings. */
    fun add(
        durationMs: Long,
        failed: Boolean,
        bytes: Long,
        cancelled: Boolean = false,
    ) {
        if (cancelled) {
            this.cancelled += 1
            return
        }
        count += 1
        if (failed) this.failed += 1
        totalMs += durationMs.coerceAtLeast(0L)
        maxMs = maxOf(maxMs, durationMs)
        this.bytes += bytes.coerceAtLeast(0L)
    }

    /** `count=… failed=… cancelled=… avg_ms=… max_ms=… kb=…`, or null without a request. */
    fun describe(): String? =
        when {
            count == 0 && cancelled == 0 -> null
            count == 0 -> "count=0 failed=0 cancelled=$cancelled"
            else ->
                "count=$count failed=$failed cancelled=$cancelled avg_ms=${totalMs / count} max_ms=$maxMs " +
                    "kb=${bytes / BYTES_PER_KB}"
        }
}
