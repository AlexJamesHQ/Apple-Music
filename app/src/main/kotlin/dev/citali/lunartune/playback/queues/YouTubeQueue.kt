/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * © 2026 ΛLΞX JΛMΞS — github.com/AlexJamesHQ (fork modifications, GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.playback.queues

import android.util.Log
import androidx.media3.common.MediaItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.withContext
import timber.log.Timber
import dev.citali.lunartune.extensions.toMediaItem
import dev.citali.lunartune.utils.GlobalLog
import dev.citali.lunartune.utils.neverRecommendIds
import moe.rukamori.archivetune.innertube.YouTube
import moe.rukamori.archivetune.innertube.models.WatchEndpoint
import dev.citali.lunartune.models.MediaMetadata

private const val QUEUE_LOG_TAG = "YouTubeQueue"

class YouTubeQueue(
    internal var endpoint: WatchEndpoint,
    override val preloadItem: MediaMetadata? = null,
    internal val followAutomixPreview: Boolean = false,
    private val expandToFullQueueWhenAutoLoadMoreDisabled: Boolean = false,
) : Queue {
    private var continuation: String? = null

    override suspend fun getInitialStatus(): Queue.Status {
        val nextResult =
            withContext(IO) {
                try {
                    YouTube
                        .next(
                            endpoint = endpoint,
                            continuation = continuation,
                            followAutomixPreview = followAutomixPreview,
                        ).getOrThrow()
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (error: Exception) {
                    // The first page decides whether a tap plays anything at all. It used to fail
                    // inside a SilentHandler, so the only visible result was "nothing happened".
                    Timber.tag(QUEUE_LOG_TAG).w(
                        error,
                        "Initial queue page failed for %s",
                        preloadItem?.title ?: "unknown track",
                    )
                    GlobalLog.append(
                        Log.WARN,
                        QUEUE_LOG_TAG,
                        "Initial queue page failed for ${preloadItem?.title ?: "unknown track"}: " +
                            (error.message?.take(80) ?: error.javaClass.simpleName),
                    )
                    throw error
                }
            }
        endpoint = nextResult.endpoint
        continuation = nextResult.continuation
        var items = nextResult.items.map { it.toMediaItem() }
        var index = nextResult.currentIndex ?: 0
        if (followAutomixPreview) {
            // Radio / autoplay: drop "never recommend" songs, but keep the song the user started.
            val hidden = neverRecommendIds()
            if (hidden.isNotEmpty()) {
                val current = items.getOrNull(index)
                items = items.filterIndexed { i, item -> i == index || item.mediaId !in hidden }
                index = current?.let { items.indexOf(it) }?.coerceAtLeast(0) ?: 0
            }
        }
        return Queue.Status(
            title = nextResult.title,
            items = items,
            mediaItemIndex = index,
        )
    }

    override fun hasNextPage(): Boolean = continuation != null

    override fun shouldExpandToFullQueueWhenAutoLoadMoreDisabled(): Boolean = expandToFullQueueWhenAutoLoadMoreDisabled

    override suspend fun nextPage(): List<MediaItem> {
        val nextResult =
            withContext(IO) {
                try {
                    YouTube
                        .next(
                            endpoint = endpoint,
                            continuation = continuation,
                            followAutomixPreview = followAutomixPreview,
                        ).getOrThrow()
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (error: Exception) {
                    // This used to be a silent death: the radio page failed, the queue stopped
                    // after the current track and nothing in the UI or the log said why. From the
                    // outside it looks like "some songs just do not play".
                    Timber.tag(QUEUE_LOG_TAG).w(
                        error,
                        "Radio queue page failed for %s (continuation=%s); playback will stop after the current track",
                        preloadItem?.title ?: "unknown track",
                        continuation != null,
                    )
                    GlobalLog.append(
                        Log.WARN,
                        QUEUE_LOG_TAG,
                        "Radio queue page failed (${error.message?.take(80) ?: error.javaClass.simpleName}); queue stops here",
                    )
                    throw error
                }
            }
        endpoint = nextResult.endpoint
        continuation = nextResult.continuation
        val hidden = neverRecommendIds()
        return nextResult.items.filterNot { it.id in hidden }.map { it.toMediaItem() }
    }

    companion object {
        fun playlist(
            endpoint: WatchEndpoint,
            preloadItem: MediaMetadata? = null,
        ) = YouTubeQueue(
            endpoint = endpoint,
            preloadItem = preloadItem,
            expandToFullQueueWhenAutoLoadMoreDisabled = true,
        )

        fun radio(song: MediaMetadata) =
            YouTubeQueue(
                endpoint = WatchEndpoint(videoId = song.id),
                preloadItem = song,
                followAutomixPreview = true,
            )
    }
}
