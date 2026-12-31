/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * © 2026 ΛLΞX JΛMΞS — github.com/AlexJamesHQ (fork modifications, GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.recommend

import androidx.media3.common.MediaItem

/**
 * Orders what the radio offered, using what this device knows.
 *
 * The radio page arrives already sorted by YouTube's own similarity, which is the only "mood" and
 * "genre" signal this source gives us - there is no tempo, energy or mood metadata to read, and
 * pretending otherwise would be a lie in the UI. So that order is treated as the similarity voice
 * in the ranking, and the device's own history supplies everything else:
 *
 * | signal            | weight | source                                            |
 * |-------------------|--------|---------------------------------------------------|
 * | radio similarity  | 35     | position in the page YouTube returned             |
 * | artist affinity   | 30     | [TasteProfile] - played a lot lately, finished    |
 * | era fit           | 10     | release year against the listener's eras          |
 * | discovery value   | 15     | artists this device has never played              |
 * | freshness         | 10     | not already in the queue's tail                   |
 *
 * That adds to 100 and covers the brief's personal/mood/genre/artist/freshness/discovery split as
 * closely as the available data honestly allows. Penalties, not weights, handle the negative side:
 * a cooled artist (skipped quickly) loses its ranking rather than disappearing, and its removal is
 * [DiversityManager](its job) - ranking and removal stay separate so the queue can always explain
 * why a song is where it is.
 */
object RecommendationRanker {
    private const val WEIGHT_RADIO_SIMILARITY = 35.0
    private const val WEIGHT_ARTIST_AFFINITY = 30.0
    private const val WEIGHT_ERA_FIT = 10.0
    private const val WEIGHT_DISCOVERY = 15.0
    private const val WEIGHT_FRESHNESS = 10.0

    /** Artists already in the queue's tail are worth this much less. */
    private const val PENALTY_QUEUE_REPEAT = 12.0

    /** A cooled artist is pushed back, never removed - that is the diversity manager's call. */
    private const val PENALTY_COOLED = 25.0

    data class Scored(
        val item: MediaItem,
        val score: Double,
        val reason: String,
    )

    /**
     * @param items candidates in the order the radio returned them (that order is the similarity).
     * @param profile the listener's taste, however little of it there is yet.
     * @param queuedArtistKeys artists already present in the queue's tail.
     */
    fun rank(
        items: List<MediaItem>,
        profile: TasteProfile,
        queuedArtistKeys: Set<String>,
        /** Year of the song that is playing - the anchor for era continuity. */
        currentYear: Int? = null,
    ): List<Scored> {
        if (items.isEmpty()) return emptyList()
        val size = items.size

        return items
            .mapIndexed { index, item ->
                val artist = item.artistKey()
                val affinity = profile.affinityOf(artist)
                val year = item.yearOrNull()
                // Era is two things: the years this listener lives in, and how close this song is to
                // the one playing now. A radio that jumps from a 1998 track to a 2024 one and back
                // sounds broken even when both are liked.
                val eraFit = profile.eraFit(year)
                val eraProximity =
                    if (year != null && currentYear != null) {
                        (1.0 - (kotlin.math.abs(year - currentYear) / ERA_PROXIMITY_SPAN_YEARS)).coerceIn(0.0, 1.0)
                    } else {
                        0.5
                    }
                val eraScore = eraFit * 0.6 + eraProximity * 0.4
                val known = profile.knows(artist)
                val discovery = if (known) 0.0 else 1.0
                // The first item of a page is YouTube's own best guess, the last is its worst.
                val similarity = if (size <= 1) 1.0 else 1.0 - index.toDouble() / (size - 1)
                val repeat = artist.isNotEmpty() && artist in queuedArtistKeys
                val cooled = artist.isNotEmpty() && artist in profile.cooledArtists

                var score =
                    similarity * WEIGHT_RADIO_SIMILARITY +
                        affinity * WEIGHT_ARTIST_AFFINITY +
                        eraScore * WEIGHT_ERA_FIT +
                        discovery * WEIGHT_DISCOVERY +
                        (if (repeat) 0.0 else 1.0) * WEIGHT_FRESHNESS
                if (repeat) score -= PENALTY_QUEUE_REPEAT
                if (cooled) score -= PENALTY_COOLED

                Scored(
                    item = item,
                    score = score,
                    reason =
                        when {
                            cooled -> "skipped recently"
                            repeat -> "already queued for this artist"
                            affinity >= STRONG_AFFINITY -> "you keep coming back to this artist"
                            discovery > 0.0 -> "new to you, close to this song"
                            else -> "close to what is playing"
                        },
                )
            }
            // Stable: ties keep the radio's own order, which is the best similarity guess we have.
            .sortedByDescending { it.score }
    }

    /** Convenience for callers that only need the items. */
    fun rankItems(
        items: List<MediaItem>,
        profile: TasteProfile,
        queuedArtistKeys: Set<String>,
        currentYear: Int? = null,
    ): List<MediaItem> = rank(items, profile, queuedArtistKeys, currentYear).map(Scored::item)

    private const val STRONG_AFFINITY = 0.55

    /** Ten years away from the playing song reads as "a different era" for proximity purposes. */
    private const val ERA_PROXIMITY_SPAN_YEARS = 10.0

    private fun TasteProfile.knows(artistKey: String): Boolean =
        artistKey.isNotEmpty() &&
            (shortTermArtists.containsKey(artistKey) ||
                midTermArtists.containsKey(artistKey) ||
                longTermArtists.containsKey(artistKey))

    /** Artists are keyed by the first artist name, the same way the queue counts them. */
    fun MediaItem.artistKey(): String =
        mediaMetadata.artist
            ?.toString()
            ?.trim()
            ?.lowercase()
            .orEmpty()

    /**
     * The release year, when the radio bothered to include it. It lives in the media item's extras
     * as text; anything else is treated as unknown rather than guessed.
     */
    private fun MediaItem.yearOrNull(): Int? =
        mediaMetadata.extras
            ?.getString(YEAR_EXTRA)
            ?.toIntOrNull()

    const val YEAR_EXTRA = "year"
}
