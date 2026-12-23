/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * © 2026 ΛLΞX JΛMΞS — github.com/AlexJamesHQ (fork modifications, GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.scrobbling

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import dev.citali.lunartune.BuildConfig
import dev.citali.lunartune.constants.EnableLastFMScrobblingKey
import dev.citali.lunartune.constants.LastFMApiKeyOverrideKey
import dev.citali.lunartune.constants.LastFMCustomEndpointKey
import dev.citali.lunartune.constants.LastFMProviderKey
import dev.citali.lunartune.constants.LastFMSecretOverrideKey
import dev.citali.lunartune.constants.LastFMSessionKey
import dev.citali.lunartune.constants.LegacyLastFMSessionIdKey
import dev.citali.lunartune.constants.LegacyLastFmNowPlayingUrlKey
import dev.citali.lunartune.constants.LegacyLastFmSubmissionUrlKey
import dev.citali.lunartune.constants.LastFMUseNowPlaying
import dev.citali.lunartune.constants.LastFMUsernameKey
import dev.citali.lunartune.constants.LastFmProvider
import dev.citali.lunartune.constants.ScrobbleDelayPercentKey
import dev.citali.lunartune.constants.ScrobbleDelaySecondsKey
import dev.citali.lunartune.constants.ScrobbleMinSongDurationKey
import dev.citali.lunartune.extensions.toEnum
import dev.citali.lunartune.lastfm.LastFM
import dev.citali.lunartune.lastfm.LegacyScrobbler
import dev.citali.lunartune.lastfm.models.Authentication
import dev.citali.lunartune.utils.dataStore
import javax.inject.Inject
import javax.inject.Singleton

data class LastFmSettingsData(
    val serviceConfig: LastFmServiceConfig,
    val username: String,
    val sessionKey: String,
    val legacySessionId: String,
    val scrobblingEnabled: Boolean,
    val nowPlayingEnabled: Boolean,
    val minTrackDurationSeconds: Int,
    val scrobbleDelayPercent: Float,
    val scrobbleDelaySeconds: Int,
) {
    val isLoggedIn: Boolean
        get() = sessionKey.isNotBlank() || legacySessionId.isNotBlank()
}

data class LastFmServiceConfig(
    val provider: LastFmProvider,
    val customEndpoint: String,
    val apiKeyOverride: String,
    val secretOverride: String,
    val endpoint: String,
    val apiKey: String,
    val secret: String,
    val endpointValid: Boolean,
) {
    val initialized: Boolean
        get() = endpointValid && apiKey.isNotBlank() && secret.isNotBlank()

    fun apply(sessionKey: String?) {
        LastFM.configure(
            endpoint = endpoint,
            apiKey = apiKey,
            secret = secret,
            // Never hand a session to a client that has no key to sign with.
            sessionKey = sessionKey.takeIf { initialized && endpointValid },
        )
    }

    companion object {
        fun fromPreferences(
            preferences: Preferences,
            defaultApiKey: String = BuildConfig.LASTFM_API_KEY,
            defaultSecret: String = BuildConfig.LASTFM_SECRET,
        ): LastFmServiceConfig {
            val provider = preferences[LastFMProviderKey].toEnum(LastFmProvider.LASTFM)
            val customEndpoint = preferences[LastFMCustomEndpointKey].orEmpty()
            val apiKeyOverride = preferences[LastFMApiKeyOverrideKey].orEmpty()
            val secretOverride = preferences[LastFMSecretOverrideKey].orEmpty()

            return fromValues(
                provider = provider,
                customEndpoint = customEndpoint,
                apiKeyOverride = apiKeyOverride,
                secretOverride = secretOverride,
                defaultApiKey = defaultApiKey,
                defaultSecret = defaultSecret,
            )
        }

        fun fromValues(
            provider: LastFmProvider,
            customEndpoint: String,
            apiKeyOverride: String,
            secretOverride: String,
            defaultApiKey: String = BuildConfig.LASTFM_API_KEY,
            defaultSecret: String = BuildConfig.LASTFM_SECRET,
        ): LastFmServiceConfig {
            val normalizedCustomEndpoint = normalizeEndpointOrNull(customEndpoint)
            val endpoint =
                when (provider) {
                    LastFmProvider.LASTFM -> LastFM.DEFAULT_API_ENDPOINT
                    LastFmProvider.LIBREFM -> LastFM.LIBREFM_API_ENDPOINT
                    LastFmProvider.CUSTOM -> normalizedCustomEndpoint ?: LastFM.DEFAULT_API_ENDPOINT
                }
            val endpointValid = provider != LastFmProvider.CUSTOM || normalizedCustomEndpoint != null
            // A credential the user typed always wins, Last.fm included: builds that ship without
            // LASTFM_API_KEY/LASTFM_SECRET would otherwise never be able to authenticate, because
            // Last.fm has no "any key works" mode.
            val apiKey =
                when (provider) {
                    LastFmProvider.LASTFM -> apiKeyOverride.ifBlank { defaultApiKey }
                    LastFmProvider.LIBREFM,
                    LastFmProvider.CUSTOM,
                    -> apiKeyOverride.ifBlank { LastFM.FALLBACK_COMPAT_API_KEY }
                }
            val secret =
                when (provider) {
                    LastFmProvider.LASTFM -> secretOverride.ifBlank { defaultSecret }
                    LastFmProvider.LIBREFM,
                    LastFmProvider.CUSTOM,
                    -> secretOverride.ifBlank { LastFM.FALLBACK_COMPAT_SECRET }
                }

            return LastFmServiceConfig(
                provider = provider,
                customEndpoint = customEndpoint,
                apiKeyOverride = apiKeyOverride,
                secretOverride = secretOverride,
                endpoint = endpoint,
                apiKey = apiKey,
                secret = secret,
                endpointValid = endpointValid,
            )
        }

        fun normalizeEndpointOrNull(endpoint: String): String? = runCatching { LastFM.normalizeEndpoint(endpoint) }.getOrNull()
    }
}

@Singleton
class LastFmSettingsRepository
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        fun observeSettings(): Flow<LastFmSettingsData> = context.dataStore.data.map(::settingsFromPreferences)

        suspend fun login(
            username: String,
            password: String,
        ): Result<Authentication> {
            val current = context.dataStore.data.first()
            val settings = settingsFromPreferences(current)
            if (!settings.serviceConfig.initialized) {
                // No API key anywhere in this build: fall back to the keyless audioscrobbler
                // handshake, which signs in with the account's own username and password.
                return LegacyScrobbler
                    .handshake(username.trim(), password)
                    .onSuccess { legacy ->
                        context.dataStore.edit { preferences ->
                            preferences[LastFMUsernameKey] = username.trim()
                            preferences[LegacyLastFMSessionIdKey] = legacy.sessionId
                            preferences[LegacyLastFmNowPlayingUrlKey] = legacy.nowPlayingUrl
                            preferences[LegacyLastFmSubmissionUrlKey] = legacy.submissionUrl
                            preferences.remove(LastFMSessionKey)
                        }
                    }.map { legacy ->
                        Authentication(
                            session =
                                Authentication.Session(
                                    name = username.trim(),
                                    key = legacy.sessionId,
                                    subscriber = 0,
                                ),
                        )
                    }
            }

            settings.serviceConfig.apply(sessionKey = null)
            return LastFM
                .getMobileSession(username.trim(), password)
                .onSuccess { authentication ->
                    context.dataStore.edit { preferences ->
                        preferences[LastFMUsernameKey] = authentication.session.name
                        preferences[LastFMSessionKey] = authentication.session.key
                    }
                    LastFM.sessionKey = authentication.session.key
                }
        }

        suspend fun logout() {
            LegacyScrobbler.clear()
            context.dataStore.edit { preferences ->
                clearSession(preferences)
                preferences[EnableLastFMScrobblingKey] = false
                preferences[LastFMUseNowPlaying] = false
            }
            LastFM.sessionKey = null
        }

        suspend fun saveServiceConfig(
            provider: LastFmProvider,
            customEndpoint: String,
            apiKeyOverride: String,
            secretOverride: String,
        ): LastFmServiceConfig? {
            val normalizedEndpoint =
                if (provider == LastFmProvider.CUSTOM) {
                    LastFmServiceConfig.normalizeEndpointOrNull(customEndpoint) ?: return null
                } else {
                    customEndpoint.trim()
                }
            val nextApiKey = apiKeyOverride.trim()
            val nextSecret = secretOverride.trim()
            var nextConfig: LastFmServiceConfig? = null

            context.dataStore.edit { preferences ->
                val previous = LastFmServiceConfig.fromPreferences(preferences)
                val changed =
                    previous.provider != provider ||
                        previous.customEndpoint != normalizedEndpoint ||
                        previous.apiKeyOverride != nextApiKey ||
                        previous.secretOverride != nextSecret

                preferences[LastFMProviderKey] = provider.name
                preferences[LastFMCustomEndpointKey] = normalizedEndpoint
                preferences[LastFMApiKeyOverrideKey] = nextApiKey
                preferences[LastFMSecretOverrideKey] = nextSecret

                if (changed) {
                    clearSession(preferences)
                    preferences[EnableLastFMScrobblingKey] = false
                    preferences[LastFMUseNowPlaying] = false
                }

                nextConfig = LastFmServiceConfig.fromPreferences(preferences)
            }

            nextConfig?.apply(sessionKey = null)
            return nextConfig
        }

        suspend fun setScrobblingEnabled(enabled: Boolean) {
            context.dataStore.edit { preferences ->
                preferences[EnableLastFMScrobblingKey] = enabled
                if (!enabled) {
                    preferences[LastFMUseNowPlaying] = false
                }
            }
        }

        suspend fun setNowPlayingEnabled(enabled: Boolean) {
            context.dataStore.edit { preferences ->
                preferences[LastFMUseNowPlaying] = enabled
            }
        }

        suspend fun setMinTrackDurationSeconds(value: Int) {
            context.dataStore.edit { preferences ->
                preferences[ScrobbleMinSongDurationKey] = value
            }
        }

        suspend fun setScrobbleDelayPercent(value: Float) {
            context.dataStore.edit { preferences ->
                preferences[ScrobbleDelayPercentKey] = value
            }
        }

        suspend fun setScrobbleDelaySeconds(value: Int) {
            context.dataStore.edit { preferences ->
                preferences[ScrobbleDelaySecondsKey] = value
            }
        }

        private fun settingsFromPreferences(preferences: Preferences): LastFmSettingsData {
            val serviceConfig = LastFmServiceConfig.fromPreferences(preferences)
            return LastFmSettingsData(
                serviceConfig = serviceConfig,
                username = preferences[LastFMUsernameKey].orEmpty(),
                // A session key from an older build is dead the moment the API credentials are
                // gone: keeping it made the app look logged in while every scrobble came back
                // "Invalid API key". Without credentials only the keyless session counts.
                sessionKey =
                    if (serviceConfig.initialized) {
                        preferences[LastFMSessionKey].orEmpty()
                    } else {
                        ""
                    },
                legacySessionId = preferences[LegacyLastFMSessionIdKey].orEmpty(),
                scrobblingEnabled = preferences[EnableLastFMScrobblingKey] ?: true,
                nowPlayingEnabled = preferences[LastFMUseNowPlaying] ?: true,
                minTrackDurationSeconds = preferences[ScrobbleMinSongDurationKey] ?: LastFM.DEFAULT_SCROBBLE_MIN_SONG_DURATION,
                scrobbleDelayPercent = preferences[ScrobbleDelayPercentKey] ?: LastFM.DEFAULT_SCROBBLE_DELAY_PERCENT,
                scrobbleDelaySeconds = preferences[ScrobbleDelaySecondsKey] ?: LastFM.DEFAULT_SCROBBLE_DELAY_SECONDS,
            )
        }

        private fun clearSession(preferences: androidx.datastore.preferences.core.MutablePreferences) {
            preferences.remove(LastFMUsernameKey)
            preferences.remove(LastFMSessionKey)
            preferences.remove(LegacyLastFMSessionIdKey)
            preferences.remove(LegacyLastFmNowPlayingUrlKey)
            preferences.remove(LegacyLastFmSubmissionUrlKey)
        }
    }
