/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * © 2026 ΛLΞX JΛMΞS — github.com/AlexJamesHQ (fork modifications, GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.recommend

import dev.citali.lunartune.db.MusicDatabase
import dev.citali.lunartune.db.entities.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.ZoneOffset
import javax.inject.Inject
import javax.inject.Singleton
import timber.log.Timber

/**
 * Builds the listener's [TasteProfile] from what is already on the device.
 *
 * Deliberately does **no** audio analysis and asks YouTube nothing: this source only exposes
 * "related" shelves and radio pages, not tempo, energy or mood. What it does expose is the history
 * the app already records - a row in `event` for every play, with `playTime` - and that is enough to
 * say which artists the listener returns to, which ones they walk out on, and which eras they live
 * in.
 *
 * The three windows are the familiar ones: a week (what is playing lately), a month (the mood of the
 * season) and half a year (what has always worked). Rebuilding is a handful of indexed queries, so
 * the result is cached briefly rather than persisted.
 */
@Singleton
class TasteProfileManager
    @Inject
    constructor(
        private val database: MusicDatabase,
    ) {
        @Volatile
        private var cached: TasteProfile? = null

        /** Artists skipped out of quickly, supplied by the queue so the profile can fold them in. */
        @Volatile
        private var cooledArtists: Set<String> = emptySet()

        fun updateCooledArtists(artists: Set<String>) {
            cooledArtists = artists
            // The cooling list is part of the profile, so a change invalidates it.
            cached = null
        }

        suspend fun profile(): TasteProfile {
            cached
                ?.takeIf { now() - it.generatedAtMs < REFRESH_INTERVAL_MS }
                ?.let { return it }

            val fresh =
                withContext(Dispatchers.IO) {
                    runCatching { build() }
                        .onFailure { Timber.w(it, "Taste profile could not be built; ranking is skipped") }
                        .getOrNull()
                } ?: TasteProfile(generatedAtMs = now())

            cached = fresh
            return fresh
        }

        private suspend fun build(): TasteProfile {
            val shortTerm = topArtistsSince(day = SHORT_WINDOW_DAYS)
            val midTerm = topArtistsSince(day = MID_WINDOW_DAYS)
            val longTerm = topArtistsSince(day = LONG_WINDOW_DAYS)
            val eras = eraWeights(sinceDays = LONG_WINDOW_DAYS)

            Timber.d(
                "Taste profile: %d recent artists, %d monthly, %d long term, %d cooled",
                shortTerm.size,
                midTerm.size,
                longTerm.size,
                cooledArtists.size,
            )

            return TasteProfile(
                shortTermArtists = shortTerm,
                midTermArtists = midTerm,
                longTermArtists = longTerm,
                cooledArtists = cooledArtists,
                eraWeights = eras,
                generatedAtMs = now(),
            )
        }

        /**
         * Artists weighted by how much of the window's listening they account for.
         *
         * Counting plays alone rewards one 10-second tap as much as a finished song, so each play is
         * weighted by how long it actually lasted: a song left in ten seconds should not teach the
         * profile anything.
         */
        private suspend fun topArtistsSince(day: Int): Map<String, Double> {
            val since = now() - day * DAY_MS
            val songs: List<Song> =
                database
                    .mostPlayedSongs(fromTimeStamp = since, limit = PROFILE_SONG_LIMIT)
                    .first()

            if (songs.isEmpty()) return emptyMap()

            val raw = HashMap<String, Double>()
            songs.forEachIndexed { index, song ->
                val playedMs = song.song.totalPlayTime.coerceAtLeast(0L)
                val durationMs = (song.song.duration.coerceAtLeast(0) * 1_000L).coerceAtLeast(1L)
                val completion = (playedMs.toDouble() / durationMs).coerceIn(0.0, 1.0)
                if (completion < MIN_COMPLETION_TO_COUNT) return@forEachIndexed
                // Earlier rows are the most played; the decay keeps the tail from dominating.
                val rankWeight = 1.0 / (index + 1).toDouble().pow(RANK_DECAY_EXPONENT)
                val contribution = rankWeight * (0.35 + 0.65 * completion)
                song.artists.forEach { artist ->
                    val key = artist.name.trim().lowercase()
                    if (key.isNotEmpty()) raw[key] = (raw[key] ?: 0.0) + contribution
                }
            }

            val max = raw.values.maxOrNull() ?: return emptyMap()
            if (max <= 0.0) return emptyMap()
            return raw.mapValues { (_, value) -> value / max }.filterValues { it >= MIN_ARTIST_WEIGHT }
        }

        /** Which release years the listener keeps returning to, normalised 0..1. */
        private suspend fun eraWeights(sinceDays: Int): Map<Int, Double> {
            val songs =
                database
                    .mostPlayedSongs(
                        fromTimeStamp = now() - sinceDays * DAY_MS,
                        limit = PROFILE_SONG_LIMIT,
                    ).first()
            val raw = HashMap<Int, Double>()
            songs.forEach { song ->
                val year = song.song.year ?: return@forEach
                raw[year] = (raw[year] ?: 0.0) + 1.0
            }
            val max = raw.values.maxOrNull() ?: return emptyMap()
            if (max <= 0.0) return emptyMap()
            return raw.mapValues { (_, value) -> value / max }
        }

        private fun now(): Long = LocalDateTime.now().toInstant(ZoneOffset.UTC).toEpochMilli()

        private fun Double.pow(exponent: Double): Double = Math.pow(this, exponent)

        companion object {
            /** A profile this old is rebuilt; long enough that queueing never pays for it twice. */
            const val REFRESH_INTERVAL_MS = 10L * 60L * 1000L

            const val SHORT_WINDOW_DAYS = 7
            const val MID_WINDOW_DAYS = 30
            const val LONG_WINDOW_DAYS = 180

            /** Plays shorter than this fraction of the song teach the profile nothing. */
            const val MIN_COMPLETION_TO_COUNT = 0.15

            /** Rank decay exponent for the most-played list. */
            const val RANK_DECAY_EXPONENT = 0.6

            /** Artists below this normalised weight are noise. */
            const val MIN_ARTIST_WEIGHT = 0.05

            const val PROFILE_SONG_LIMIT = 40

            private const val DAY_MS = 24L * 60L * 60L * 1000L
        }
    }
