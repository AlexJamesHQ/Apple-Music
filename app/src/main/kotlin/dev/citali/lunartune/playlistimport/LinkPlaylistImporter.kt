/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * © 2026 ΛLΞX JΛMΞS — github.com/AlexJamesHQ (fork modifications, GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.playlistimport

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.get
import io.ktor.client.request.headers
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import moe.rukamori.archivetune.innertube.YouTube
import java.net.URLEncoder
import java.util.Base64
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reads a public playlist, album or track straight out of a share link, the way the paste-a-link
 * screens in other players do: Spotify and Apple Music from their public embed/page data, Deezer
 * from its open API, YouTube Music through the app's own innertube client and SoundCloud through
 * the same api-v2 endpoint its website calls.
 *
 * Only metadata is read here; the matching against playable songs stays in ImportSongResolver.
 */
enum class LinkService(
    val label: String,
) {
    SPOTIFY("Spotify"),
    APPLE_MUSIC("Apple Music"),
    YOUTUBE_MUSIC("YouTube Music"),
    DEEZER("Deezer"),
    SOUNDCLOUD("SoundCloud"),
}

internal data class LinkTrack(
    val title: String,
    val artists: List<String>,
    val album: String? = null,
    val durationSeconds: Int = 0,
    val thumbnailUrl: String? = null,
    val videoId: String? = null,
)

internal data class LinkPlaylist(
    val title: String,
    val service: LinkService,
    val tracks: List<LinkTrack>,
    val warning: String? = null,
) {
    /** A share link that points at a single song instead of a list. */
    val isSingleTrack: Boolean get() = tracks.size == 1
}

internal class LinkImportException(
    message: String,
) : Exception(message)

@Singleton
class LinkPlaylistImporter
    @Inject
    constructor() {
        private val client =
            HttpClient(OkHttp) {
                engine {
                    config {
                        connectTimeout(15, TimeUnit.SECONDS)
                        readTimeout(20, TimeUnit.SECONDS)
                        writeTimeout(15, TimeUnit.SECONDS)
                        retryOnConnectionFailure(true)
                        followRedirects(true)
                    }
                }
            }

        private val json =
            Json {
                isLenient = true
                ignoreUnknownKeys = true
            }

        fun detect(link: String): LinkService? {
            val url = extractUrl(link) ?: return null
            val lower = url.lowercase(Locale.ROOT)
            return when {
                lower.contains("open.spotify.com") || lower.contains("spotify.link") -> LinkService.SPOTIFY
                lower.contains("music.apple.com") || lower.contains("itunes.apple.com") -> LinkService.APPLE_MUSIC
                lower.contains("music.youtube.com") ||
                    lower.contains("youtube.com") ||
                    lower.contains("youtu.be") -> LinkService.YOUTUBE_MUSIC
                lower.contains("deezer.com") || lower.contains("deezer.page.link") -> LinkService.DEEZER
                lower.contains("soundcloud.com") -> LinkService.SOUNDCLOUD
                else -> null
            }
        }

        internal suspend fun fetch(
            text: String,
            appleMusic: AppleMusicPlaylistRepository,
        ): LinkPlaylist {
            val service = detect(text) ?: throw LinkImportException("That link isn't from Spotify, Apple Music, YouTube Music, Deezer or SoundCloud.")
            val link = extractUrl(text) ?: throw LinkImportException("Paste a playlist or album link first.")
            return when (service) {
                LinkService.APPLE_MUSIC -> fetchApple(link, appleMusic)

                LinkService.SPOTIFY -> fetchSpotify(link)
                LinkService.DEEZER -> fetchDeezer(link)
                LinkService.YOUTUBE_MUSIC -> fetchYouTube(link)
                LinkService.SOUNDCLOUD -> fetchSoundCloud(link)
            }
        }

        /** share sheets paste "listen to this! https://…", so only the url is kept */
        private fun extractUrl(text: String): String? =
            Regex("""https?://\S+""")
                .find(text.trim())
                ?.value
                ?.trimEnd('.', ',', ')', '"', '\'', '>', ']')

        // ---- Apple Music: playlists from the page, albums and single songs from the lookup api ----

        private suspend fun fetchApple(
            link: String,
            appleMusic: AppleMusicPlaylistRepository,
        ): LinkPlaylist {
            val lower = link.lowercase(Locale.ROOT)
            // A song is shared either as an album page with ?i=<track>, or - the shape the share
            // sheet produces for a single track - as /song/<slug>/<id>. Only the first one used
            // to be recognised, so a one-song link fell through to the playlist reader and came
            // back as "that link doesn't look like an Apple Music playlist".
            val trackId =
                APPLE_TRACK_ID_REGEX.find(link)?.groupValues?.get(1)
                    ?: APPLE_SONG_PATH_REGEX.find(link)?.groupValues?.get(1)
            val albumId =
                APPLE_ALBUM_ID_REGEX.find(link)?.groupValues?.get(1)
                    ?: APPLE_ALBUM_OLD_ID_REGEX.find(link)?.groupValues?.get(1)

            if (trackId != null && !lower.contains("/playlist/")) {
                val results = itunesResults("https://itunes.apple.com/lookup?id=$trackId&entity=song")
                val track = results.firstOrNull { it.string("wrapperType") == "track" || it.string("kind") == "song" }
                if (track == null) throw LinkImportException("Apple Music could not return that song.")
                return LinkPlaylist(
                    title = track.string("trackName") ?: "Apple Music song",
                    service = LinkService.APPLE_MUSIC,
                    tracks = listOfNotNull(track.toAppleTrack(album = track.string("collectionName"))),
                )
            }

            if (albumId != null && !lower.contains("/playlist/")) {
                val results = itunesResults("https://itunes.apple.com/lookup?id=$albumId&entity=song&limit=200")
                val albumName = results.firstOrNull { it.string("wrapperType") == "collection" }?.string("collectionName")
                val tracks =
                    results
                        .filter { it.string("wrapperType") == "track" || it.string("kind") == "song" }
                        .mapNotNull { it.toAppleTrack(album = albumName ?: it.string("collectionName")) }
                if (tracks.isEmpty()) throw LinkImportException("That Apple Music album has no readable songs.")
                return LinkPlaylist(
                    title = albumName ?: "Apple Music album",
                    service = LinkService.APPLE_MUSIC,
                    tracks = tracks,
                )
            }

            return fetchApplePlaylist(link, appleMusic)
        }

        private suspend fun fetchApplePlaylist(
            link: String,
            appleMusic: AppleMusicPlaylistRepository,
        ): LinkPlaylist {
            val playlist = appleMusic.fetchPlaylist(link)
            return LinkPlaylist(
                title = playlist.title,
                service = LinkService.APPLE_MUSIC,
                tracks =
                    playlist.tracks.map { track ->
                        LinkTrack(
                            title = track.title,
                            artists = track.artists,
                            durationSeconds = track.durationSeconds,
                            thumbnailUrl = track.artworkUrl ?: playlist.artworkUrl,
                        )
                    },
            )
        }

        private fun JsonObject.toAppleTrack(album: String?): LinkTrack? {
            val title = string("trackName") ?: return null
            return LinkTrack(
                title = title,
                artists = listOfNotNull(string("artistName")),
                album = album,
                durationSeconds = ((long("trackTimeMillis") ?: 0L) / 1000L).toInt(),
                thumbnailUrl = string("artworkUrl100")?.replace("100x100", "600x600"),
            )
        }

        private suspend fun itunesResults(url: String): List<JsonObject> {
            val body = getText(url, "Apple Music")
            val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return emptyList()
            return (root["results"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        }

        // ---- Spotify: public embed page, which carries the first tracks of any playlist ----------

        private suspend fun fetchSpotify(link: String): LinkPlaylist {
            val resolved = resolveShortLink(link)
            val match =
                SPOTIFY_REGEX.find(resolved) ?: throw LinkImportException("Paste a Spotify playlist, album or track link.")
            val type = match.groupValues[1].lowercase(Locale.ROOT)
            val id = match.groupValues[2]
            val html = getText("https://open.spotify.com/embed/$type/$id", "Spotify")
            val entity = spotifyEntity(html) ?: throw LinkImportException("That Spotify $type is private, region locked or the page changed.")

            val name = entity.string("name") ?: entity.string("title") ?: "Spotify $type"
            val cover =
                (entity["coverArt"] as? JsonObject)
                    ?.get("sources")
                    ?.let { it as? JsonArray }
                    ?.mapNotNull { it as? JsonObject }
                    ?.maxByOrNull { it.long("width") ?: 0L }
                    ?.string("url")

            if (type == "track") {
                val artists =
                    (entity["artists"] as? JsonArray)
                        ?.mapNotNull { (it as? JsonObject)?.string("name") }
                        .orEmpty()
                        .ifEmpty { listOfNotNull(entity.string("subtitle")) }
                return LinkPlaylist(
                    title = name,
                    service = LinkService.SPOTIFY,
                    tracks =
                        listOf(
                            LinkTrack(
                                title = name,
                                artists = artists,
                                durationSeconds = ((entity.long("duration") ?: 0L) / 1000L).toInt(),
                                thumbnailUrl = cover,
                            ),
                        ),
                )
            }

            val albumName = name.takeIf { type == "album" }
            val tracks =
                (entity["trackList"] as? JsonArray)
                    .orEmpty()
                    .mapNotNull { element ->
                        val obj = element as? JsonObject ?: return@mapNotNull null
                        val title = obj.string("title") ?: return@mapNotNull null
                        LinkTrack(
                            title = title,
                            artists = obj.string("subtitle").orEmpty().replace('\u00A0', ' ').split(", ").filter { it.isNotBlank() },
                            album = albumName,
                            durationSeconds = ((obj.long("duration") ?: 0L) / 1000L).toInt(),
                            thumbnailUrl = cover,
                        )
                    }
            if (tracks.isEmpty()) throw LinkImportException("That Spotify $type has no readable songs.")
            return LinkPlaylist(
                title = name,
                service = LinkService.SPOTIFY,
                tracks = tracks,
                warning =
                    if (type == "playlist" && tracks.size >= SPOTIFY_EMBED_LIMIT) {
                        "Public Spotify links only expose the first $SPOTIFY_EMBED_LIMIT songs; sign in to Spotify under Integrations to copy the rest."
                    } else {
                        null
                    },
            )
        }

        private fun spotifyEntity(html: String): JsonObject? {
            Regex("""<script[^>]*id="?_?_NEXT_DATA__"?[^>]*>(.*?)</script>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
                .find(html)
                ?.groupValues
                ?.get(1)
                ?.let { raw ->
                    runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
                        ?.path("props", "pageProps", "state", "data", "entity")
                        ?.let { it as? JsonObject }
                        ?.let { return it }
                }
            Regex("""<script[^>]*id="?initial-state"?[^>]*>(.*?)</script>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
                .find(html)
                ?.groupValues
                ?.get(1)
                ?.trim()
                ?.let { raw ->
                    val decoded = runCatching { String(Base64.getDecoder().decode(raw), Charsets.UTF_8) }.getOrNull() ?: return@let
                    val root = runCatching { json.parseToJsonElement(decoded).jsonObject }.getOrNull() ?: return@let
                    (root.path("data", "entity") as? JsonObject ?: root.path("entity") as? JsonObject)?.let { return it }
                }
            return null
        }

        // ---- Deezer: open, keyless api ----------------------------------------------------------

        private suspend fun fetchDeezer(link: String): LinkPlaylist {
            val match = DEEZER_REGEX.find(link) ?: throw LinkImportException("Paste a Deezer playlist, album or track link.")
            val type = match.groupValues[1].lowercase(Locale.ROOT)
            val id = match.groupValues[2]
            val info = deezerJson("https://api.deezer.com/$type/$id")

            if (type == "track") {
                val title = info.string("title") ?: throw LinkImportException("Deezer sent something unreadable.")
                return LinkPlaylist(
                    title = title,
                    service = LinkService.DEEZER,
                    tracks =
                        listOf(
                            LinkTrack(
                                title = title,
                                artists = listOfNotNull(info["artist"]?.obj()?.string("name")),
                                album = info["album"]?.obj()?.string("title"),
                                durationSeconds = (info.long("duration") ?: 0L).toInt(),
                                thumbnailUrl = info["album"]?.obj()?.string("cover_xl"),
                            ),
                        ),
                )
            }

            val name = info.string("title") ?: "Deezer $type"
            val albumName = name.takeIf { type == "album" }
            val cover = info.string("cover_xl") ?: info.string("picture_xl")
            val tracks = mutableListOf<LinkTrack>()
            var next: String? = "https://api.deezer.com/$type/$id/tracks?limit=100"
            var guard = 0
            while (next != null && guard < 20) {
                guard += 1
                val page = deezerJson(next)
                (page["data"] as? JsonArray).orEmpty().forEach { element ->
                    val obj = element as? JsonObject ?: return@forEach
                    val title = obj.string("title") ?: return@forEach
                    tracks +=
                        LinkTrack(
                            title = title,
                            artists =
                                listOfNotNull(
                                    obj["artist"]?.obj()?.string("name") ?: info["artist"]?.obj()?.string("name"),
                                ),
                            album = albumName ?: obj["album"]?.obj()?.string("title"),
                            durationSeconds = (obj.long("duration") ?: 0L).toInt(),
                            thumbnailUrl = cover,
                        )
                }
                next = page.string("next")?.takeIf { it.startsWith("https://api.deezer.com/") }
            }
            if (tracks.isEmpty()) throw LinkImportException("That Deezer $type has no readable songs.")
            return LinkPlaylist(title = name, service = LinkService.DEEZER, tracks = tracks)
        }

        private suspend fun deezerJson(url: String): JsonObject {
            repeat(4) { attempt ->
                val body = getText(url, "Deezer")
                val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                    ?: throw LinkImportException("Deezer sent something unreadable.")
                val error = obj["error"] as? JsonObject
                if (error == null) return obj
                val code = (error["code"] as? JsonPrimitive)?.intOrNull
                if (code == 4 && attempt < 3) {
                    kotlinx.coroutines.delay((attempt + 1) * 1500L)
                    return@repeat
                }
                throw LinkImportException(
                    if ((error.string("message") ?: "").contains("no data", ignoreCase = true)) {
                        "That Deezer link is private or doesn't exist."
                    } else {
                        "Deezer: ${error.string("message") ?: "unknown error"}"
                    },
                )
            }
            throw LinkImportException("Deezer is rate limiting right now. Try again in a moment.")
        }

        // ---- YouTube Music: the app's own innertube client --------------------------------------

        private suspend fun fetchYouTube(link: String): LinkPlaylist {
            val listId = YT_LIST_REGEX.find(link)?.groupValues?.get(1)
            val browseId = YT_BROWSE_REGEX.find(link)?.groupValues?.get(1)
            val videoId = YT_VIDEO_REGEX.find(link)?.groupValues?.get(1)

            if (browseId != null && browseId.startsWith("MPREb_")) {
                val page = YouTube.album(browseId).getOrElse { throw LinkImportException("Couldn't open that YouTube Music album.") }
                val tracks =
                    page.songs.map { song ->
                        LinkTrack(
                            title = song.title,
                            artists = song.artists.map { it.name },
                            album = page.album.title,
                            durationSeconds = song.duration ?: 0,
                            thumbnailUrl = song.thumbnail,
                            videoId = song.id,
                        )
                    }
                if (tracks.isEmpty()) throw LinkImportException("That album has no songs.")
                return LinkPlaylist(title = page.album.title, service = LinkService.YOUTUBE_MUSIC, tracks = tracks)
            }

            if (listId != null) {
                val page = YouTube.playlist(listId).getOrElse { throw LinkImportException("Couldn't open that YouTube playlist. Is it public?") }
                val tracks =
                    page.songs.map { song ->
                        LinkTrack(
                            title = song.title,
                            artists = song.artists.map { it.name },
                            album = null,
                            durationSeconds = song.duration ?: 0,
                            thumbnailUrl = song.thumbnail,
                            videoId = song.id,
                        )
                    }
                if (tracks.isEmpty()) throw LinkImportException("That YouTube playlist is empty.")
                return LinkPlaylist(
                    title = page.playlist.title,
                    service = LinkService.YOUTUBE_MUSIC,
                    tracks = tracks,
                    warning =
                        if (page.songsContinuation != null) {
                            "YouTube only handed over the first ${tracks.size} songs of that playlist."
                        } else {
                            null
                        },
                )
            }

            if (videoId != null) {
                val songs = YouTube.queue(listOf(videoId)).getOrElse { throw LinkImportException("Couldn't read that YouTube track.") }
                val song = songs.firstOrNull()
                return LinkPlaylist(
                    title = song?.title ?: "YouTube track",
                    service = LinkService.YOUTUBE_MUSIC,
                    tracks =
                        listOf(
                            LinkTrack(
                                title = song?.title ?: "YouTube track",
                                artists = song?.artists?.map { it.name }.orEmpty(),
                                durationSeconds = song?.duration ?: 0,
                                thumbnailUrl = song?.thumbnail ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
                                videoId = videoId,
                            ),
                        ),
                )
            }

            throw LinkImportException("Paste a YouTube Music playlist, album or track link.")
        }

        // ---- SoundCloud: the api-v2 endpoint its own website calls ------------------------------

        private suspend fun fetchSoundCloud(link: String): LinkPlaylist {
            val trackMatch = SOUNDCLOUD_TRACK_REGEX.find(link)
            if (trackMatch != null && !link.contains("/sets/")) {
                val pageUrl = "https://soundcloud.com/${trackMatch.groupValues[1]}/${trackMatch.groupValues[2]}"
                val track =
                    soundCloudJson("$API/resolve?url=${URLEncoder.encode(pageUrl, "UTF-8")}") as? JsonObject
                        ?: throw LinkImportException("SoundCloud sent something unreadable.")
                val title = track.string("title") ?: "SoundCloud track"
                return LinkPlaylist(
                    title = title,
                    service = LinkService.SOUNDCLOUD,
                    tracks =
                        listOf(
                            LinkTrack(
                                title = title,
                                artists =
                                    listOfNotNull(
                                        (track["publisher_metadata"] as? JsonObject)?.string("artist")
                                            ?: (track["user"] as? JsonObject)?.string("username"),
                                    ),
                                durationSeconds = ((track.long("duration") ?: 0L) / 1000L).toInt(),
                                thumbnailUrl = track.string("artwork_url")?.replace("-large.", "-t500x500."),
                            ),
                        ),
                )
            }

            val match = SOUNDCLOUD_REGEX.find(link) ?: throw LinkImportException("Paste a SoundCloud track, playlist or album link.")
            val user = match.groupValues[1]
            val set = match.groupValues[2]
            val secret = match.groupValues[3].takeIf { it.isNotBlank() }
            val pageUrl =
                buildString {
                    append("https://soundcloud.com/$user/sets/$set")
                    if (secret != null) append("/$secret")
                }

            if (secret == null && !link.contains("/sets/")) {
                throw LinkImportException("Paste a SoundCloud playlist or album link.")
            }

            val playlist =
                soundCloudJson("$API/resolve?url=${URLEncoder.encode(pageUrl, "UTF-8")}") as? JsonObject
                    ?: throw LinkImportException("SoundCloud sent something unreadable.")
            val name = playlist.string("title") ?: "SoundCloud playlist"
            val entries = (playlist["tracks"] as? JsonArray).orEmpty()
            val isAlbum = (playlist["is_album"] as? JsonPrimitive)?.booleanOrNull == true
            val full = LinkedHashMap<String, JsonObject>()
            val missing = mutableListOf<String>()
            entries.forEach { element ->
                val obj = element as? JsonObject ?: return@forEach
                val id = obj.long("id")?.toString() ?: return@forEach
                if (obj.string("title") != null) full[id] = obj else missing += id
            }
            missing.chunked(TRACK_BATCH).forEach { ids ->
                (soundCloudJson("$API/tracks?ids=${ids.joinToString(",")}") as? JsonArray).orEmpty().forEach { element ->
                    val obj = element as? JsonObject ?: return@forEach
                    obj.long("id")?.toString()?.let { full[it] = obj }
                }
            }
            val tracks =
                entries.mapNotNull { element ->
                    val obj = element as? JsonObject ?: return@mapNotNull null
                    val track = obj.long("id")?.toString()?.let(full::get) ?: return@mapNotNull null
                    val title = track.string("title") ?: return@mapNotNull null
                    LinkTrack(
                        title = title,
                        artists =
                            listOfNotNull(
                                (track["publisher_metadata"] as? JsonObject)?.string("artist")
                                    ?: (track["user"] as? JsonObject)?.string("username"),
                            ),
                        album = name.takeIf { isAlbum },
                        durationSeconds = ((track.long("duration") ?: 0L) / 1000L).toInt(),
                        thumbnailUrl = track.string("artwork_url")?.replace("-large.", "-t500x500."),
                    )
                }
            if (tracks.isEmpty()) throw LinkImportException("That SoundCloud playlist has no readable songs.")
            return LinkPlaylist(title = name, service = LinkService.SOUNDCLOUD, tracks = tracks)
        }

        private suspend fun soundCloudJson(url: String): JsonElement {
            repeat(2) { attempt ->
                val id = clientId ?: readSoundCloudClientId()
                val response = client.get("$url&client_id=$id")
                when (response.status.value) {
                    in 200..299 -> return json.parseToJsonElement(response.bodyAsText())
                    401, 403 -> if (attempt == 0) clientId = null
                    404 -> throw LinkImportException("That SoundCloud playlist is private or doesn't exist.")
                    429 -> throw LinkImportException("SoundCloud is rate limiting us. Try again in a minute.")
                    else -> throw LinkImportException("SoundCloud answered with an error (${response.status.value}).")
                }
            }
            throw LinkImportException("SoundCloud didn't let us in. Try again in a bit.")
        }

        private suspend fun readSoundCloudClientId(): String {
            val home = getText("https://soundcloud.com/", "SoundCloud")
            SOUNDCLOUD_CLIENT_ID_REGEX.find(home)?.groupValues?.get(1)?.let {
                clientId = it
                return it
            }
            val scripts =
                SOUNDCLOUD_ASSET_REGEX
                    .findAll(home)
                    .map { it.value }
                    .distinct()
                    .toList()
                    .takeLast(6)
            for (scriptUrl in scripts.asReversed()) {
                val js = runCatching { getText(scriptUrl, "SoundCloud") }.getOrNull() ?: continue
                SOUNDCLOUD_CLIENT_ID_REGEX.find(js)?.groupValues?.get(1)?.let {
                    clientId = it
                    return it
                }
            }
            throw LinkImportException("SoundCloud changed its page, so links can't be read right now.")
        }

        // ---- http helpers -----------------------------------------------------------------------

        /** spotify.link and deezer.page.link hand out a redirect page; the target is inside it */
        private suspend fun resolveShortLink(url: String): String {
            if (SPOTIFY_REGEX.containsMatchIn(url)) return url
            val body = runCatching { getText(url, "Short link") }.getOrNull() ?: return url
            SPOTIFY_REGEX.find(body)?.let { return "https://open.spotify.com/${it.groupValues[1]}/${it.groupValues[2]}" }
            DEEZER_REGEX.find(body)?.let { return "https://www.deezer.com/${it.groupValues[1]}/${it.groupValues[2]}" }
            return url
        }

        private suspend fun getText(
            url: String,
            what: String,
        ): String {
            val response = client.get(url) { header(what) }
            if (response.status.value !in 200..299) {
                throw LinkImportException("$what couldn't load that link (${response.status.value}).")
            }
            return response.bodyAsText()
        }

        private fun io.ktor.client.request.HttpRequestBuilder.header(what: String) {
            headers {
                append(HttpHeaders.UserAgent, BROWSER_USER_AGENT)
                append(HttpHeaders.Accept, "text/html,application/json,application/xhtml+xml")
                append(HttpHeaders.AcceptLanguage, "en-US,en;q=0.9")
            }
        }

        @Volatile
        private var clientId: String? = null

        private companion object {
            const val API = "https://api-v2.soundcloud.com"
            const val SPOTIFY_EMBED_LIMIT = 100
            const val TRACK_BATCH = 50

            const val BROWSER_USER_AGENT =
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

            val SPOTIFY_REGEX = Regex("""open\.spotify\.com/(?:intl-[a-z-]+/)?(playlist|album|track)/([A-Za-z0-9]+)""", RegexOption.IGNORE_CASE)
            val DEEZER_REGEX = Regex("""deezer\.com/(?:[a-z]{2}/)?(playlist|album|track)/(\d+)""", RegexOption.IGNORE_CASE)
            val YT_LIST_REGEX = Regex("""[?&]list=([A-Za-z0-9_-]+)""")
            val YT_BROWSE_REGEX = Regex("""music\.youtube\.com/(?:browse|playlist)/((?:VL|MPREb_)?[A-Za-z0-9_-]+)""")
            val YT_VIDEO_REGEX = Regex("""(?:youtu\.be/|[?&]v=|music\.youtube\.com/watch\?v=)([A-Za-z0-9_-]{11})""")
            val APPLE_TRACK_ID_REGEX = Regex("""[?&]i=(\d+)""")
            val APPLE_SONG_PATH_REGEX = Regex("""/song/[^/?#]+/(\d+)""")
            val APPLE_ALBUM_ID_REGEX = Regex("""/album/[^/?#]*/(\d+)""")
            val APPLE_ALBUM_OLD_ID_REGEX = Regex("""/album/id(\d+)""")
            val SOUNDCLOUD_TRACK_REGEX = Regex("""soundcloud\.com/([^/?#]+)/([^/?#]+)""")
            val SOUNDCLOUD_REGEX = Regex("""soundcloud\.com/([^/?#]+)/sets/([^/?#]+)(?:/(s-[A-Za-z0-9_-]+))?""")
            val SOUNDCLOUD_CLIENT_ID_REGEX = Regex("""(?:client_?id["']?\s*[:=]\s*["']?)([A-Za-z0-9]{20,40})""", RegexOption.IGNORE_CASE)
            val SOUNDCLOUD_ASSET_REGEX = Regex("""https://a-v2\.sndcdn\.com/assets/[^"'\s]+\.js""")
        }
    }

private fun JsonObject.path(vararg keys: String): JsonElement? {
    var current: JsonElement = this
    keys.forEach { key ->
        val obj = current as? JsonObject ?: return null
        current = obj[key] ?: return null
    }
    return current
}

private fun JsonObject.string(key: String): String? =
    (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }

private fun JsonObject.long(key: String): Long? =
    (this[key] as? JsonPrimitive)?.let { it.longOrNull ?: it.content.toLongOrNull() }

private fun JsonElement?.obj(): JsonObject? = this as? JsonObject

private fun JsonElement?.array(): List<JsonElement> = (this as? JsonArray).orEmpty()
