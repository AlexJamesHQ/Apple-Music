/*
 * Apple-Music (2026)
 * © Rukamori — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.canvas

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.cache.HttpCache
import io.ktor.client.plugins.compression.ContentEncoding
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import dev.citali.lunartune.canvas.models.CanvasArtwork
import dev.citali.lunartune.canvas.models.matchesSongIdentity
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Canvas lookups in the order that actually answers on a phone.
 *
 * The old chain started with `artwork-lunartune.koiiverse.cloud`, which no longer resolves at
 * all: every song change paid a full connect timeout before anything else was tried, and the
 * screen usually moved on before the lookup finished, so canvas looked permanently absent. The
 * dead host is gone. What is left is the host that answers (a thin catalog proxy) followed by
 * the in-app Apple Music provider, which reads the catalogue directly and needs no third party.
 *
 * Every step is logged through [android.util.Log] so the next bug report says which step returned
 * what, instead of a single silent "no canvas".
 */
object AppleMusicCanvas {
    private const val TAG = "AppleMusicCanvas"

    private const val BASE_URL = "https://artwork.boidu.dev/"

    @Volatile
    private var bearerToken: String? = null

    fun initialize(bearerToken: String?) {
        this.bearerToken = bearerToken?.trim()?.takeIf { it.isNotEmpty() }
    }

    private val json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            explicitNulls = false
        }

    private val client by lazy {
        HttpClient(OkHttp) {
            install(ContentNegotiation) { json(json) }
            // The host answers quickly or not at all; a song change must never wait behind a
            // dead socket, because the player has already moved on by then.
            install(HttpTimeout) {
                connectTimeoutMillis = 5_000
                requestTimeoutMillis = 8_000
                socketTimeoutMillis = 8_000
            }
            install(ContentEncoding) {
                gzip()
                deflate()
            }
            install(HttpCache)
            defaultRequest {
                url(BASE_URL)
            }
            expectSuccess = false
        }
    }

    private data class CacheEntry(
        val value: CanvasArtwork?,
        val expiresAtMs: Long,
    )

    private val cache = ConcurrentHashMap<String, CacheEntry>()
    private val ttlMs = 60_000L

    /**
     * One GET against the canvas host. Returns null for every non-answer (transport failure, a
     * non-200, or a body that does not decode) and says which one it was.
     */
    private suspend fun queryHost(
        label: String,
        block: HttpRequestBuilder.() -> Unit,
    ): CanvasArtwork? {
        val response =
            try {
                client.get(block)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                android.util.Log.w(TAG, "$label: host failed (${error::class.java.simpleName}: ${error.message})")
                return null
            }
        if (response.status != HttpStatusCode.OK) {
            android.util.Log.d(TAG, "$label: host answered ${response.status}")
            return null
        }
        val artwork =
            runCatching { response.body<CanvasArtwork>() }
                .onFailure { android.util.Log.w(TAG, "$label: body did not decode (${it.message})") }
                .getOrNull()
        if (artwork == null) return null
        android.util.Log.d(
            TAG,
            "$label: host returned name='${artwork.name}' artist='${artwork.artist}' " +
                "vertical=${!artwork.animatedVertical.isNullOrBlank()} " +
                "horizontal=${!artwork.animated.isNullOrBlank()}",
        )
        return artwork
    }

    suspend fun getBySongArtist(
        song: String,
        artist: String,
        storefront: String = "us",
        forceRefresh: Boolean = false,
    ): CanvasArtwork? {
        val key = cacheKey("sa", song, artist, storefront)
        if (forceRefresh) {
            cache.remove(key)
        } else {
            cache[key]?.let { entry ->
                if (entry.expiresAtMs > System.currentTimeMillis()) return entry.value
                cache.remove(key)
            }
        }

        val value =
            queryHost("song '$song' by '$artist'") {
                parameter("s", song)
                parameter("a", artist)
                parameter("storefront", storefront)
                if (forceRefresh) header(HttpHeaders.CacheControl, "no-cache")
            }?.takeIf { artwork -> artwork.matchesSongIdentity(song, artist) }
                ?: AppleMusicProvider
                    .getBySongArtist(song, artist, null, storefront, forceRefresh)
                    ?.also { artwork ->
                        android.util.Log.d(
                            TAG,
                            "song '$song' by '$artist': apple catalog matched '${artwork.name}' " +
                                "vertical=${!artwork.animatedVertical.isNullOrBlank()}",
                        )
                    }?.takeIf { artwork -> artwork.matchesSongIdentity(song, artist) }

        cache[key] =
            CacheEntry(
                value = value,
                expiresAtMs = System.currentTimeMillis() + ttlMs,
            )

        if (value == null) android.util.Log.d(TAG, "song '$song' by '$artist': no canvas from any source")
        return value
    }

    suspend fun getByAlbumId(albumId: String): CanvasArtwork? {
        val key = cacheKey("id", albumId)
        cache[key]?.let { entry ->
            if (entry.expiresAtMs > System.currentTimeMillis()) return entry.value
            cache.remove(key)
        }

        val value =
            queryHost("album $albumId") {
                parameter("id", albumId)
            } ?: AppleMusicProvider.getByAlbumId(albumId)

        cache[key] =
            CacheEntry(
                value = value,
                expiresAtMs = System.currentTimeMillis() + ttlMs,
            )

        return value
    }

    suspend fun getByAlbumUrl(url: String): CanvasArtwork? {
        val key = cacheKey("url", url)
        cache[key]?.let { entry ->
            if (entry.expiresAtMs > System.currentTimeMillis()) return entry.value
            cache.remove(key)
        }

        val value =
            queryHost("album url $url") {
                parameter("url", url)
            } ?: parseAppleMusicAlbumUrl(url)?.let { (albumId, storefront) ->
                AppleMusicProvider.getByAlbumId(albumId, storefront)
            }

        cache[key] =
            CacheEntry(
                value = value,
                expiresAtMs = System.currentTimeMillis() + ttlMs,
            )

        return value
    }

    suspend fun isHealthy(): Boolean {
        val response = runCatching { client.get("health") }.getOrNull() ?: return false
        return response.status == HttpStatusCode.OK
    }

    private fun parseAppleMusicAlbumUrl(url: String): Pair<String, String>? {
        if (!url.contains("music.apple.com")) return null
        val albumPart = url.substringAfter("/album/", "").substringBefore("?")
        val albumId = albumPart.substringAfterLast("/", "")
        if (albumId.isBlank() || !albumId.all { it.isDigit() }) return null
        val storefront = url.substringAfter("music.apple.com/").substringBefore("/")
        if (storefront.isBlank()) return null
        return albumId to storefront
    }

    private fun cacheKey(
        prefix: String,
        vararg parts: String,
    ): String {
        val normalized =
            parts
                .map { it.trim().lowercase(Locale.ROOT) }
                .joinToString("|")
        return "$prefix|$normalized"
    }
}
