/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * © 2026 ΛLΞX JΛMΞS — github.com/AlexJamesHQ (fork modifications, GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.utils

import android.os.SystemClock
import timber.log.Timber

/**
 * Names the work that made a frame late.
 *
 * "slow frame" on its own says nothing about who was responsible, so every job that is known to
 * be heavy on a song change measures itself and only speaks up when it actually cost a frame.
 */
object PerfProbe {
    const val TAG = "Performance"
    const val DEFAULT_THRESHOLD_MS = 24L

    inline fun <T> measure(
        label: String,
        thresholdMs: Long = DEFAULT_THRESHOLD_MS,
        block: () -> T,
    ): T {
        val startedAtMs = SystemClock.elapsedRealtime()
        try {
            return block()
        } finally {
            val tookMs = SystemClock.elapsedRealtime() - startedAtMs
            if (tookMs >= thresholdMs) {
                Timber.tag(TAG).w("%s cost %dms on this thread", label, tookMs)
            }
        }
    }
}
