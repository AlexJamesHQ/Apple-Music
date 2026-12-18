/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)

package dev.citali.lunartune.ui.utils

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.text.format.Formatter
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.withTimeoutOrNull
import dev.citali.lunartune.LocalDatabase
import dev.citali.lunartune.LocalPlayerConnection
import dev.citali.lunartune.R
import moe.rukamori.archivetune.innertube.YouTube
import moe.rukamori.archivetune.innertube.models.YouTubeClient
import moe.rukamori.archivetune.innertube.models.MediaInfo
import dev.citali.lunartune.ui.component.LocalBottomSheetPageState

private enum class MediaInfoTab(
    @StringRes val labelRes: Int,
) {
    Information(R.string.information),
    Details(R.string.details),
    Numbers(R.string.numbers),
}

private data class MediaInfoQuickFact(
    @DrawableRes val iconRes: Int,
    val text: String,
)

private data class MediaInfoDetail(
    val label: String,
    val value: String,
    val multiline: Boolean = false,
)

private data class MediaInfoMetric(
    @StringRes val labelRes: Int,
    val value: String,
)

@Composable
fun ShowMediaInfo(videoId: String) {
    if (videoId.isBlank()) return

    val context = LocalContext.current
    val database = LocalDatabase.current
    val bottomSheetPageState = LocalBottomSheetPageState.current
    val playerConnection = LocalPlayerConnection.current
    val song by database.song(videoId).collectAsState(initial = null)
    val currentFormat by database.format(videoId).collectAsState(initial = null)
    var infoLoad by remember(videoId) { mutableStateOf<MediaInfoLoad>(MediaInfoLoad.Loading) }
    var retryCount by remember(videoId) { mutableStateOf(0) }
    var selectedTab by rememberSaveable(videoId) { mutableStateOf(MediaInfoTab.Information) }

    val unknownText = stringResource(R.string.unknown)
    val pleaseWaitText = stringResource(R.string.please_wait)
    val retryText = stringResource(R.string.retry)
    val unavailableText = stringResource(R.string.media_info_unavailable)
    val noFormatText = stringResource(R.string.media_info_no_format)
    val localNoteText = stringResource(R.string.media_info_local_note)
    val noDescriptionText = stringResource(R.string.media_info_no_description)
    val copyText = stringResource(R.string.copy)
    val shareText = stringResource(R.string.share)
    val closeText = stringResource(R.string.close)
    val songTitleLabel = stringResource(R.string.song_title)
    val songArtistsLabel = stringResource(R.string.song_artists)
    val mediaIdLabel = stringResource(R.string.media_id)
    val mimeTypeLabel = stringResource(R.string.mime_type)
    val codecsLabel = stringResource(R.string.codecs)
    val bitrateLabel = stringResource(R.string.bitrate)
    val sampleRateLabel = stringResource(R.string.sample_rate)
    val loudnessLabel = stringResource(R.string.loudness)
    val volumeLabel = stringResource(R.string.volume)
    val fileSizeLabel = stringResource(R.string.file_size)
    val descriptionLabel = stringResource(R.string.description)
    val detailsLabel = stringResource(R.string.details)
    val numbersLabel = stringResource(R.string.numbers)
    val informationLabel = stringResource(R.string.information)

    val mediaUrl = remember(videoId) { "https://music.youtube.com/watch?v=$videoId" }

    // The request used to be fire-and-forget: if it failed or hung, every tab that
    // depends on it kept its spinner forever. Bound it, and keep the outcome so the
    // sheet can say something useful instead of waiting for a reply that never comes.
    LaunchedEffect(videoId, retryCount) {
        infoLoad = MediaInfoLoad.Loading
        infoLoad = fetchMediaInfo(videoId)?.let { MediaInfoLoad.Ready(it) } ?: MediaInfoLoad.Failed
    }

    val info = (infoLoad as? MediaInfoLoad.Ready)?.value
    val isLoading = infoLoad is MediaInfoLoad.Loading
    val hasFailed = infoLoad is MediaInfoLoad.Failed

    // When the look-up does not answer we still have the row from the library: show it
    // rather than an empty card, so the sheet always says something true about the song.
    val localDescription =
        remember(song) {
            song?.let { entity ->
                buildList {
                    add(entity.title)
                    entity.artists
                        .takeIf { it.isNotEmpty() }
                        ?.joinToString { it.name }
                        ?.takeIf { it.isNotBlank() }
                        ?.let(::add)
                    entity.song.albumName
                        ?.takeIf { it.isNotBlank() }
                        ?.let(::add)
                    entity.song.duration
                        .takeIf { it > 0 }
                        ?.let { add(formatDurationLabel(it)) }
                    entity.song.year
                        ?.takeIf { it > 0 }
                        ?.let { add(it.toString()) }
                }.joinToString(" · ")
                    .takeIf { it.isNotBlank() }
            }
        }

    val localArtistNames =
        remember(song) {
            song?.artists
                ?.map { it.name }
                ?.filter { it.isNotBlank() }
                ?.takeIf { it.isNotEmpty() }
                ?.joinToString { it }
        }

    val heroTitle = song?.title?.takeIf { it.isNotBlank() } ?: info?.title ?: videoId
    val heroSubtitle = localArtistNames ?: info?.author ?: unknownText
    val artworkModel = song?.thumbnailUrl ?: info?.authorThumbnail
    val playbackVolume = playerConnection?.let { "${(it.player.volume * 100).toInt()}%" }

    val overviewDetails =
        buildList {
            add(
                MediaInfoDetail(
                    label = songTitleLabel,
                    value = song?.title?.takeIf { it.isNotBlank() } ?: info?.title ?: unknownText,
                ),
            )
            add(
                MediaInfoDetail(
                    label = songArtistsLabel,
                    value = localArtistNames ?: info?.author ?: unknownText,
                ),
            )
            add(MediaInfoDetail(label = mediaIdLabel, value = videoId))
        }

    val technicalDetails =
        buildList {
            currentFormat
                ?.itag
                ?.takeIf { it > 0 }
                ?.toString()
                ?.let { add(MediaInfoDetail(label = "Itag", value = it)) }
            currentFormat
                ?.mimeType
                ?.takeIf { it.isNotBlank() }
                ?.let { add(MediaInfoDetail(label = mimeTypeLabel, value = it)) }
            currentFormat
                ?.codecs
                ?.takeIf { it.isNotBlank() }
                ?.let { add(MediaInfoDetail(label = codecsLabel, value = it)) }
            currentFormat
                ?.bitrate
                ?.takeIf { it > 0 }
                ?.let { add(MediaInfoDetail(label = bitrateLabel, value = "${it / 1000} Kbps")) }
            currentFormat
                ?.sampleRate
                ?.takeIf { it > 0 }
                ?.let { add(MediaInfoDetail(label = sampleRateLabel, value = "$it Hz")) }
            currentFormat?.loudnessDb?.let { add(MediaInfoDetail(label = loudnessLabel, value = "$it dB")) }
            playbackVolume?.let { add(MediaInfoDetail(label = volumeLabel, value = it)) }
            currentFormat
                ?.contentLength
                ?.takeIf { it > 0 }
                ?.let {
                    add(
                        MediaInfoDetail(
                            label = fileSizeLabel,
                            value = Formatter.formatShortFileSize(context, it),
                        ),
                    )
                }
        }

    val quickFacts =
        buildList {
            currentFormat
                ?.mimeType
                ?.substringBefore(';')
                ?.takeIf { it.isNotBlank() }
                ?.let { add(MediaInfoQuickFact(iconRes = R.drawable.graphic_eq, text = it)) }
            currentFormat
                ?.bitrate
                ?.takeIf { it > 0 }
                ?.let { add(MediaInfoQuickFact(iconRes = R.drawable.waves, text = "${it / 1000} Kbps")) }
            currentFormat
                ?.contentLength
                ?.takeIf { it > 0 }
                ?.let {
                    add(
                        MediaInfoQuickFact(
                            iconRes = R.drawable.storage,
                            text = Formatter.formatShortFileSize(context, it),
                        ),
                    )
                }
            info
                ?.subscribers
                ?.takeIf { it.isNotBlank() }
                ?.let { add(MediaInfoQuickFact(iconRes = R.drawable.person, text = it)) }
        }

    // Show the numbers that arrived instead of a wall of Unknown rows: the player route has the
    // view count but not the rating, and the rating route has the rating but may not answer.
    val metrics =
        buildList {
            info?.subscribers?.takeIf { it.isNotBlank() }?.let {
                add(MediaInfoMetric(R.string.subscribers, it))
            }
            info?.viewCount?.let { add(MediaInfoMetric(R.string.views, numberFormatter(it))) }
            info?.like?.let { add(MediaInfoMetric(R.string.likes, numberFormatter(it))) }
            info?.dislike?.let { add(MediaInfoMetric(R.string.dislikes, numberFormatter(it))) }
        }

    LazyColumn(
        state = rememberLazyListState(),
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(contentType = "Hero") {
            MediaInfoHeroCard(
                title = heroTitle,
                subtitle = heroSubtitle,
                artworkModel = artworkModel,
                sectionLabel = informationLabel,
                isLoading = isLoading,
                loadingText = pleaseWaitText,
                closeText = closeText,
                onClose = bottomSheetPageState::dismiss,
            )
        }

        item(contentType = "Actions") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                FilledTonalButton(
                    onClick = { copyToClipboard(context, videoId) },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.copy),
                        contentDescription = null,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(text = copyText)
                }

                OutlinedButton(
                    onClick = { shareMediaLink(context, mediaUrl) },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.share),
                        contentDescription = null,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(text = shareText)
                }
            }
        }

        if (quickFacts.isNotEmpty()) {
            item(contentType = "QuickFacts") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    quickFacts.forEach { fact ->
                        AssistChip(
                            onClick = { copyToClipboard(context, fact.text) },
                            label = {
                                Text(
                                    text = fact.text,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    painter = painterResource(fact.iconRes),
                                    contentDescription = null,
                                )
                            },
                            colors =
                                AssistChipDefaults.assistChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    labelColor = MaterialTheme.colorScheme.onSurface,
                                ),
                        )
                    }
                }
            }
        }

        item(contentType = "Tabs") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                modifier = Modifier.fillMaxWidth(),
            ) {
                MediaInfoTab.entries.forEachIndexed { index, tab ->
                    val checked = selectedTab == tab
                    ToggleButton(
                        checked = checked,
                        onCheckedChange = {
                            if (!checked) {
                                selectedTab = tab
                            }
                        },
                        modifier =
                            Modifier
                                .weight(1f)
                                .height(52.dp),
                        shapes =
                            when (index) {
                                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                MediaInfoTab.entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                            },
                        colors =
                            ToggleButtonDefaults.toggleButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                    ) {
                        Text(
                            text = stringResource(tab.labelRes),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        item(contentType = "SelectedContent") {
            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "mediaInfoTab",
            ) { tab ->
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .animateContentSize(),
                ) {
                    when (tab) {
                        MediaInfoTab.Information -> {
                            MediaInfoDetailCard(
                                items = overviewDetails,
                                copyContentDescription = copyText,
                                onCopy = { copyToClipboard(context, it) },
                            )

                            if (isLoading) {
                                MediaInfoPendingCard(
                                    title = descriptionLabel,
                                    message = pleaseWaitText,
                                )
                            } else if (hasFailed) {
                                MediaInfoMessageCard(
                                    title = descriptionLabel,
                                    message =
                                        listOfNotNull(localDescription, localNoteText)
                                            .joinToString("\n\n"),
                                    actionLabel = retryText,
                                    onAction = { retryCount++ },
                                )
                            } else {
                                val realDescription = info?.description?.takeIf { it.isNotBlank() }
                                MediaInfoNarrativeCard(
                                    title = descriptionLabel,
                                    body =
                                        realDescription
                                            ?: listOfNotNull(localDescription, noDescriptionText)
                                                .joinToString("\n\n"),
                                    copyText = copyText,
                                    onCopy = {
                                        (realDescription ?: localDescription)?.let {
                                            copyToClipboard(context, it)
                                        }
                                    },
                                )
                            }
                        }

                        MediaInfoTab.Details -> {
                            if (technicalDetails.isEmpty()) {
                                if (isLoading) {
                                    MediaInfoPendingCard(
                                        title = detailsLabel,
                                        message = pleaseWaitText,
                                    )
                                } else {
                                    MediaInfoMessageCard(
                                        title = detailsLabel,
                                        message = noFormatText,
                                    )
                                }
                            } else {
                                MediaInfoDetailCard(
                                    items = technicalDetails,
                                    copyContentDescription = copyText,
                                    onCopy = { copyToClipboard(context, it) },
                                )
                            }
                        }

                        MediaInfoTab.Numbers -> {
                            if (metrics.isEmpty()) {
                                if (isLoading) {
                                    MediaInfoPendingCard(
                                        title = numbersLabel,
                                        message = pleaseWaitText,
                                    )
                                } else {
                                    MediaInfoMessageCard(
                                        title = numbersLabel,
                                        message = unavailableText,
                                        actionLabel = retryText,
                                        onAction = { retryCount++ },
                                    )
                                }
                            } else {
                                MediaInfoMetricsGrid(metrics = metrics)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaInfoHeroCard(
    title: String,
    subtitle: String,
    artworkModel: String?,
    sectionLabel: String,
    isLoading: Boolean,
    loadingText: String,
    closeText: String,
    onClose: () -> Unit,
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        colors =
            CardDefaults.elevatedCardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
        ) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.size(88.dp),
            ) {
                if (artworkModel != null) {
                    AsyncImage(
                        model = artworkModel,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .clip(MaterialTheme.shapes.large),
                    )
                } else {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            modifier = Modifier.size(44.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(R.drawable.music_note),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                            }
                        }
                    }
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = sectionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                if (isLoading) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CircularWavyProgressIndicator(
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = loadingText,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            IconButton(onClick = onClose) {
                Icon(
                    painter = painterResource(R.drawable.close),
                    contentDescription = closeText,
                )
            }
        }
    }
}

@Composable
private fun MediaInfoDetailCard(
    items: List<MediaInfoDetail>,
    copyContentDescription: String,
    onCopy: (String) -> Unit,
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        colors =
            CardDefaults.elevatedCardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            items.forEachIndexed { index, item ->
                ListItem(
                    overlineContent = {
                        Text(text = item.label)
                    },
                    headlineContent = {
                        if (item.multiline) {
                            Text(text = item.value)
                        } else {
                            Text(
                                text = item.value,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    trailingContent = {
                        Icon(
                            painter = painterResource(R.drawable.copy),
                            contentDescription = copyContentDescription,
                        )
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable { onCopy(item.value) },
                )

                if (index != items.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun MediaInfoNarrativeCard(
    title: String,
    body: String,
    copyText: String,
    onCopy: () -> Unit,
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        colors =
            CardDefaults.elevatedCardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                OutlinedButton(onClick = onCopy) {
                    Icon(
                        painter = painterResource(R.drawable.copy),
                        contentDescription = null,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(text = copyText)
                }
            }

            Text(
                text = body,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MediaInfoMetricsGrid(metrics: List<MediaInfoMetric>) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        metrics.chunked(2).forEach { rowMetrics ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                rowMetrics.forEach { metric ->
                    ElevatedCard(
                        modifier = Modifier.weight(1f),
                        colors =
                            CardDefaults.elevatedCardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            ),
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                        ) {
                            Text(
                                text = stringResource(metric.labelRes),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = metric.value,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                if (rowMetrics.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/**
 * Two independent routes to the same answers.
 *
 * The watch-page look-up is the only one that carries the description and the rating, but it
 * sends two requests behind a single Result: when the rating service is unreachable from the
 * device, the whole call fails even though the page itself answered. The player reply is what
 * playback already needs, so it answers on networks where the first route does not, and it
 * still carries the title, the channel and the view count. Ask for both and keep every field
 * either one managed to return.
 */
private suspend fun fetchMediaInfo(videoId: String): MediaInfo? {
    val fromWatchPage =
        withTimeoutOrNull(MEDIA_INFO_TIMEOUT_MS) {
            YouTube.getMediaInfo(videoId).getOrNull()
        }
    if (fromWatchPage?.description?.isNotBlank() == true) return fromWatchPage

    val fromPlayer =
        withTimeoutOrNull(MEDIA_INFO_TIMEOUT_MS) {
            YouTube.player(videoId = videoId, client = YouTubeClient.WEB_REMIX).getOrNull()?.videoDetails
        }

    if (fromWatchPage == null && fromPlayer == null) return null

    return MediaInfo(
        videoId = videoId,
        title = fromWatchPage?.title ?: fromPlayer?.title,
        author = fromWatchPage?.author ?: fromPlayer?.author,
        authorId = fromWatchPage?.authorId ?: fromPlayer?.channelId,
        authorThumbnail = fromWatchPage?.authorThumbnail,
        description = fromWatchPage?.description,
        uploadDate = fromWatchPage?.uploadDate,
        subscribers = fromWatchPage?.subscribers,
        viewCount = fromWatchPage?.viewCount ?: fromPlayer?.viewCount?.toIntOrNull(),
        like = fromWatchPage?.like,
        dislike = fromWatchPage?.dislike,
    )
}

private fun formatDurationLabel(seconds: Int): String {
    val minutes = seconds / 60
    val remainder = seconds % 60
    return "%d:%02d".format(minutes, remainder)
}

private sealed interface MediaInfoLoad {
    data object Loading : MediaInfoLoad

    data class Ready(val value: MediaInfo) : MediaInfoLoad

    data object Failed : MediaInfoLoad
}

/** 12 seconds: long enough for a slow link, short enough that nothing spins forever. */
private const val MEDIA_INFO_TIMEOUT_MS = 12_000L

@Composable
private fun MediaInfoMessageCard(
    title: String,
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        colors =
            CardDefaults.elevatedCardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (actionLabel != null && onAction != null) {
                FilledTonalButton(onClick = onAction) {
                    Text(text = actionLabel)
                }
            }
        }
    }
}

@Composable
private fun MediaInfoPendingCard(
    title: String,
    message: String,
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        colors =
            CardDefaults.elevatedCardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
        ) {
            LoadingIndicator(modifier = Modifier.size(40.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun copyToClipboard(
    context: Context,
    value: String,
) {
    val clipboardManager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboardManager.setPrimaryClip(ClipData.newPlainText("text", value))
    Toast.makeText(context, R.string.copied, Toast.LENGTH_SHORT).show()
}

private fun shareMediaLink(
    context: Context,
    mediaUrl: String,
) {
    val shareIntent =
        Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, mediaUrl)
        }
    context.startActivity(Intent.createChooser(shareIntent, null))
}
