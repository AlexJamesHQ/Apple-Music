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
import android.widget.Toast

/** Invisible screen opened by the widget, so the share sheet is launched from the foreground. */
class ShareSongActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val videoId = intent?.data?.lastPathSegment
        if (savedInstanceState == null && videoId != null) {
            val send =
                Intent(Intent.ACTION_SEND)
                    .setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, "https://music.youtube.com/watch?v=$videoId")
            runCatching { startActivity(Intent.createChooser(send, null)) }
                .onFailure { error ->
                    Toast.makeText(this, "Share failed: ${error.javaClass.simpleName}", Toast.LENGTH_LONG).show()
                }
        }
        finish()
    }

    companion object {
        // The id travels in the data URI so each song gets its own PendingIntent.
        fun intent(
            context: Context,
            videoId: String,
        ): Intent =
            Intent(context, ShareSongActivity::class.java)
                .setData(Uri.parse("applemusic://share/$videoId"))
    }
}
