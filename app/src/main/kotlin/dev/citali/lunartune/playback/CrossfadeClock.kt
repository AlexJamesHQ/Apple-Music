/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.playback

/**
 * Whether a crossfade is in flight, for work that lives outside the service.
 *
 * A fade is the one moment where the frame budget is already spent: artwork, lyrics, canvas,
 * the queue page and the notification all want to update while two players run. Everything that
 * is only decoration asks this first and lands after the fade instead of during it.
 *
 * Deliberately a plain volatile flag rather than a flow: the callers are background lookups that
 * just want to wait, and a look that gets stuck is bounded by [MAX_ACTIVE_MS] so a crash between
 * begin and end cannot silence decoration forever.
 */
object CrossfadeClock {
    private const val MAX_ACTIVE_MS = 25_000L

    @Volatile private var activeUntilMs = 0L

    fun setActive(active: Boolean) {
        activeUntilMs = if (active) System.currentTimeMillis() + MAX_ACTIVE_MS else 0L
    }

    fun isActive(): Boolean = activeUntilMs > System.currentTimeMillis()
}
