/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * © 2026 ΛLΞX JΛMΞS — github.com/AlexJamesHQ (fork modifications, GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.widget

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.widget.RemoteViews
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import dev.citali.lunartune.R

private val GlassText = ColorProvider(Color.White)
private val GlassSubText = ColorProvider(Color.White.copy(alpha = 0.65f))
private val GlassChip = ColorProvider(Color.White.copy(alpha = 0.14f))
private val GlassTrack = ColorProvider(Color.White.copy(alpha = 0.28f))

class GlassNowPlayingWidget : GlanceAppWidget() {
    override val stateDefinition = PreferencesGlanceStateDefinition
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(
        context: Context,
        id: GlanceId,
    ) {
        provideContent {
            GlassNowPlayingContent(context)
        }
    }
}

@Composable
private fun GlassNowPlayingContent(context: Context) {
    val prefs = currentState<Preferences>()
    val state = prefs.toWidgetPlaybackState(context)
    val palette = rememberWidgetPalette(state.dominantColor)
    val size = LocalSize.current
    val artSize = (size.height - 28.dp).coerceIn(64.dp, 160.dp).coerceAtMost(size.width * 0.4f)

    Row(
        modifier =
            GlanceModifier
                .fillMaxSize()
                .background(ImageProvider(R.drawable.widget_glass_background))
                .cornerRadius(32.dp)
                .padding(14.dp)
                .clickable(openAppleMusicAction(context)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WidgetArtwork(
            artPath = state.artPath,
            context = context,
            contentDescription = context.getString(R.string.album_cover_desc),
            targetSize = artSize,
            cornerRadius = 18.dp,
            palette = palette,
            modifier = GlanceModifier.size(artSize),
        )

        Spacer(GlanceModifier.width(14.dp))

        Column(modifier = GlanceModifier.defaultWeight()) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = state.title,
                            style = TextStyle(color = GlassText, fontSize = 17.sp, fontWeight = FontWeight.Bold),
                            maxLines = 1,
                        )
                        if (prefs[MusicWidgetKeys.IS_EXPLICIT] == true) {
                            Spacer(GlanceModifier.width(4.dp))
                            Image(
                                provider = ImageProvider(R.drawable.explicit),
                                contentDescription = null,
                                colorFilter = ColorFilter.tint(GlassText),
                                modifier = GlanceModifier.size(16.dp),
                            )
                        }
                    }
                    Text(
                        text = state.artist,
                        style = TextStyle(color = GlassSubText, fontSize = 14.sp),
                        maxLines = 1,
                    )
                }
                Box(
                    modifier =
                        GlanceModifier
                            .size(40.dp)
                            .background(GlassChip)
                            .cornerRadius(20.dp)
                            .clickable(actionStartActivity(Intent(context, OutputSwitcherActivity::class.java))),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        provider =
                            ImageProvider(
                                if (prefs[MusicWidgetKeys.IS_BLUETOOTH] == true) {
                                    R.drawable.widget_headphones
                                } else {
                                    R.drawable.am_airplay_audio
                                },
                            ),
                        contentDescription = context.getString(R.string.widget_audio_output),
                        colorFilter = ColorFilter.tint(GlassText),
                        modifier = GlanceModifier.size(22.dp),
                    )
                }
            }

            if (state.isAvailable) {
                // Shrinks the buttons on narrow placements so all three stay visible.
                val buttonSize = ((size.width - artSize - 42.dp) / 3f).coerceIn(28.dp, 48.dp)
                Row(
                    modifier = GlanceModifier.fillMaxWidth().padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(GlanceModifier.defaultWeight(), contentAlignment = Alignment.Center) {
                        GlassButton(
                            R.drawable.widget_rewind,
                            context.getString(R.string.widget_previous),
                            skipPreviousAction(),
                            buttonSize,
                        )
                    }
                    Box(GlanceModifier.defaultWeight(), contentAlignment = Alignment.Center) {
                        GlassButton(
                            if (state.isPlaying) R.drawable.pause else R.drawable.play,
                            context.getString(if (state.isPlaying) R.string.widget_pause else R.string.play),
                            playPauseAction(),
                            buttonSize,
                        )
                    }
                    Box(GlanceModifier.defaultWeight(), contentAlignment = Alignment.Center) {
                        GlassButton(
                            R.drawable.fast_forward,
                            context.getString(R.string.next),
                            skipNextAction(),
                            buttonSize,
                        )
                    }
                }

                LinearProgressIndicator(
                    progress = state.playbackPosition,
                    color = GlassText,
                    backgroundColor = GlassTrack,
                    modifier = GlanceModifier.fillMaxWidth().height(6.dp).cornerRadius(3.dp),
                )

                val durationMs = prefs[MusicWidgetKeys.DURATION_MS] ?: 0L
                if (durationMs > 0L) {
                    AndroidRemoteViews(
                        remoteViews = timeRow(context, state, durationMs),
                        modifier = GlanceModifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassButton(
    @DrawableRes icon: Int,
    description: String,
    action: Action,
    buttonSize: Dp,
) {
    WidgetControlButton(
        modifier = GlanceModifier.size(buttonSize),
        action = action,
        icon = icon,
        contentDescription = description,
        backgroundColor = ColorProvider(Color.Transparent),
        contentColor = GlassText,
        cornerRadius = buttonSize / 2,
        iconSize = buttonSize * 0.75f,
    )
}

/** Chronometer ticks every second inside the launcher, so the app need not push updates. */
internal fun timeRow(
    context: Context,
    state: WidgetPlaybackState,
    durationMs: Long,
): RemoteViews {
    val position = (state.playbackPosition * durationMs).toLong()
    val remaining = durationMs - position
    val now = SystemClock.elapsedRealtime()

    return RemoteViews(context.packageName, R.layout.widget_glass_time_row).apply {
        setChronometer(R.id.widget_elapsed, now - position, null, state.isPlaying)
        setChronometerCountDown(R.id.widget_remaining, true)
        setChronometer(R.id.widget_remaining, now + remaining, "\u2212%s", state.isPlaying)
    }
}
