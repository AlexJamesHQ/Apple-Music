/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * © 2026 ΛLΞX JΛMΞS — github.com/AlexJamesHQ (fork modifications, GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.widget

import android.content.Context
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
import androidx.glance.appwidget.action.actionRunCallback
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

private val OverlayText = ColorProvider(Color.White)
private val OverlaySubText = ColorProvider(Color.White.copy(alpha = 0.7f))
private val OverlayChip = ColorProvider(Color.Black.copy(alpha = 0.34f))
private val OverlayTrack = ColorProvider(Color.White.copy(alpha = 0.3f))

class ArtworkPlayerWidget : GlanceAppWidget() {
    override val stateDefinition = PreferencesGlanceStateDefinition
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(
        context: Context,
        id: GlanceId,
    ) {
        provideContent {
            ArtworkPlayerContent(context)
        }
    }
}

@Composable
private fun ArtworkPlayerContent(context: Context) {
    val prefs = currentState<Preferences>()
    val state = prefs.toWidgetPlaybackState(context)
    val palette = rememberWidgetPalette(state.dominantColor)
    val durationMs = prefs[MusicWidgetKeys.DURATION_MS] ?: 0L
    val shareId = prefs[MusicWidgetKeys.SHARE_ID]
    val isLiked = prefs[MusicWidgetKeys.IS_LIKED] == true

    // Small placements keep only the artwork, share, like and playback buttons.
    val size = LocalSize.current
    val isSmall = size.width < 220.dp || size.height < 200.dp
    val showAvatar = size.width >= 270.dp
    val buttonSize = if (isSmall) ((size.width - 16.dp) / 3f).coerceIn(30.dp, 40.dp) else 44.dp

    Box(
        modifier =
            GlanceModifier
                .fillMaxSize()
                .background(palette.surface)
                .cornerRadius(32.dp)
                .clickable(openAppleMusicAction(context)),
    ) {
        WidgetArtwork(
            artPath = state.artPath,
            context = context,
            contentDescription = context.getString(R.string.album_cover_desc),
            targetSize = 300.dp,
            cornerRadius = 32.dp,
            palette = palette,
            modifier = GlanceModifier.fillMaxSize(),
            fallbackIconSize = 72.dp,
        )
        // Darkens the top and bottom so white text stays readable on bright covers.
        Box(
            GlanceModifier
                .fillMaxSize()
                .background(ImageProvider(R.drawable.widget_artwork_scrim))
                .cornerRadius(32.dp),
        ) {}

        Column(modifier = GlanceModifier.fillMaxSize().padding(if (isSmall) 8.dp else 12.dp)) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isSmall) {
                    Spacer(GlanceModifier.defaultWeight())
                } else {
                    Row(
                        modifier =
                            GlanceModifier
                                .defaultWeight()
                                .height(46.dp)
                                .background(OverlayChip)
                                .cornerRadius(23.dp)
                                .padding(horizontal = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (showAvatar) {
                            WidgetArtwork(
                                artPath = state.artPath,
                                context = context,
                                contentDescription = context.getString(R.string.album_cover_desc),
                                targetSize = 36.dp,
                                cornerRadius = 18.dp,
                                palette = palette,
                                modifier = GlanceModifier.size(36.dp),
                            )
                            Spacer(GlanceModifier.width(8.dp))
                        }
                        Column(modifier = GlanceModifier.defaultWeight()) {
                            Text(
                                text = state.title,
                                style = TextStyle(color = OverlayText, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                maxLines = 1,
                            )
                            Text(
                                text = state.artist,
                                style = TextStyle(color = OverlaySubText, fontSize = 12.sp),
                                maxLines = 1,
                            )
                        }
                    }
                }

                if (state.isAvailable) {
                    // Local files have no public link, so there is nothing to share.
                    if (shareId != null) {
                        Spacer(GlanceModifier.width(8.dp))
                        OverlayButton(
                            R.drawable.widget_share_ios,
                            context.getString(R.string.share),
                            actionStartActivity(ShareSongActivity.intent(context, shareId)),
                            buttonSize,
                        )
                    }
                    Spacer(GlanceModifier.width(8.dp))
                    OverlayButton(
                        if (isLiked) R.drawable.favorite else R.drawable.favorite_border,
                        context.getString(R.string.widget_like),
                        actionRunCallback<ToggleLikeAction>(),
                        buttonSize,
                    )
                }
            }

            Spacer(GlanceModifier.defaultWeight())

            if (state.isAvailable) {
                if (!isSmall && durationMs > 0L) {
                    AndroidRemoteViews(
                        remoteViews = timeRow(context, state, durationMs),
                        modifier = GlanceModifier.fillMaxWidth(),
                    )
                }
                if (!isSmall) {
                    Spacer(GlanceModifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = state.playbackPosition,
                        color = OverlayText,
                        backgroundColor = OverlayTrack,
                        modifier = GlanceModifier.fillMaxWidth().height(4.dp).cornerRadius(2.dp),
                    )
                    Spacer(GlanceModifier.height(10.dp))
                }
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    OverlayButton(
                        R.drawable.skip_previous,
                        context.getString(R.string.widget_previous),
                        skipPreviousAction(),
                        buttonSize,
                    )
                    Spacer(GlanceModifier.width(if (isSmall) 2.dp else 16.dp))
                    OverlayButton(
                        if (state.isPlaying) R.drawable.pause else R.drawable.play,
                        context.getString(if (state.isPlaying) R.string.widget_pause else R.string.play),
                        playPauseAction(),
                        buttonSize,
                    )
                    Spacer(GlanceModifier.width(if (isSmall) 2.dp else 16.dp))
                    OverlayButton(R.drawable.skip_next, context.getString(R.string.next), skipNextAction(), buttonSize)
                }
            }
        }
    }
}

@Composable
private fun OverlayButton(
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
        backgroundColor = OverlayChip,
        contentColor = OverlayText,
        cornerRadius = buttonSize / 2,
        iconSize = buttonSize * 0.55f,
    )
}
