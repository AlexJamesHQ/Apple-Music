/*
 * Apple-Music (2026)
 * © Rukamori — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.lyrics

import android.content.Context
import android.util.Log
import android.util.LruCache
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import dev.citali.lunartune.constants.LyricsProviderOrderKey
import dev.citali.lunartune.constants.PreferredLyricsProvider
import dev.citali.lunartune.constants.deserializeLyricsProviderOrder
import dev.citali.lunartune.db.entities.LyricsEntity.Companion.LYRICS_NOT_FOUND
import dev.citali.lunartune.models.MediaMetadata
import dev.citali.lunartune.utils.GlobalLog
import dev.citali.lunartune.utils.NetworkConnectivityObserver
import dev.citali.lunartune.utils.dataStore
import dev.citali.lunartune.utils.reportException
import javax.inject.Inject

class LyricsHelper
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val networkConnectivity: NetworkConnectivityObserver,
    ) {
        private val baseProviders =
            listOf(
                BetterLyricsProvider,
                BetterLyricsPortatoProvider,
                YouLyPlusLyricsProvider,
                LrcLibLyricsProvider,
                LrcRedLyricsProvider,
                KuGouLyricsProvider,
                MegalobizLyricsProvider,
                MusixmatchLyricsProvider,
                SimpMusicLyricsProvider,
                UnisonLyricsProvider,
                YouTubeSubtitleLyricsProvider,
                YouTubeLyricsProvider,
            )

        /**
         * Providers that keep failing (timeouts, DNS, HTML layout changes) are taken out of the
         * race for [PROVIDER_COOLDOWN_MS] after [PROVIDER_FAILURE_THRESHOLD] consecutive failures.
         * A provider that simply has no lyrics for a song is not a failure and never trips this.
         */
        private val providerFailureStreaks = ConcurrentHashMap<String, AtomicInteger>()
        private val providerCooldownUntilMs = ConcurrentHashMap<String, Long>()
        private val providerLastFailure = ConcurrentHashMap<String, String>()

        private val cache = LruCache<String, List<LyricsResult>>(MAX_CACHE_SIZE)
        private val singleLyricsCache = LruCache<String, String>(MAX_CACHE_SIZE)

        suspend fun getLyrics(
            mediaMetadata: MediaMetadata,
            preferredProviderOnly: Boolean = false,
            forceRefresh: Boolean = false,
        ): String = getLyricsWithSource(mediaMetadata, preferredProviderOnly, forceRefresh).lyrics

        suspend fun getLyricsWithSource(
            mediaMetadata: MediaMetadata,
            preferredProviderOnly: Boolean = false,
            forceRefresh: Boolean = false,
        ): LyricsFetchResult {
            val cacheKey = mediaMetadata.lyricsCacheKey
            if (forceRefresh) {
                invalidateCache(cacheKey)
            } else {
                singleLyricsCache.get(cacheKey)?.let { lyrics ->
                    GlobalLog.append(Log.DEBUG, "LyricsHelper", "Found lyrics in cache for ${mediaMetadata.title}")
                    return LyricsFetchResult(REMOTE_CACHE_SOURCE, lyrics)
                }

                val cached = cache.get(cacheKey)?.firstOrNull()
                if (cached != null) {
                    GlobalLog.append(Log.DEBUG, "LyricsHelper", "Found lyrics in cache for ${mediaMetadata.title}")
                    return LyricsFetchResult(cached.providerName, cached.lyrics)
                }
            }

            GlobalLog.append(
                Log.DEBUG,
                "LyricsHelper",
                "Fetching lyrics for ${mediaMetadata.title} (Artist: ${mediaMetadata.artists.joinToString {
                    it.name
                }}, Album: ${mediaMetadata.album?.title})",
            )

            val isNetworkAvailable =
                try {
                    networkConnectivity.isCurrentlyConnected()
                } catch (e: Exception) {
                    true
                }

            if (!isNetworkAvailable) {
                GlobalLog.append(Log.WARN, "LyricsHelper", "Network unavailable, aborting lyrics fetch")
                return LyricsFetchResult(REMOTE_CACHE_SOURCE, LYRICS_NOT_FOUND)
            }

            val ordered =
                orderedProviders()
                    .filter { it.isEnabled(context) }
                    .filterNot { provider -> isOnCooldown(provider) }
            val providers = if (preferredProviderOnly) ordered.take(1) else ordered
            val result = fetchPriorityLyrics(providers, mediaMetadata)
            if (result != null && isMeaningfulLyrics(result.lyrics)) {
                singleLyricsCache.put(cacheKey, result.lyrics)
            }

            return result ?: LyricsFetchResult(REMOTE_CACHE_SOURCE, LYRICS_NOT_FOUND)
        }

        suspend fun getAllLyrics(
            mediaId: String,
            songTitle: String,
            songArtists: String,
            songAlbum: String?,
            duration: Int,
            forceRefresh: Boolean = false,
            callback: (LyricsResult) -> Unit,
        ) {
            val cacheKey = lyricsCacheKey(songTitle, songArtists)
            if (forceRefresh) {
                invalidateCache(cacheKey)
            } else {
                cache.get(cacheKey)?.let { results ->
                    results.forEach(callback)
                    return
                }
            }

            val isNetworkAvailable =
                try {
                    networkConnectivity.isCurrentlyConnected()
                } catch (e: Exception) {
                    true
                }

            if (!isNetworkAvailable) {
                return
            }

            val allResult = mutableListOf<LyricsResult>()
            val providers = orderedProviders()
            withContext(Dispatchers.IO) {
                providers.forEach { provider ->
                    if (!provider.isEnabled(context)) return@forEach

                    try {
                        provider.getAllLyrics(mediaId, songTitle, songArtists, songAlbum, duration) lyricsCallback@{ lyrics ->
                            val normalizedLyrics = LyricsUtils.lyricsOrNotFound(lyrics)
                            if (normalizedLyrics == LYRICS_NOT_FOUND) return@lyricsCallback
                            val result = LyricsResult(provider.name, normalizedLyrics)
                            allResult += result
                            callback(result)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        reportException(e)
                    }
                }
            }
            cache.put(cacheKey, allResult.toList())
        }

        private suspend fun fetchPriorityLyrics(
            providers: List<LyricsProvider>,
            mediaMetadata: MediaMetadata,
        ): LyricsFetchResult? {
            if (providers.isEmpty()) return null

            val artist = mediaMetadata.artists.joinToString { it.name }
            // Every provider used to be awaited before anything was shown, so one slow scraper
            // held the lyrics screen for its full timeout even when a synced result had already
            // come back from LrcLib. The race now returns the first synced result and cancels the
            // stragglers; the slowest provider only delays the answer when nothing better exists.
            return supervisorScope {
                // Ten providers used to fire at once on every song change, which is the exact
                // moment the frame budget is already tight. The first two start immediately (they
                // are the ones that usually answer) and the rest wait a beat, so the losers are
                // cancelled before they ever open a connection.
                val remaining =
                    providers
                        .mapIndexed { index, provider ->
                            async(Dispatchers.IO) {
                                if (index >= LYRICS_IMMEDIATE_PROVIDERS) delay(LYRICS_STAGGER_MS)
                                fetchProviderLyrics(provider, mediaMetadata, artist)
                            }
                        }.toMutableList()
                var best: LyricsResult? = null

                while (remaining.isNotEmpty()) {
                    val finished: Deferred<LyricsResult?> =
                        select {
                            remaining.forEach { deferred -> deferred.onAwait { deferred } }
                        }
                    remaining.remove(finished)
                    val result = finished.await() ?: continue
                    if (LyricsUtils.hasWordSyncedLyrics(result.lyrics)) {
                        best = result
                        break
                    }
                    val currentBest = best
                    if (currentBest == null ||
                        (LyricsUtils.isLineSyncedLrc(result.lyrics) && !LyricsUtils.isLineSyncedLrc(currentBest.lyrics))
                    ) {
                        best = result
                    }
                }

                remaining.forEach { it.cancel() }
                best?.let { LyricsFetchResult(it.providerName, it.lyrics) }
            }
        }

        private suspend fun fetchProviderLyrics(
            provider: LyricsProvider,
            mediaMetadata: MediaMetadata,
            artist: String,
        ): LyricsResult? =
            try {
                provider
                    .getLyrics(
                        mediaMetadata.id,
                        mediaMetadata.title,
                        artist,
                        mediaMetadata.album?.title,
                        mediaMetadata.duration,
                    ).fold(
                        onSuccess = { lyrics ->
                            // The provider answered. Whether it had the song or not, it is
                            // healthy, so its failure streak is cleared.
                            noteProviderAnswered(provider.name)
                            LyricsUtils
                                .lyricsOrNotFound(lyrics)
                                .takeIf { it != LYRICS_NOT_FOUND }
                                ?.let { LyricsResult(provider.name, it) }
                        },
                        onFailure = { error ->
                            // The providers wrap their own work in runCatching, so a request that
                            // this helper cancelled on purpose surfaces here as a plain failure.
                            // Counting that against the provider parked healthy providers for ten
                            // minutes after three songs, so cancellation is rethrown untouched.
                            if (error is CancellationException) throw error
                            noteProviderFailed(provider.name, error)
                            reportException(error)
                            null
                        },
                    )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                noteProviderFailed(provider.name, e)
                reportException(e)
                null
            }

        private fun noteProviderAnswered(providerName: String) {
            providerFailureStreaks.remove(providerName)
            providerCooldownUntilMs.remove(providerName)
            providerLastFailure.remove(providerName)
        }

        private fun noteProviderFailed(
            providerName: String,
            error: Throwable,
        ) {
            val reason =
                error.message
                    ?.replace('\n', ' ')
                    ?.take(REASON_LOG_CHARS)
                    ?: error::class.java.simpleName
            providerLastFailure[providerName] = reason
            val streak = providerFailureStreaks.computeIfAbsent(providerName) { AtomicInteger(0) }.incrementAndGet()
            if (streak < PROVIDER_FAILURE_THRESHOLD) return
            providerFailureStreaks.remove(providerName)
            providerCooldownUntilMs[providerName] = System.currentTimeMillis() + PROVIDER_COOLDOWN_MS
            // The reason is the whole point of this line. "LrcLib failed" says nothing; "LrcLib
            // failed: 429 Too Many Requests" says exactly which switch to flip.
            GlobalLog.append(
                Log.WARN,
                "LyricsHelper",
                "Provider $providerName failed $streak times in a row (last: $reason); " +
                    "pausing it for ${PROVIDER_COOLDOWN_MS / 60_000} min",
            )
        }

        private fun isOnCooldown(provider: LyricsProvider): Boolean {
            val until = providerCooldownUntilMs[provider.name] ?: return false
            if (until > System.currentTimeMillis()) return true
            providerCooldownUntilMs.remove(provider.name)
            return false
        }

        private suspend fun orderedProviders(): List<LyricsProvider> {
            val orderStr = context.dataStore.data.first()[LyricsProviderOrderKey]
            val orderedEnums = deserializeLyricsProviderOrder(orderStr)
            val providerMap: Map<PreferredLyricsProvider, LyricsProvider> =
                mapOf(
                    PreferredLyricsProvider.LRCLIB to LrcLibLyricsProvider,
                    PreferredLyricsProvider.LRC_RED to LrcRedLyricsProvider,
                    PreferredLyricsProvider.KUGOU to KuGouLyricsProvider,
                    PreferredLyricsProvider.MEGALOBIZ to MegalobizLyricsProvider,
                    PreferredLyricsProvider.BETTER_LYRICS to BetterLyricsProvider,
                    PreferredLyricsProvider.BETTER_LYRICS_PORTATO to BetterLyricsPortatoProvider,
                    PreferredLyricsProvider.YOULY_PLUS to YouLyPlusLyricsProvider,
                    PreferredLyricsProvider.SIMPMUSIC to SimpMusicLyricsProvider,
                    PreferredLyricsProvider.MUSIXMATCH to MusixmatchLyricsProvider,
                    PreferredLyricsProvider.UNISON to UnisonLyricsProvider,
                )
            val userOrdered = orderedEnums.mapNotNull { providerMap[it] }
            val rest = baseProviders.filterNot { it in userOrdered }
            return userOrdered + rest
        }

        private fun isMeaningfulLyrics(lyrics: String): Boolean = LyricsUtils.hasMeaningfulLyricsContent(lyrics)

        fun clearCache() {
            cache.evictAll()
            singleLyricsCache.evictAll()
        }

        private fun invalidateCache(cacheKey: String) {
            cache.remove(cacheKey)
            singleLyricsCache.remove(cacheKey)
        }

        private val MediaMetadata.lyricsCacheKey: String
            get() =
                lyricsCacheKey(
                    title = title,
                    artists = artists.joinToString { it.name },
                )

        private fun lyricsCacheKey(
            title: String,
            artists: String,
        ): String = "$artists-$title".replace(" ", "")

        companion object {
            private const val MAX_CACHE_SIZE = 16
            private const val PROVIDER_FAILURE_THRESHOLD = 3
            private const val PROVIDER_COOLDOWN_MS = 10 * 60 * 1000L
            private const val REASON_LOG_CHARS = 80
            private const val LYRICS_IMMEDIATE_PROVIDERS = 2
            private const val LYRICS_STAGGER_MS = 450L
        }
    }

data class LyricsResult(
    val providerName: String,
    val lyrics: String,
)

data class LyricsFetchResult(
    val providerName: String,
    val lyrics: String,
)

private const val REMOTE_CACHE_SOURCE = "Remote lyrics cache"
