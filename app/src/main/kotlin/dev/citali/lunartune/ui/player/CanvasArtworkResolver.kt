/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * © 2026 ΛLΞX JΛMΞS — github.com/AlexJamesHQ (fork modifications, GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.ui.player

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import dev.citali.lunartune.canvas.AppleMusicCanvas
import dev.citali.lunartune.playback.CrossfadeClock
import dev.citali.lunartune.canvas.models.CanvasArtwork
import dev.citali.lunartune.canvas.models.matchesSongIdentity
import timber.log.Timber

private const val CANVAS_FETCH_DEFER_MS = 900L
private const val CROSSFADE_WAIT_STEP_MS = 250L
private const val CROSSFADE_WAIT_LIMIT_MS = 20_000L

internal suspend fun resolveCanvasArtworkForPlayback(
    mediaId: String,
    songTitleRaw: String,
    artistNameRaw: String,
    storefront: String,
    requireVertical: Boolean,
    allowNetwork: Boolean,
): CanvasArtwork? {
    val cachedArtwork =
        withContext(Dispatchers.IO) {
            CanvasArtworkPlaybackCache.get(
                mediaId = mediaId,
                preferCachedOnly = true,
            )
        }
    if (cachedArtwork != null) {
        val isValid =
            cachedArtwork.hasRequiredCanvasVariant(requireVertical) &&
                cachedArtwork.matchesSongIdentity(songTitleRaw, artistNameRaw)
        if (isValid) return cachedArtwork
        withContext(Dispatchers.IO) {
            CanvasArtworkPlaybackCache.remove(mediaId)
        }
    }

    if (!allowNetwork || mediaId.isBlank()) {
        Timber.tag(CanvasArtworkLogTag).d("Skipping canvas network lookup for %s", mediaId)
        return null
    }

    return withContext(Dispatchers.IO) {
        // Canvas is decoration, and a song change is the one moment where the frame budget is
        // already spent on the transition, the lyrics fan-out and the queue page. Letting the
        // fetch land a moment later costs nothing visible and keeps the motion loop clean.
        // While a crossfade is running there is no point in the fixed wait at all: the fade owns
        // the frame budget until it ends, so the lookup starts after it, not during it.
        var waitedForFade = 0L
        while (CrossfadeClock.isActive() && waitedForFade < CROSSFADE_WAIT_LIMIT_MS) {
            delay(CROSSFADE_WAIT_STEP_MS)
            waitedForFade += CROSSFADE_WAIT_STEP_MS
        }
        if (waitedForFade > 0L) {
            Timber.tag(CanvasArtworkLogTag).d(
                "waited %dms for the fade to finish before the canvas lookup",
                waitedForFade,
            )
        }
        delay(CANVAS_FETCH_DEFER_MS)
        val fetched =
            fetchCanvasArtworkForPlayback(
                songTitleRaw = songTitleRaw,
                artistNameRaw = artistNameRaw,
                storefront = storefront,
                requireVertical = requireVertical,
            )

        if (fetched == null) {
            Timber.tag(CanvasArtworkLogTag).d("No playable canvas resolved for %s", mediaId)
            return@withContext null
        }

        CanvasArtworkPlaybackCache.put(mediaId, fetched)
    }
}

internal suspend fun fetchCanvasArtworkForPlayback(
    songTitleRaw: String,
    artistNameRaw: String,
    storefront: String,
    requireVertical: Boolean,
    forceRefresh: Boolean = false,
): CanvasArtwork? {
    val songTitle = normalizeCanvasSongTitle(songTitleRaw)
    val artistName = normalizeCanvasArtistName(artistNameRaw)
    val candidates =
        linkedSetOf(
            songTitle to artistName,
            songTitleRaw to artistName,
            songTitle to artistNameRaw,
            songTitleRaw to artistNameRaw,
        ).filter { (song, artist) ->
            song.isNotBlank() && artist.isNotBlank()
        }

    var rejected: String? = null
    val resolved =
        candidates.firstNotNullOfOrNull { (song, artist) ->
            val artwork =
                AppleMusicCanvas.getBySongArtist(
                    song = song,
                    artist = artist,
                    storefront = storefront,
                    forceRefresh = forceRefresh,
                )
            if (artwork == null) return@firstNotNullOfOrNull null
            val identityOk = artwork.matchesSongIdentity(songTitleRaw, artistNameRaw)
            val variantOk = artwork.hasRequiredCanvasVariant(requireVertical)
            if (!identityOk || !variantOk) {
                // The lookup answered, but with something the player cannot show. Saying which of
                // the two checks refused it is the difference between "Apple has no canvas" and
                // "we asked for the wrong shape".
                rejected =
                    "lookup for '$song' by '$artist' returned '${artwork.name}' by '${artwork.artist}' " +
                        "(identity=$identityOk, ${if (requireVertical) "vertical" else "horizontal"}=$variantOk)"
                return@firstNotNullOfOrNull null
            }
            artwork
        }
    if (resolved == null && rejected != null) {
        Timber.tag(CanvasArtworkLogTag).d("Canvas rejected for %s: %s", songTitleRaw, rejected)
    }
    return resolved
}

internal suspend fun refetchCanvasArtworkForPlayback(
    mediaId: String,
    songTitleRaw: String,
    artistNameRaw: String,
    storefront: String,
    requireVertical: Boolean,
): CanvasArtwork? {
    if (mediaId.isBlank()) return null

    return withContext(Dispatchers.IO) {
        // Canvas is decoration, and a song change is the one moment where the frame budget is
        // already spent on the transition, the lyrics fan-out and the queue page. Letting the
        // fetch land a moment later costs nothing visible and keeps the motion loop clean.
        delay(CANVAS_FETCH_DEFER_MS)
        val fetched =
            fetchCanvasArtworkForPlayback(
                songTitleRaw = songTitleRaw,
                artistNameRaw = artistNameRaw,
                storefront = storefront,
                requireVertical = requireVertical,
                forceRefresh = true,
            ) ?: return@withContext null

        CanvasArtworkPlaybackCache.replace(mediaId, fetched)
    }
}

private fun CanvasArtwork.hasRequiredCanvasVariant(requireVertical: Boolean): Boolean =
    if (requireVertical) {
        !preferredVerticalAnimationUrl.isNullOrBlank()
    } else {
        !preferredAnimationUrl.isNullOrBlank()
    }

private const val CanvasArtworkLogTag = "CanvasArtwork"

private fun normalizeCanvasSongTitle(raw: String): String {
    val stripped =
        raw
            .replace(Regex("\\s*\\[[^]]*]"), "")
            .replace(
                Regex(
                    "\\s*\\((?:feat\\.?|ft\\.?|featuring|with)\\b[^)]*\\)",
                    RegexOption.IGNORE_CASE,
                ),
                "",
            ).replace(
                Regex(
                    "\\s*\\((?:official\\s*)?(?:music\\s*)?(?:video|mv|lyrics?|audio|visualizer|live|remaster(?:ed)?|version|edit|mix|remix)[^)]*\\)",
                    RegexOption.IGNORE_CASE,
                ),
                "",
            ).replace(
                Regex(
                    "\\s*-\\s*(?:official\\s*)?(?:music\\s*)?(?:video|mv|lyrics?|audio|visualizer|live|remaster(?:ed)?|version|edit|mix|remix)\\b.*$",
                    RegexOption.IGNORE_CASE,
                ),
                "",
            ).replace(Regex("\\s+"), " ")
            .trim()

    return stripped
        .trim('-')
        .replace(Regex("\\s+"), " ")
        .trim()
}

private fun normalizeCanvasArtistName(raw: String): String {
    val first =
        raw
            .split(
                Regex(
                    "(?:\\s*,\\s*|\\s*&\\s*|\\s+x\\s+|\\bfeat\\.?\\b|\\bft\\.?\\b|\\bfeaturing\\b|\\bwith\\b)",
                    RegexOption.IGNORE_CASE,
                ),
                limit = 2,
            ).firstOrNull()
            .orEmpty()

    return first.replace(Regex("\\s+"), " ").trim()
}
