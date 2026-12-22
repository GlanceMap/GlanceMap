package com.glancemap.glancemapcompanionapp.diagnostics

import android.os.Handler
import android.os.Looper
import android.os.SystemClock

private const val CHECK_INTERVAL_MS = 250L
private const val BYTES_PER_MB = 1024L * 1024L

/** How long the main thread must be stuck before each stack sample; a long freeze is sampled again. */
private val SAMPLE_AFTER_MS = longArrayOf(700L, 2_000L, 5_000L)

/** The innermost calls are always kept, further out only those that are not Android's or Java's own. */
private const val INNERMOST_CALLS = 5
private const val MAXIMUM_CALLS = 20
private val PLATFORM_PACKAGES = listOf("android.", "com.android.", "java.", "dalvik.", "sun.", "libcore.")

/**
 * Says what the app was doing when it froze. While a debug capture runs, a task is posted to the main thread
 * every [CHECK_INTERVAL_MS]; when it is not run in time, the main thread's current calls are logged:
 *
 * - `event=main_blocked blocked_ms=… thread=… heap_mb=… … calls=…` during the freeze;
 * - `event=main_unblocked blocked_ms=… main_cpu_ms=…` after it. A CPU time near the blocked time means the main
 *   thread was working, one near zero that it waited for a lock, a disk or another thread.
 *
 * Only class, method and line are logged, never values. A release build has shortened names, which that build's
 * mapping file turns back. [checks] is the background thread's handler, and all state belongs to its thread.
 */
internal class PhoneMainThreadWatchdog(
    private val checks: Handler,
    private val describeScreen: () -> String,
    private val log: (String) -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    private var run = 0
    private var block = PhoneMainThreadBlock()

    fun start() {
        checks.post {
            run += 1
            block = PhoneMainThreadBlock()
            check(run)
        }
    }

    fun stop() {
        checks.post { run += 1 }
    }

    private fun check(checkedRun: Int) {
        if (checkedRun != run) return
        val now = SystemClock.uptimeMillis()
        if (block.ask(now)) {
            main.post {
                val answeredAt = SystemClock.uptimeMillis()
                val cpuMs = SystemClock.currentThreadTimeMillis()
                checks.post { if (checkedRun == run) block.answer(answeredAt, cpuMs)?.let(log) }
            }
        } else {
            block.sampleDue(now)?.let(::logBlocked)
        }
        checks.postDelayed({ check(checkedRun) }, CHECK_INTERVAL_MS)
    }

    private fun logBlocked(blockedMs: Long) {
        val thread = Looper.getMainLooper().thread
        val calls = phoneMainThreadCalls(thread.stackTrace)
        val runtime = Runtime.getRuntime()
        val heapMb = (runtime.totalMemory() - runtime.freeMemory()) / BYTES_PER_MB
        log(
            "event=main_blocked blocked_ms=$blockedMs thread=${thread.state} heap_mb=$heapMb " +
                "${describeScreen()} calls=$calls",
        )
    }
}

/** One question to the main thread at a time, and how long it has gone unanswered. */
internal class PhoneMainThreadBlock {
    private var askedAtMs: Long? = null
    private var samples = 0
    private var cpuAtLastAnswerMs: Long? = null

    /** True when a new question should be posted; false while the last one is still unanswered. */
    fun ask(nowMs: Long): Boolean {
        if (askedAtMs != null) return false
        askedAtMs = nowMs
        samples = 0
        return true
    }

    /** The time blocked so far when a stack sample is due, otherwise null. */
    fun sampleDue(nowMs: Long): Long? {
        val blockedMs = nowMs - (askedAtMs ?: return null)
        val passed = SAMPLE_AFTER_MS.count { blockedMs >= it }
        val due = passed > samples
        samples = passed
        return blockedMs.takeIf { due }
    }

    /** The line to log when this answer ends a freeze, otherwise null. */
    fun answer(
        answeredAtMs: Long,
        mainCpuMs: Long,
    ): String? {
        val blockedMs = answeredAtMs - (askedAtMs ?: return null)
        val usedCpuMs = cpuAtLastAnswerMs?.let { mainCpuMs - it }
        askedAtMs = null
        cpuAtLastAnswerMs = mainCpuMs
        return "event=main_unblocked blocked_ms=$blockedMs main_cpu_ms=${usedCpuMs ?: "na"}"
            .takeIf { blockedMs >= SAMPLE_AFTER_MS.first() }
    }
}

/** `class.method:line` from the innermost call outwards, separated by `<`. */
internal fun phoneMainThreadCalls(stack: Array<StackTraceElement>): String =
    stack
        .filterIndexed { index, call ->
            index < INNERMOST_CALLS || PLATFORM_PACKAGES.none(call.className::startsWith)
        }.take(MAXIMUM_CALLS)
        .joinToString("<") { call ->
            val line = if (call.isNativeMethod) "native" else call.lineNumber.toString()
            "${call.className}.${call.methodName}:$line"
        }.ifEmpty { "none" }
