/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.widget

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

object MusicWidgetKeys {
    val TRACK_TITLE = stringPreferencesKey("widget_track_title")
    val TRACK_ARTIST = stringPreferencesKey("widget_track_artist")
    val ART_PATH = stringPreferencesKey("widget_art_path")
    val IS_PLAYING = booleanPreferencesKey("widget_is_playing")
    val IS_AVAILABLE = booleanPreferencesKey("widget_is_available")
    val DOMINANT_COLOR = intPreferencesKey("widget_dominant_color")
    val PLAYBACK_POSITION = floatPreferencesKey("widget_position")
    val POSITION_MS = longPreferencesKey("widget_position_ms")
    val DURATION_MS = longPreferencesKey("widget_duration_ms")

    /** Five comma separated bar heights for the Apple Music widget's live wave. */
    val WAVE_HEIGHTS = stringPreferencesKey("widget_wave_heights")

    /** bluetooth / headphones / speaker, from the audio route the phone is playing through. */
    val OUTPUT_DEVICE = stringPreferencesKey("widget_output_device")
    val LISTENING_TIME = stringPreferencesKey("widget_listening_time")
    val TOTAL_PLAYS = stringPreferencesKey("widget_total_plays")
    val RECENT_SONGS = stringPreferencesKey("widget_recent_songs")
    val GENRES = stringPreferencesKey("widget_genres")
    val RECOMMENDATIONS = stringPreferencesKey("widget_recommendations")
    val TOP_SONG_SUMMARY = stringPreferencesKey("widget_top_song_summary")
}
