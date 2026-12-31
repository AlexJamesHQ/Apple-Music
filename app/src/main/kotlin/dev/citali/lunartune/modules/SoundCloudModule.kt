/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * © 2026 ΛLΞX JΛMΞS — github.com/AlexJamesHQ (fork modifications, GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.modules

import dev.citali.lunartune.soundcloud.ScTrack
import dev.citali.lunartune.soundcloud.SoundCloudAuth
import dev.citali.lunartune.soundcloud.SoundCloudClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * SoundCloud as a stream source: finds the same recording on SoundCloud and plays its
 * direct file. Go+ and snipped tracks are skipped, since they need a paid account.
 */
class SoundCloudModule : SourceModule {

    override val info = SourceModuleInfo(
        id = Id,
        name = "SoundCloud",
        version = "1.0",
        description = "SoundCloud's catalogue as direct MP3 or AAC streams. Free tracks only, no account needed",
    )

    private val matches = ConcurrentHashMap<String, ScTrack>()
    private val misses = ConcurrentHashMap<String, Long>()

    override fun attach(host: ModuleHost) = Unit

    override suspend fun resolve(track: TrackQuery, picks: Map<String, String>): ResolveResult =
        diagnose(track, picks) {}

    override suspend fun diagnose(
        track: TrackQuery,
        picks: Map<String, String>,
        report: (DiagnosticStep) -> Unit,
    ): ResolveResult {
        val key = "${track.title}|${track.artists.joinToString(",")}"
        val missedAt = misses[key]
        if (missedAt != null && System.currentTimeMillis() - missedAt < MissMemoryMs) {
            report(DiagnosticStep("Find the song", false, "Not on SoundCloud"))
            return ResolveResult.NotFound("Not on SoundCloud")
        }

        report(DiagnosticStep("Find the song", null, "Searching SoundCloud…"))
        val found = matches[key] ?: run {
            val query = "${track.artists.firstOrNull().orEmpty()} ${TrackMatcher.core(track.title)}".trim()
            val page = try {
                withContext(Dispatchers.IO) { SoundCloudClient.searchTracks(query, SearchLimit) }
            } catch (e: Exception) {
                report(DiagnosticStep("Find the song", false, "SoundCloud didn't answer"))
                return ResolveResult.Unavailable("SoundCloud didn't answer")
            }
            val candidates = page.items.map { item ->
                CatalogTrack(
                    id = item.id.toString(),
                    title = item.title,
                    artist = item.artistName,
                    durationMs = item.durationMs,
                )
            }
            val best = TrackMatcher.ranked(track, candidates).firstOrNull()
            val chosen = best?.let { scored -> page.items.firstOrNull { it.id.toString() == scored.track.id } }
            if (chosen == null) {
                misses[key] = System.currentTimeMillis()
                report(DiagnosticStep("Find the song", false, "No matching recording on SoundCloud"))
                return ResolveResult.NotFound("No matching recording on SoundCloud")
            }
            matches[key] = chosen
            chosen
        }
        report(DiagnosticStep("Find the song", true, "${found.title} · ${found.artistName}"))

        if (!found.streamable || found.isGoPlus || !found.hasProgressive) {
            report(DiagnosticStep("Stream", false, "Not free to play on SoundCloud"))
            return ResolveResult.NotFound("Not free to play on SoundCloud")
        }

        report(DiagnosticStep("Stream", null, "Opening the stream…"))
        val stream = try {
            val token = SoundCloudAuth.freshAccessToken()
            withContext(Dispatchers.IO) { SoundCloudClient.resolveProgressive(found, token) }
        } catch (e: Exception) {
            null
        }
        if (stream == null) {
            report(DiagnosticStep("Stream", false, "No direct stream on SoundCloud"))
            return ResolveResult.NotFound("No direct stream on SoundCloud")
        }

        val isMp3 = stream.url.contains(".mp3")
        val qualityLabel = if (isMp3) "MP3 128" else "AAC"
        report(DiagnosticStep("Stream", true, qualityLabel))

        return ResolveResult.Found(
            SourceStream(
                url = stream.url,
                format = StreamFormat.Progressive,
                sourceLabel = "SoundCloud",
                qualityLabel = qualityLabel,
                codec = if (isMp3) "MP3" else "AAC",
                bitrateBps = 128_000,
                matched = MatchedTrack(
                    id = found.id.toString(),
                    title = found.title,
                    artist = found.artistName,
                    album = null,
                    durationMs = found.durationMs,
                    confidence = TrackMatcher.score(
                        track,
                        CatalogTrack(
                            id = found.id.toString(),
                            title = found.title,
                            artist = found.artistName,
                            durationMs = found.durationMs,
                        ),
                    ),
                ),
            ),
        )
    }

    companion object {
        const val Id = "soundcloud"
        private const val SearchLimit = 20
        private const val MissMemoryMs = 30 * 60 * 1000L
    }
}
