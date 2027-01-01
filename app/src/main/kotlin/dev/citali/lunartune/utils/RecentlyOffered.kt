/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * © 2026 ΛLΞX JΛMΞS — github.com/AlexJamesHQ (fork modifications, GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.utils

/**
 * What YouTube handed the queue, played or not.
 *
 * The endless queue and Start radio both ask YouTube for a tracklist and then throw part of it away
 * because it has been heard. That check only ever knew about *plays*, and a play reaches the history
 * only after the history threshold (30 seconds by default) - skipping earlier left no trace at all,
 * so the same song was offered again a minute later. This remembers the offer itself, with the time
 * it was made, and it survives a restart because it is kept in the same preferences file as the
 * per-song settings.
 *
 * Stored as one "videoId<TAB>timestamp" line per song, the same shape [parseTabMap] reads, so the
 * value stays small and greppable.
 */
object RecentlyOffered {
    /** How long an offer counts as recent. */
    const val WINDOW_MS = 24L * 60L * 60L * 1000L

    /** Newest entries kept. At roughly 20 bytes a line this is a few KB, rewritten once per batch. */
    private const val MAX_ENTRIES = 600

    /** Ids still inside [WINDOW_MS] from the raw preference value. */
    fun ids(
        raw: String?,
        now: Long = System.currentTimeMillis(),
    ): Set<String> = parse(raw, now).keys

    /**
     * Adds [ids] to [raw] at [now], forgets anything older than [WINDOW_MS] and trims what is left to
     * [MAX_ENTRIES], newest first. Pure - the caller writes the result back.
     */
    fun merge(
        raw: String?,
        ids: Collection<String>,
        now: Long = System.currentTimeMillis(),
    ): String {
        val fresh = parse(raw, now).toMutableMap()
        ids.forEach { id ->
            if (id.isNotBlank()) fresh[id] = now
        }
        return fresh.entries
            .sortedByDescending { entry -> entry.value }
            .take(MAX_ENTRIES)
            .joinToString("\n") { entry -> "${entry.key}\t${entry.value}" }
    }

    private fun parse(
        raw: String?,
        now: Long,
    ): Map<String, Long> {
        if (raw.isNullOrBlank()) return emptyMap()
        val cutoff = now - WINDOW_MS
        return raw
            .lineSequence()
            .mapNotNull { line ->
                val trimmed = line.trim()
                val separator = trimmed.indexOf('\t')
                if (separator <= 0 || separator == trimmed.lastIndex) return@mapNotNull null
                val id = trimmed.substring(0, separator)
                val at = trimmed.substring(separator + 1).toLongOrNull() ?: return@mapNotNull null
                if (at < cutoff) null else id to at
            }.toMap()
    }
}
