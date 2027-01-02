/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * © 2026 ΛLΞX JΛMΞS — github.com/AlexJamesHQ (fork modifications, GPL-3.0)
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
    val IS_EXPLICIT = booleanPreferencesKey("widget_is_explicit")
    val IS_LIKED = booleanPreferencesKey("widget_is_liked")
    val IS_BLUETOOTH = booleanPreferencesKey("widget_is_bluetooth")
    // True when nothing is playing but the last played track is still shown.
    val IS_IDLE = booleanPreferencesKey("widget_is_idle")
    val SHARE_ID = stringPreferencesKey("widget_share_id")
    val DURATION_MS = longPreferencesKey("widget_duration_ms")
    val LISTENING_TIME = stringPreferencesKey("widget_listening_time")
    val TOTAL_PLAYS = stringPreferencesKey("widget_total_plays")
    val RECENT_SONGS = stringPreferencesKey("widget_recent_songs")
    val GENRES = stringPreferencesKey("widget_genres")
    val RECOMMENDATIONS = stringPreferencesKey("widget_recommendations")
    val TOP_SONG_SUMMARY = stringPreferencesKey("widget_top_song_summary")
}
