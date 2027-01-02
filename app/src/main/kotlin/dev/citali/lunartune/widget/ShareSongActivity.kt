/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * © 2026 ΛLΞX JΛMΞS — github.com/AlexJamesHQ (fork modifications, GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */


package dev.citali.lunartune.widget

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import dev.citali.lunartune.models.MediaMetadata
import dev.citali.lunartune.ui.component.sharePlayerCard
import java.io.File

/**
 * Invisible screen opened by the widget, so the share sheet is launched from the foreground.
 * Two modes: a plain YouTube Music link, or the song share card image.
 */
class ShareSongActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent?.data
        if (savedInstanceState == null && uri != null) {
            if (uri.host == MODE_CARD) shareCard(uri) else shareLink(uri.lastPathSegment)
        }
        finish()
    }

    private fun shareLink(videoId: String?) {
        if (videoId == null) return
        val send =
            Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, "https://music.youtube.com/watch?v=$videoId")
        runCatching { startActivity(Intent.createChooser(send, null)) }
    }

    private fun shareCard(uri: Uri) {
        val videoId = uri.lastPathSegment ?: return
        val durationMs = uri.getQueryParameter("duration")?.toLongOrNull() ?: 0L
        val positionMs = uri.getQueryParameter("position")?.toLongOrNull() ?: 0L
        val metadata =
            MediaMetadata(
                id = videoId,
                title = uri.getQueryParameter("title").orEmpty(),
                artists = listOf(MediaMetadata.Artist(id = null, name = uri.getQueryParameter("artist").orEmpty())),
                duration = (durationMs / 1000L).toInt(),
            )
        // Application context: the card is built after this screen has already closed.
        sharePlayerCard(
            context = applicationContext,
            mediaMetadata = metadata,
            artworkUrl = uri.getQueryParameter("art"),
            position = positionMs,
            duration = durationMs,
        )
    }

    companion object {
        private const val MODE_CARD = "card"

        // The data URI makes each song and mode its own PendingIntent.
        fun intent(
            context: Context,
            videoId: String,
        ): Intent =
            Intent(context, ShareSongActivity::class.java)
                .setData(Uri.parse("applemusic://share/$videoId"))

        fun cardIntent(
            context: Context,
            videoId: String,
            title: String,
            artist: String,
            artPath: String?,
            durationMs: Long,
            positionMs: Long,
        ): Intent {
            val builder =
                Uri
                    .Builder()
                    .scheme("applemusic")
                    .authority(MODE_CARD)
                    .appendPath(videoId)
                    .appendQueryParameter("title", title)
                    .appendQueryParameter("artist", artist)
                    .appendQueryParameter("duration", durationMs.toString())
                    .appendQueryParameter("position", positionMs.toString())
            if (artPath != null) builder.appendQueryParameter("art", Uri.fromFile(File(artPath)).toString())
            return Intent(context, ShareSongActivity::class.java).setData(builder.build())
        }
    }
}
