/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * © 2026 ΛLΞX JΛMΞS — github.com/AlexJamesHQ (fork modifications, GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.lastfm

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.forms.FormDataContent
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.Parameters
import io.ktor.http.isSuccess
import java.security.MessageDigest

/**
 * The keyless half of Last.fm: the old audioscrobbler handshake, which authenticates with nothing
 * but the account's own username and password, so scrobbling never needs an API key or secret.
 *
 * The handshake answers in plain text:
 * ```
 * OK
 * <session id>
 * <now playing url>
 * <submission url>
 * ```
 * Every scrobble then goes to the submission url with that session id.
 */
object LegacyScrobbler {
    const val HANDSHAKE_URL = "https://post.audioscrobbler.com/"
    const val CLIENT_ID = "apm"
    const val CLIENT_VERSION = "1.0"

    private const val PROTOCOL_VERSION = "1.2.1"

    data class Session(
        val sessionId: String,
        val nowPlayingUrl: String,
        val submissionUrl: String,
    )

    @Volatile
    var session: Session? = null

    val isActive: Boolean
        get() = session != null

    fun restore(value: Session?) {
        session = value
    }

    fun clear() {
        session = null
    }

    private val client by lazy { HttpClient(OkHttp) { expectSuccess = false } }

    private fun md5(value: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(value.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    /** Last.fm wants md5(md5(password) + timestamp), not the password itself */
    fun authToken(
        password: String,
        timestamp: Long,
    ): String = md5(md5(password) + timestamp.toString())

    suspend fun handshake(
        username: String,
        password: String,
    ): Result<Session> =
        runCatching {
            val timestamp = System.currentTimeMillis() / 1000
            val token = authToken(password, timestamp)
            val response =
                client.get(HANDSHAKE_URL) {
                    headers.append(HttpHeaders.UserAgent, USER_AGENT)
                    parameter("hs", "true")
                    parameter("p", PROTOCOL_VERSION)
                    parameter("c", CLIENT_ID)
                    parameter("v", CLIENT_VERSION)
                    parameter("u", username.trim())
                    parameter("t", timestamp.toString())
                    parameter("a", token)
                }
            val text = response.bodyAsText().trim()
            if (!response.status.isSuccess()) {
                throw LastFM.LastFmException(response.status.value, response.status.description)
            }
            val lines = text.lines()
            when (lines.firstOrNull()?.trim()) {
                "OK" -> {
                    if (lines.size < 4) {
                        throw LastFM.LastFmException(13, "The scrobbling service answered with an incomplete handshake.")
                    }
                    Session(
                        sessionId = lines[1].trim(),
                        nowPlayingUrl = lines[2].trim(),
                        submissionUrl = lines[3].trim(),
                    ).also { session = it }
                }

                "BADAUTH" -> throw LastFM.LastFmException(4, "Invalid username or password.")
                "BADTIME" -> throw LastFM.LastFmException(13, "This device's clock is too far off for Last.fm.")
                "BANNED" -> throw LastFM.LastFmException(26, "This Last.fm account is suspended.")
                "BADSESSION" -> throw LastFM.LastFmException(9, "The Last.fm session expired. Log in again.")
                else -> throw LastFM.LastFmException(13, text.ifBlank { "Last.fm did not accept the login." })
            }
        }

    suspend fun updateNowPlaying(
        artist: String,
        track: String,
        album: String? = null,
        duration: Int? = null,
        trackNumber: Int? = null,
    ): Result<Unit> =
        runCatching {
            val current = session ?: throw LastFM.LastFmException(9, "Session key missing")
            val response =
                client.post(current.nowPlayingUrl) {
                    headers.append(HttpHeaders.UserAgent, USER_AGENT)
                    setBody(
                        FormDataContent(
                            Parameters.build {
                                append("s", current.sessionId)
                                append("a[0]", artist)
                                append("t[0]", track)
                                album?.let { append("b[0]", it) }
                                duration?.let { append("l[0]", it.toString()) }
                                trackNumber?.let { append("n[0]", it.toString()) }
                            },
                        ),
                    )
                }
            checkResponse(response.status.value, response.bodyAsText())
        }

    suspend fun scrobble(
        artist: String,
        track: String,
        timestamp: Long,
        album: String? = null,
        duration: Int? = null,
        trackNumber: Int? = null,
    ): Result<Unit> =
        runCatching {
            val current = session ?: throw LastFM.LastFmException(9, "Session key missing")
            val response =
                client.post(current.submissionUrl) {
                    headers.append(HttpHeaders.UserAgent, USER_AGENT)
                    setBody(
                        FormDataContent(
                            Parameters.build {
                                append("s", current.sessionId)
                                append("a[0]", artist)
                                append("t[0]", track)
                                append("i[0]", timestamp.toString())
                                // P: the song was picked by the listener, L: it came from Last.fm radio
                                append("o[0]", "P")
                                append("r[0]", "L")
                                append("l[0]", (duration ?: 0).toString())
                                album?.let { append("b[0]", it) }
                                trackNumber?.let { append("n[0]", it.toString()) }
                            },
                        ),
                    )
                }
            checkResponse(response.status.value, response.bodyAsText())
        }

    private fun checkResponse(
        status: Int,
        body: String,
    ) {
        val text = body.trim()
        if (status !in 200..299) {
            throw LastFM.LastFmException(status, "Last.fm answered with $status.")
        }
        when {
            text.startsWith("OK") -> Unit
            text.startsWith("BADSESSION") -> {
                session = null
                throw LastFM.LastFmException(9, "The Last.fm session expired. Log in again.")
            }

            text.isBlank() -> Unit
            else -> throw LastFM.LastFmException(13, text.lineSequence().first())
        }
    }

    private const val USER_AGENT = "Apple-Music (https://github.com/AlexJamesHQ/Apple-Music)"
}
