/*
 * Apple-Music (2026)
 * © Rukamori — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.canvas

/**
 * A log sink the canvas module can write to without depending on Android.
 *
 * This module is plain JVM, so it has no `android.util.Log`, and `println` never reaches logcat
 * from a release build. That silence is why every canvas failure looked the same: a dead host, a
 * 401, an identity mismatch and a track Apple genuinely has no canvas for all produced one
 * indistinguishable line. The app installs a real sink at startup; the default keeps this module
 * usable from a plain JVM test.
 */
object CanvasLog {
    enum class Level { DEBUG, WARN, ERROR }

    @Volatile
    var sink: ((level: Level, message: String, error: Throwable?) -> Unit)? = null

    fun d(message: String) = emit(Level.DEBUG, message, null)

    fun w(message: String) = emit(Level.WARN, message, null)

    fun e(
        error: Throwable,
        message: String,
    ) = emit(Level.ERROR, message, error)

    private fun emit(
        level: Level,
        message: String,
        error: Throwable?,
    ) {
        val target = sink
        if (target != null) {
            target(level, message, error)
        } else {
            println("AppleMusicCanvas $level: $message")
            error?.printStackTrace()
        }
    }
}
