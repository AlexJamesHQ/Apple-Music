/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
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
import kotlin.math.abs
import kotlin.math.sin

/**
 * The Apple Music style card from the iOS lock screen, as an Android home-screen widget.
 *
 * Layout, left to right and top to bottom: rounded artwork, title over artist, a small live wave
 * with the current output device beside it, a thin progress bar with elapsed and remaining time,
 * and the transport row.
 *
 * What a widget cannot do, and does not pretend to here: the progress bar cannot be dragged
 * (Android gives a widget no seek surface - a tap opens the app), and there is no continuous
 * animation, so the wave is a series of frames the playback service writes while the song plays.
 */
class AppleMusicWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override val stateDefinition = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(
        context: Context,
        id: GlanceId,
    ) {
        provideContent {
            AppleMusicWidgetContent(context)
        }
    }
}

private val PureBlackCard = ColorProvider(Color(0xFF000000))
private val WhiteText = ColorProvider(Color(0xFFFFFFFF))
private val GreyText = ColorProvider(Color(0xFFB3B3B3))
private val SoftWhite = ColorProvider(Color(0x24FFFFFF))
private val TrackWhite = ColorProvider(Color(0x33FFFFFF))

/** Live wave frames: five bars, each a height in dp, separated by commas. */
private fun Preferences.waveLevels(): List<Int> {
    val raw = this[MusicWidgetKeys.WAVE_HEIGHTS].orEmpty()
    val parsed =
        raw.split(',')
            .mapNotNull { it.trim().toIntOrNull()?.coerceIn(3, 14) }
    return if (parsed.size == WAVE_BAR_COUNT) parsed else List(WAVE_BAR_COUNT) { 3 }
}

@Composable
private fun AppleMusicWidgetContent(context: Context) {
    val prefs = currentState<Preferences>()
    val state = prefs.toWidgetPlaybackState(context)
    val wave = remember(prefs) { prefs.waveLevels() }
    val outputDevice = prefs[MusicWidgetKeys.OUTPUT_DEVICE]
    val positionMs = prefs[MusicWidgetKeys.POSITION_MS] ?: 0L
    val durationMs = prefs[MusicWidgetKeys.DURATION_MS] ?: 0L
    // The card takes its tint from the song's own artwork, the way the other widgets do, but
    // it is held down near black so the layout stays the white-on-black iOS card.
    val palette = appleMusicPalette(state.dominantColor)

    val size = LocalSize.current
    val compact = size.height < 110.dp
    val artworkSize = if (compact) 44.dp else 56.dp

    Box(
        modifier =
            GlanceModifier
                .fillMaxSize()
                .background(palette.surface)
                .cornerRadius(28.dp)
                .padding(14.dp)
                .clickable(openAppleMusicAction(context)),
    ) {
        Column(modifier = GlanceModifier.fillMaxSize()) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.Vertical.CenterVertically,
            ) {
                WidgetArtwork(
                    artPath = state.artPath,
                    context = context,
                    contentDescription = context.getString(R.string.album_cover_desc),
                    targetSize = artworkSize,
                    cornerRadius = 12.dp,
                    palette = palette,
                    modifier = GlanceModifier.size(artworkSize),
                )

                Spacer(GlanceModifier.width(12.dp))

                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(
                        text = state.title,
                        style =
                            TextStyle(
                                color = palette.onSurface,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        maxLines = 1,
                    )
                    Spacer(GlanceModifier.height(2.dp))
                    Text(
                        text = state.artist,
                        style = TextStyle(color = palette.onSurfaceVariant, fontSize = 13.sp),
                        maxLines = 1,
                    )
                }

                if (!compact || state.isAvailable) {
                    Spacer(GlanceModifier.width(8.dp))
                    WaveBars(levels = wave, isPlaying = state.isPlaying, palette = palette)
                }

                if (!outputDevice.isNullOrBlank()) {
                    Spacer(GlanceModifier.width(8.dp))
                    Image(
                        provider = ImageProvider(widgetOutputDeviceIcon(outputDevice)),
                        contentDescription = widgetOutputDeviceLabel(context, outputDevice),
                        colorFilter = androidx.glance.ColorFilter.tint(palette.onSurfaceVariant),
                        modifier = GlanceModifier.size(16.dp),
                    )
                }
            }

            if (!compact) {
                Spacer(GlanceModifier.height(10.dp))
                LinearProgressIndicator(
                    progress = state.playbackPosition,
                    color = palette.progress,
                    backgroundColor = palette.progressTrack,
                    modifier =
                        GlanceModifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .cornerRadius(2.dp),
                )
                Spacer(GlanceModifier.height(4.dp))
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.Horizontal.Start,
                    verticalAlignment = Alignment.Vertical.CenterVertically,
                ) {
                    Text(
                        text = widgetTimeLabel(positionMs),
                        style = TextStyle(color = palette.onSurfaceVariant, fontSize = 11.sp),
                        modifier = GlanceModifier.defaultWeight(),
                    )
                    Text(
                        text = widgetRemainingTimeLabel(positionMs, durationMs),
                        style = TextStyle(color = palette.onSurfaceVariant, fontSize = 11.sp),
                    )
                }
                Spacer(GlanceModifier.height(8.dp))
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.Horizontal.CenterHorizontally,
                    verticalAlignment = Alignment.Vertical.CenterVertically,
                ) {
                    WidgetControlButton(
                        modifier = GlanceModifier.size(40.dp),
                        action = skipPreviousAction(),
                        icon = R.drawable.skip_previous,
                        contentDescription = context.getString(R.string.widget_previous),
                        backgroundColor = palette.primaryContainer,
                        contentColor = palette.onSurface,
                        cornerRadius = 20.dp,
                        iconSize = 22.dp,
                    )
                    Spacer(GlanceModifier.width(28.dp))
                    WidgetControlButton(
                        modifier = GlanceModifier.size(44.dp),
                        action = playPauseAction(),
                        icon = if (state.isPlaying) R.drawable.pause else R.drawable.play,
                        contentDescription =
                            context.getString(
                                if (state.isPlaying) R.string.widget_pause else R.string.play,
                            ),
                        backgroundColor = palette.primaryContainer,
                        contentColor = palette.onSurface,
                        cornerRadius = 22.dp,
                        iconSize = 26.dp,
                    )
                    Spacer(GlanceModifier.width(28.dp))
                    WidgetControlButton(
                        modifier = GlanceModifier.size(40.dp),
                        action = skipNextAction(),
                        icon = R.drawable.skip_next,
                        contentDescription = context.getString(R.string.next),
                        backgroundColor = palette.primaryContainer,
                        contentColor = palette.onSurface,
                        cornerRadius = 20.dp,
                        iconSize = 22.dp,
                    )
                }
            }
        }
    }
}

@Composable
private fun WaveBars(
    levels: List<Int>,
    isPlaying: Boolean,
    palette: WidgetPalette,
) {
    Row(
        modifier = GlanceModifier.height(16.dp),
        verticalAlignment = Alignment.Vertical.Bottom,
    ) {
        levels.forEachIndexed { index, level ->
            if (index > 0) Spacer(GlanceModifier.width(2.dp))
            Box(
                modifier =
                    GlanceModifier
                        .width(3.dp)
                        .height((if (isPlaying) level else 4).dp)
                        .cornerRadius(2.dp)
                        .background(if (isPlaying) palette.progress else palette.progressTrack),
            ) {
                // A bar is a coloured box and nothing else: Glance still wants the block.
            }
        }
    }
}

/**
 * A frame of the wave for a given moment of playback.
 *
 * A widget cannot run an animation, so the service writes a new frame a few times a second while
 * a song plays. The heights follow the playback clock, which keeps the bars moving in time with
 * the song and identical for every widget on the screen; they are not a measurement of the audio
 * itself - that needs the Visualizer API, which is gated behind the microphone permission.
 */
internal fun widgetWaveFrame(
    positionMs: Long,
    isPlaying: Boolean,
): String {
    if (!isPlaying) return List(WAVE_BAR_COUNT) { 4 }.joinToString(",")
    val seconds = positionMs / 1_000.0
    return List(WAVE_BAR_COUNT) { index ->
        val phase = seconds * 2.4 + index * 0.9
        val slow = sin(phase) * 0.6
        val fast = sin(phase * 2.1 + index) * 0.4
        val height = 4 + (abs(slow + fast) * 9).toInt()
        height.coerceIn(3, 14)
    }.joinToString(",")
}

internal fun widgetOutputDeviceIcon(device: String): Int =
    when (device) {
        OUTPUT_DEVICE_BLUETOOTH -> R.drawable.ic_widget_bluetooth
        OUTPUT_DEVICE_HEADPHONES -> R.drawable.ic_widget_headphones
        else -> R.drawable.ic_widget_speaker
    }

private fun widgetOutputDeviceLabel(
    context: Context,
    device: String,
): String =
    when (device) {
        OUTPUT_DEVICE_BLUETOOTH -> context.getString(R.string.widget_output_bluetooth)
        OUTPUT_DEVICE_HEADPHONES -> context.getString(R.string.widget_output_headphones)
        else -> context.getString(R.string.widget_output_speaker)
    }

internal fun widgetTimeLabel(milliseconds: Long): String {
    val totalSeconds = (milliseconds.coerceAtLeast(0L) / 1_000L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%d:%02d".format(minutes, seconds)
}

internal fun widgetRemainingTimeLabel(
    positionMs: Long,
    durationMs: Long,
): String {
    if (durationMs <= 0L) return "-0:00"
    val remaining = (durationMs - positionMs).coerceAtLeast(0L)
    return "-" + widgetTimeLabel(remaining)
}

/**
 * The card's colours, driven by the song.
 *
 * The tint is taken from the artwork's dominant colour - the same colour the other widgets
 * already follow - but it is mixed most of the way into black, so the card keeps the dark iOS
 * look and the white text keeps its contrast. A song with no colour (nothing playing, or art not
 * fetched yet) leaves the card plain black rather than guessing one.
 */
@Composable
private fun appleMusicPalette(dominantColor: Int?): WidgetPalette {
    if (dominantColor == null) return plainBlackPalette()
    return remember(dominantColor) {
        val card = iosCardSurface(Color(dominantColor))
        WidgetPalette(
            surface = ColorProvider(card),
            onSurface = WhiteText,
            onSurfaceVariant = GreyText,
            primaryContainer = SoftWhite,
            onPrimaryContainer = WhiteText,
            secondaryContainer = SoftWhite,
            onSecondaryContainer = WhiteText,
            progress = WhiteText,
            progressTrack = TrackWhite,
            artworkFallback = SoftWhite,
        )
    }
}

/** The artwork colour, darkened until the card is comfortably dark behind white text. */
private fun iosCardSurface(dominant: Color): Color {
    var card = dominant.blendWith(Color.Black, 0.62f)
    var steps = 0
    while (card.luminance() > IOS_CARD_MAX_LUMINANCE && steps < 8) {
        card = card.blendWith(Color.Black, 0.2f)
        steps += 1
    }
    return card
}

private fun Color.luminance(): Float = red * 0.299f + green * 0.587f + blue * 0.114f

private fun plainBlackPalette(): WidgetPalette =
    WidgetPalette(
        surface = PureBlackCard,
        onSurface = WhiteText,
        onSurfaceVariant = GreyText,
        primaryContainer = SoftWhite,
        onPrimaryContainer = WhiteText,
        secondaryContainer = SoftWhite,
        onSecondaryContainer = WhiteText,
        progress = WhiteText,
        progressTrack = TrackWhite,
        artworkFallback = ColorProvider(Color(0xFF1C1C1E)),
    )

/** Above this the tint reads as a bright card instead of a dark one. */
private const val IOS_CARD_MAX_LUMINANCE = 0.30f

internal const val OUTPUT_DEVICE_BLUETOOTH = "bluetooth"
internal const val OUTPUT_DEVICE_HEADPHONES = "headphones"
internal const val OUTPUT_DEVICE_SPEAKER = "speaker"
internal const val WAVE_BAR_COUNT = 5
