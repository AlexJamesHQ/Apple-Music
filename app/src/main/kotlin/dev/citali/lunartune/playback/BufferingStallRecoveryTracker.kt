/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * © 2026 ΛLΞX JΛMΞS — github.com/AlexJamesHQ (fork modifications, GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.playback

/**
 * Tracks the two recovery attempts allowed during one continuous buffering stall: first an
 * unthrottled URL, then the same resolve through a different InnerTube client.
 */
internal class BufferingStallRecoveryTracker {
    private var attemptedMediaId: String? = null
    private var attemptCount = 0

    /** True once any recovery has been tried for this item. */
    fun hasAttemptedRecovery(mediaId: String): Boolean = attemptsFor(mediaId) >= 1

    /** True once the cross-client attempt has been made, which is the end of the road. */
    fun hasAttemptedCrossClientRecovery(mediaId: String): Boolean = attemptsFor(mediaId) >= MaxAttempts

    fun registerRecoveryAttempt(mediaId: String): Boolean {
        if (attemptsFor(mediaId) >= 1) return false
        attemptedMediaId = mediaId
        attemptCount = 1
        return true
    }

    /** Allowed only when the unthrottled attempt has already happened and nothing follows it. */
    fun registerCrossClientAttempt(mediaId: String): Boolean {
        if (attemptsFor(mediaId) != 1) return false
        attemptCount = MaxAttempts
        return true
    }

    fun onPlaybackRecovered(mediaId: String?) {
        if (mediaId != null && attemptedMediaId == mediaId) {
            attemptedMediaId = null
            attemptCount = 0
        }
    }

    fun onMediaItemChanged(mediaId: String?) {
        if (attemptedMediaId != mediaId) {
            attemptedMediaId = null
            attemptCount = 0
        }
    }

    private fun attemptsFor(mediaId: String): Int = if (attemptedMediaId == mediaId) attemptCount else 0

    private companion object {
        const val MaxAttempts = 2
    }
}
