/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * © 2026 ΛLΞX JΛMΞS — github.com/AlexJamesHQ (fork modifications, GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.recommend

/**
 * What this device knows about the listener's taste, at one moment.
 *
 * Built from data the app already stores - the `event` table (each play, with how long it lasted)
 * and the song rows behind it - so nothing new is written to disk and no schema changes. Because it
 * is cheap to rebuild and goes stale within minutes, it carries the time it was made and the
 * manager refreshes it on its own.
 *
 * [artistAffinity] is normalised 0..1 across the artists the listener actually returns to; the same
 * artist can therefore be strong in [shortTerm] and weak in [longTerm], which is the difference
 * between "listening a lot this week" and "always liked them".
 */
data class TasteProfile(
    /** Artists of the last week, heavier the more they were played. 0..1 */
    val shortTermArtists: Map<String, Double> = emptyMap(),
    /** Artists of the last month. 0..1 */
    val midTermArtists: Map<String, Double> = emptyMap(),
    /** Artists of the last half year. 0..1 */
    val longTermArtists: Map<String, Double> = emptyMap(),
    /** Artists the listener has skipped out of quickly, most-recently-skipped first. */
    val cooledArtists: Set<String> = emptySet(),
    /** Release years the listener gravitates to, 0..1 - the closest thing to "era" this source has. */
    val eraWeights: Map<Int, Double> = emptyMap(),
    /** Artists never played on this device: a discovery candidate by definition. */
    val unknownArtistIsDiscovery: Boolean = true,
    val generatedAtMs: Long = 0L,
) {
    val isEmpty: Boolean
        get() = shortTermArtists.isEmpty() && midTermArtists.isEmpty() && longTermArtists.isEmpty()

    /**
     * One number for "how much does this device like [artistKey]" - the three windows blended the
     * way Apple Music weights them (this week matters most, the half year is the floor under it).
     */
    fun affinityOf(artistKey: String): Double {
        if (artistKey.isEmpty()) return 0.0
        val short = shortTermArtists[artistKey] ?: 0.0
        val mid = midTermArtists[artistKey] ?: 0.0
        val long = longTermArtists[artistKey] ?: 0.0
        return (short * 0.5 + mid * 0.3 + long * 0.2).coerceIn(0.0, 1.0)
    }

    /** True once this device has played [artistKey] at all, in any window. */
    fun knowsArtist(artistKey: String): Boolean =
        artistKey.isNotEmpty() &&
            (shortTermArtists.containsKey(artistKey) ||
                midTermArtists.containsKey(artistKey) ||
                longTermArtists.containsKey(artistKey))

    /** How well [year] matches the eras this listener lives in; 0.5 when nothing is known. */
    fun eraFit(year: Int?): Double {
        if (year == null || eraWeights.isEmpty()) return 0.5
        val exact = eraWeights[year] ?: 0.0
        if (exact > 0.0) return exact
        // A neighbouring year is nearly as good: 0.5 - (distance / 20), floored at 0.
        val nearest =
            eraWeights.entries.minByOrNull { (candidate, _) -> kotlin.math.abs(candidate - year) }
                ?: return 0.5
        val distance = kotlin.math.abs(nearest.key - year)
        return (nearest.value - distance / 20.0).coerceIn(0.0, 1.0)
    }
}

/**
 * The interface the queue talks to. Kept separate from the implementation so the ranker can be
 * exercised with a hand-written profile in tests, and so a future server-side profile is a drop-in.
 */
fun interface TasteProfileSource {
    suspend fun profile(): TasteProfile
}
