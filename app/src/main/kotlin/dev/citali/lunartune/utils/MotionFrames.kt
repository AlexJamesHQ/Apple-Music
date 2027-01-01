/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * © 2026 ΛLΞX JΛMΞS — github.com/AlexJamesHQ (fork modifications, GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.utils

import android.content.Context
import android.os.Debug
import android.view.Choreographer
import android.view.WindowManager
import timber.log.Timber
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * Live frame timing, for judging motion on the frames it actually produced.
 *
 * With the "log slow frames" switch on, every frame the app draws is timed and a summary lands
 * every few seconds. Both show up in Debug Logs under the "Motion" tag, which is where motion
 * work is checked - a spring that looks good in isolation but drops frames on the way in shows up
 * here as a number.
 *
 * ### What counts as a slow frame
 *
 * A budget alone is not a verdict. The panel's refresh rate is the *fastest* the device can go,
 * not the rate the app is composing at: on a 90 Hz panel an app that renders a steady 60 fps
 * produces 16.7 ms frames forever, and calling every one of them a dropped frame says nothing
 * about jank - it just says "this screen is not 90 Hz right now". So the threshold is
 * `max(panel budget, what this app is actually achieving) * 1.5`, where "actually achieving" is
 * the median interval of the previous window. A 60 fps screen then has a ~25 ms threshold and only
 * real hitches cross it, while a screen that is truly running at the panel rate keeps the tight
 * budget. Both numbers are in the summary line, so a report can always be read back.
 *
 * ### Why the logging is not on the frame thread
 *
 * A slow frame is the wrong moment to write to logcat: the write itself costs time on the thread
 * that just proved it is too slow, and a burst of them turns a bad second into a worse one. The
 * frame callback therefore only bumps a few atomics, and a single background thread drains them
 * every [FlushIntervalMs].
 *
 * ### What the summary carries
 *
 * The numbers that explain most slow frames on real hardware: how many GCs ran in the window and
 * how long they took, how much the heap grew, and - when the platform exposes it - how many bytes
 * the window allocated. A window that drops a third of its frames next to "gc 4 (912ms), heap
 * +21MB, alloc 38MB" is an allocation problem, not an animation problem; guessing between the two
 * is what this whole thing is for.
 *
 * Costs one Choreographer callback per frame while on, and nothing at all while off.
 */
object MotionFrames {
    const val Tag = "Motion"

    private const val BytesPerMb = 1024L * 1024L

    /** how often the running summary is written */
    private const val SummaryEveryNanos = 5_000_000_000L

    /** how often the background thread drains the counters the frame callback fills */
    private const val FlushIntervalMs = 2_000L

    private const val NanosPerMs = 1_000_000L

    /** 1 ms resolution, so the median of a window is read straight off a small histogram */
    private const val HistogramBucketNanos = NanosPerMs
    private const val HistogramBuckets = 128

    /** a frame counts as slow at this multiple of its threshold, see the class comment */
    private const val SlowFrameFactor = 3L // over 2, kept as integers to stay off the FPU per frame

    private val flushExecutor: ScheduledExecutorService =
        Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "motion-log").apply { isDaemon = true }
        }

    // --- filled by the frame callback on the main thread, drained by the logger thread --------

    private val pendingSlowFrames = AtomicInteger(0)
    private val pendingSlowWorstNanos = AtomicLong(0L)
    private val pendingSummary = AtomicReference<Summary?>(null)

    // --- main-thread state -------------------------------------------------------------------

    private var running = false
    private var flushScheduled = false
    private var flusher: java.util.concurrent.ScheduledFuture<*>? = null

    private var panelHz = 60f
    private var panelBudgetNanos = 16_666_667L

    /**
     * The threshold frames are judged against. Starts at the panel budget and is widened to the
     * app's own steady rate at the end of every window - see the class comment.
     */
    private var frameThresholdNanos = 16_666_667L * 3L / 2L

    private val intervalHistogram = IntArray(HistogramBuckets)
    private var histogramSamples = 0

    private var lastFrameNanos = 0L
    private var windowStartNanos = 0L
    private var framesInWindow = 0
    private var longFramesInWindow = 0
    private var worstFrameNanos = 0L

    private var windowGcCount = 0L
    private var windowGcTimeMs = 0L
    private var lastGcCount = 0L
    private var lastGcTimeMs = 0L
    private var windowStartHeapBytes = 0L
    private var windowStartAllocatedBytes = -1L
    private var gcStatsUsable = false
    private var allocationStatsUsable = false

    private val callback =
        object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (!running) return
                record(frameTimeNanos)
                runCatching { Choreographer.getInstance().postFrameCallback(this) }
            }
        }

    /** starts timing frames, or does nothing if it's already running */
    fun start(context: Context) {
        if (running) return
        running = true
        readRefreshRate(context)
        frameThresholdNanos = panelBudgetNanos * SlowFrameFactor / 2L
        lastFrameNanos = 0L
        gcStatsUsable = true
        allocationStatsUsable = true
        lastGcCount = runtimeStat("art.gc.gc-count")
        lastGcTimeMs = runtimeStat("art.gc.gc-time")
        if (lastGcCount < 0 || lastGcTimeMs < 0) gcStatsUsable = false
        startWindow(0L)
        scheduleFlush()
        Timber.tag(Tag).i(
            "Frame timing on: %.1f Hz panel, panel budget %dms, jank threshold %dms",
            panelHz,
            panelBudgetNanos / NanosPerMs,
            frameThresholdNanos / NanosPerMs,
        )
        runCatching { Choreographer.getInstance().postFrameCallback(callback) }
    }

    fun stop() {
        if (!running) return
        running = false
        runCatching { Choreographer.getInstance().removeFrameCallback(callback) }
        // a summary on the way out, so a session's numbers aren't lost by turning the switch off
        if (framesInWindow > 0) {
            publishSummary(prefix = "Frame timing off")
        }
        flusher?.cancel(false)
        flusher = null
        flushScheduled = false
        // the final summary was only handed over, not written: drain it before the thread idles
        flushExecutor.execute { flushPending() }
    }

    private fun record(frameTimeNanos: Long) {
        val previous = lastFrameNanos
        lastFrameNanos = frameTimeNanos
        if (previous == 0L) return

        val deltaNanos = frameTimeNanos - previous
        bucketOf(deltaNanos)

        framesInWindow++
        if (deltaNanos > frameThresholdNanos) {
            longFramesInWindow++
            if (deltaNanos > worstFrameNanos) worstFrameNanos = deltaNanos
            // Only counters move here: the formatting and the write happen off this thread, and
            // the flusher's own interval is what rate-limits the log lines.
            pendingSlowFrames.incrementAndGet()
            pendingSlowWorstNanos.accumulateAndGet(deltaNanos) { current, incoming ->
                if (incoming > current) incoming else current
            }
        }

        if (windowStartNanos == 0L) windowStartNanos = frameTimeNanos
        if (frameTimeNanos - windowStartNanos >= SummaryEveryNanos) {
            publishSummary(prefix = null)
            startWindow(frameTimeNanos)
        }
    }

    private fun bucketOf(deltaNanos: Long) {
        val bucket = (deltaNanos / HistogramBucketNanos).toInt().coerceIn(0, HistogramBuckets - 1)
        intervalHistogram[bucket]++
        histogramSamples++
    }

    private fun startWindow(atNanos: Long) {
        windowStartNanos = atNanos
        framesInWindow = 0
        longFramesInWindow = 0
        worstFrameNanos = 0L
        windowGcCount = 0L
        windowGcTimeMs = 0L
        windowStartHeapBytes = heapUsedBytes()
        windowStartAllocatedBytes = runtimeStat("art.gc.bytes-allocated")
        allocationStatsUsable = windowStartAllocatedBytes >= 0
        intervalHistogram.fill(0)
        histogramSamples = 0
    }

    /**
     * Snapshots the window into a value the logger thread can format, and re-reads the panel's
     * refresh rate: the device drops to 60 Hz whenever it likes (video playback, idle), so the
     * rate read at start-up is not the rate the frames were drawn at.
     */
    private fun publishSummary(prefix: String?) {
        if (framesInWindow <= 0) return
        val gcNow = runtimeStat("art.gc.gc-count")
        val gcTimeNow = runtimeStat("art.gc.gc-time")
        if (gcStatsUsable && gcNow >= lastGcCount && gcTimeNow >= lastGcTimeMs) {
            windowGcCount = gcNow - lastGcCount
            windowGcTimeMs = gcTimeNow - lastGcTimeMs
            lastGcCount = gcNow
            lastGcTimeMs = gcTimeNow
        }
        val allocatedNow = runtimeStat("art.gc.bytes-allocated")
        val allocatedBytes =
            if (allocationStatsUsable && allocatedNow >= windowStartAllocatedBytes && windowStartAllocatedBytes >= 0) {
                allocatedNow - windowStartAllocatedBytes
            } else {
                -1L
            }
        val heapNow = heapUsedBytes()
        val heapDeltaBytes = if (heapNow > 0 && windowStartHeapBytes > 0) heapNow - windowStartHeapBytes else 0L
        val medianNanos = medianIntervalNanos()

        pendingSummary.set(
            Summary(
                prefix = prefix,
                frames = framesInWindow,
                slowFrames = longFramesInWindow,
                worstNanos = worstFrameNanos,
                thresholdNanos = frameThresholdNanos,
                panelNanos = panelBudgetNanos,
                gcCount = windowGcCount,
                gcTimeMs = windowGcTimeMs,
                heapDeltaBytes = heapDeltaBytes,
                allocatedBytes = allocatedBytes,
                medianNanos = medianNanos,
            ),
        )

        // The window just closed is the best evidence of what this app is actually achieving, so
        // it sets the bar for the next one - clamped to the panel so a stalled window cannot make
        // the next one look fine.
        if (medianNanos > 0L) {
            val widened = medianNanos * SlowFrameFactor / 2L
            frameThresholdNanos = maxOf(panelBudgetNanos * SlowFrameFactor / 2L, widened)
        }
    }

    /** Median frame interval of the window just closed, off the histogram - no sorting, no alloc. */
    private fun medianIntervalNanos(): Long {
        if (histogramSamples <= 0) return 0L
        val halfway = histogramSamples / 2
        var seen = 0
        for (bucket in 0 until HistogramBuckets) {
            seen += intervalHistogram[bucket]
            if (seen > halfway) return bucket.toLong() * HistogramBucketNanos
        }
        return (HistogramBuckets - 1).toLong() * HistogramBucketNanos
    }

    private fun scheduleFlush() {
        if (flushScheduled) return
        flushScheduled = true
        flusher =
            flushExecutor.scheduleWithFixedDelay(
                { flushPending() },
                FlushIntervalMs,
                FlushIntervalMs,
                TimeUnit.MILLISECONDS,
            )
    }

    /** Runs on the logger thread: everything that formats a string or touches logcat happens here. */
    private fun flushPending() {
        runCatching {
            pendingSummary.getAndSet(null)?.let { summary -> logSummary(summary) }
            val slowCount = pendingSlowFrames.getAndSet(0)
            if (slowCount > 0) {
                val worst = pendingSlowWorstNanos.getAndSet(0L)
                Timber.tag(Tag).w(
                    "Slow frame %dms (threshold %dms, panel %dms) x%d since last report",
                    worst / NanosPerMs,
                    frameThresholdNanos / NanosPerMs,
                    panelBudgetNanos / NanosPerMs,
                    slowCount,
                )
            }
        }
    }

    private fun logSummary(summary: Summary) {
        val gcPart =
            if (gcStatsUsable) {
                "gc ${summary.gcCount} (${summary.gcTimeMs}ms)"
            } else {
                "gc unavailable"
            }
        val heapPart =
            if (summary.heapDeltaBytes != 0L) {
                "heap %+dMB".format(summary.heapDeltaBytes / BytesPerMb)
            } else {
                "heap +0MB"
            }
        val allocPart =
            if (summary.allocatedBytes >= 0L) {
                "alloc %dMB".format(summary.allocatedBytes / BytesPerMb)
            } else {
                "alloc unavailable"
            }
        val numbers =
            "%d frames (median %dms), %d slow (%s), worst %dms, threshold %dms, panel %dms | %s, %s, %s".format(
                summary.frames,
                summary.medianNanos / NanosPerMs,
                summary.slowFrames,
                share(summary.slowFrames, summary.frames),
                summary.worstNanos / NanosPerMs,
                summary.thresholdNanos / NanosPerMs,
                summary.panelNanos / NanosPerMs,
                gcPart,
                heapPart,
                allocPart,
            )
        val prefix = summary.prefix
        if (prefix == null) {
            Timber.tag(Tag).i("%s", numbers)
        } else {
            Timber.tag(Tag).i("%s: %s", prefix, numbers)
        }
    }

    private fun share(
        part: Int,
        whole: Int,
    ): String = if (whole <= 0) "0%" else "%.1f%%".format(part * 100f / whole)

    /** a single runtime counter, or -1 when the platform won't give it up */
    private fun runtimeStat(key: String): Long =
        runCatching { Debug.getRuntimeStat(key)?.toLongOrNull() ?: -1L }.getOrDefault(-1L)

    private fun heapUsedBytes(): Long =
        runCatching {
            val runtime = Runtime.getRuntime()
            runtime.totalMemory() - runtime.freeMemory()
        }.getOrDefault(0L)

    private fun readRefreshRate(context: Context) {
        val hz =
            runCatching {
                val manager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
                @Suppress("DEPRECATION")
                manager.defaultDisplay.refreshRate
            }.getOrDefault(60f)
        panelHz = if (hz.isFinite() && hz > 1f) hz else 60f
        panelBudgetNanos = (1_000_000_000.0 / panelHz).toLong()
    }

    /** A closed window, carried from the frame thread to the logger thread. */
    private class Summary(
        val prefix: String?,
        val frames: Int,
        val slowFrames: Int,
        val worstNanos: Long,
        val thresholdNanos: Long,
        val panelNanos: Long,
        val gcCount: Long,
        val gcTimeMs: Long,
        val heapDeltaBytes: Long,
        val allocatedBytes: Long,
        val medianNanos: Long,
    )
}
