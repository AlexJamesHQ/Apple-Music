/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * © 2026 ΛLΞX JΛMΞS — github.com/AlexJamesHQ (fork modifications, GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.ui.player

import android.content.Context
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.os.SystemClock
import android.media.MediaFormat
import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import dev.citali.lunartune.canvas.models.CanvasArtwork
import moe.rukamori.archivetune.innertube.YouTube
import dev.citali.lunartune.storage.StorageFolderKind
import dev.citali.lunartune.storage.StorageLocationRepository
import dev.citali.lunartune.utils.StreamClientUtils
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.Proxy
import java.security.MessageDigest
import java.util.LinkedHashMap
import java.util.Locale
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.TimeUnit

object CanvasArtworkPlaybackCache {
    private const val DEFAULT_MAX_SIZE_MEGABYTES = 256
    private const val PERSIST_FILE = "canvas_artwork_cache.json"
    private const val PERSIST_DEBOUNCE_MS = 2_000L
    private const val DOWNLOAD_BUFFER_SIZE_BYTES = 64 * 1024
    private const val DOWNLOAD_MAX_ATTEMPTS = 4
    private const val DOWNLOAD_RETRY_DELAY_MS = 750L
    private const val CACHE_SIZE_BYTES_PER_MEGABYTE = 1024L * 1024L

    private val rejectedCanvasUrls = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val unplayableMediaIds = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val downloadMutex = kotlinx.coroutines.sync.Mutex()
    private val map = LinkedHashMap<String, CanvasCacheEntry>(DEFAULT_MAX_SIZE_MEGABYTES, 0.75f, true)
    private val cacheJobs = LinkedHashMap<String, Job>()

    @Volatile private var maxSizeBytes = DEFAULT_MAX_SIZE_MEGABYTES.toLong() * CACHE_SIZE_BYTES_PER_MEGABYTE

    @Volatile private var cacheDirectory: File? = null

    @Volatile private var cacheFile: File? = null

    private val persistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var persistJob: Job? = null

    private val json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            explicitNulls = false
        }

    private val directClient: OkHttpClient by lazy {
        canvasClient(proxy = null)
    }

    private val streamClient: OkHttpClient by lazy {
        canvasClient(proxy = YouTube.streamOkHttpProxy)
    }

    private fun canvasClient(proxy: Proxy?): OkHttpClient {
        return OkHttpClient
            .Builder()
            .apply {
                if (proxy != null) this.proxy(proxy)
            }.connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .callTimeout(3, TimeUnit.MINUTES)
            .addInterceptor { chain ->
                val request = chain.request()
                if (!request.url.isYouTubeMediaHost()) {
                    return@addInterceptor chain.proceed(
                        request
                            .newBuilder()
                            .header("User-Agent", CanvasDownloadUserAgent)
                            .build(),
                    )
                }
                val requestProfile = StreamClientUtils.resolveRequestProfile(request.url)
                chain.proceed(
                    StreamClientUtils
                        .applyRequestProfile(
                            request.newBuilder(),
                            requestProfile,
                        ).build(),
                )
            }.build()
    }

    fun init(context: Context) {
        val directory = StorageLocationRepository.cacheDirectory(context, StorageFolderKind.CANVAS_CACHE)
        cacheDirectory = directory
        cacheFile = directory.resolve(PERSIST_FILE)
        loadFromDisk()
    }

    @Synchronized
    fun get(
        mediaId: String,
        preferCachedOnly: Boolean = false,
    ): CanvasArtwork? {
        if (maxSizeBytes == 0L || mediaId.isBlank()) return null
        val entry = map[mediaId] ?: return null
        val playable =
            entry.toPlayableArtwork(
                directory = cacheDirectory ?: return null,
                preferCachedOnly = preferCachedOnly,
            )
        if (playable == null) {
            map.remove(mediaId)
            schedulePersist()
            return null
        }
        map[mediaId] = entry.copy(lastAccessedAtMs = System.currentTimeMillis())
        schedulePersist()
        return playable
    }

    suspend fun put(
        mediaId: String,
        artwork: CanvasArtwork,
    ): CanvasArtwork =
        withContext(Dispatchers.IO) {
            if (maxSizeBytes == 0L || mediaId.isBlank()) return@withContext artwork
            val directory = cacheDirectory ?: return@withContext artwork
            directory.mkdirs()

            val current =
                synchronized(this@CanvasArtworkPlaybackCache) {
                    map[mediaId]?.toPlayableArtwork(
                        directory = directory,
                        preferCachedOnly = false,
                    )
                }
            val artworkToCache = current ?: artwork
            cacheArtworkInBackground(
                directory = directory,
                mediaId = mediaId,
                artwork = artworkToCache,
            )

            artworkToCache
        }

    suspend fun replace(
        mediaId: String,
        artwork: CanvasArtwork,
    ): CanvasArtwork =
        withContext(Dispatchers.IO) {
            if (maxSizeBytes == 0L || mediaId.isBlank()) return@withContext artwork
            val directory = cacheDirectory ?: return@withContext artwork
            directory.mkdirs()

            val now = System.currentTimeMillis()
            synchronized(this@CanvasArtworkPlaybackCache) {
                remove(mediaId)
                map[mediaId] =
                    CanvasCacheEntry(
                        mediaId = mediaId,
                        artwork = artwork,
                        regularFileName = null,
                        verticalFileName = null,
                        createdAtMs = now,
                        lastAccessedAtMs = now,
                    )
                schedulePersist()
            }
            cacheArtworkInBackground(
                directory = directory,
                mediaId = mediaId,
                artwork = artwork,
            )
            artwork
        }

    private fun cacheArtworkInBackground(
        directory: File,
        mediaId: String,
        artwork: CanvasArtwork,
    ) {
        synchronized(this@CanvasArtworkPlaybackCache) {
            cacheJobs[mediaId]
                ?.takeIf { job -> job.isActive }
                ?.let { return }
            cacheJobs[mediaId] =
                persistScope.launch {
                    try {
                        cacheArtworkVideos(
                            directory = directory,
                            mediaId = mediaId,
                            artwork = artwork,
                        )
                    } finally {
                        synchronized(this@CanvasArtworkPlaybackCache) {
                            cacheJobs.remove(mediaId)
                        }
                    }
                }
        }
    }

    private suspend fun cacheArtworkVideos(
        directory: File,
        mediaId: String,
        artwork: CanvasArtwork,
    ) {
        val current = synchronized(this@CanvasArtworkPlaybackCache) { map[mediaId] }
        val regularFileName =
            cacheCanvasVideo(
                directory = directory,
                mediaId = mediaId,
                variant = CanvasVideoVariant.Regular,
                url = artwork.downloadableRegularUrl(),
                currentFileName = current?.regularFileName,
            )
        persistEntry(
            directory = directory,
            entry =
                CanvasCacheEntry(
                    mediaId = mediaId,
                    artwork = artwork,
                    regularFileName = regularFileName,
                    verticalFileName = current?.verticalFileName,
                    createdAtMs = current?.createdAtMs ?: System.currentTimeMillis(),
                    lastAccessedAtMs = System.currentTimeMillis(),
                ),
        )
        val verticalFileName =
            cacheCanvasVideo(
                directory = directory,
                mediaId = mediaId,
                variant = CanvasVideoVariant.Vertical,
                url = artwork.downloadableVerticalUrl(),
                currentFileName = current?.verticalFileName,
            )

        val now = System.currentTimeMillis()
        val entry =
            CanvasCacheEntry(
                mediaId = mediaId,
                artwork = artwork,
                regularFileName = regularFileName,
                verticalFileName = verticalFileName,
                createdAtMs = current?.createdAtMs ?: now,
                lastAccessedAtMs = now,
            )

        if (regularFileName == null && verticalFileName == null) {
            Timber.tag(CanvasCacheLogTag).d("Canvas artwork resolved without downloadable video for %s", mediaId)
        }

        persistEntry(directory = directory, entry = entry)
    }

    @Synchronized
    fun byteSize(): Long {
        val directory = cacheDirectory ?: return 0L
        return map.values.sumOf { entry -> entry.byteSize(directory) }
    }

    @Synchronized
    fun clear() {
        cancelCacheJobsLocked()
        clearFilesLocked()
        map.clear()
        schedulePersist()
    }

    fun clearAndPersist(): Boolean {
        synchronized(this) {
            cancelCacheJobsLocked()
            clearFilesLocked()
            map.clear()
            persistJob?.cancel()
        }
        return writeToDisk()
    }

    @Synchronized
    fun remove(mediaId: String) {
        cacheJobs.remove(mediaId)?.cancel()
        val entry = map.remove(mediaId) ?: return
        val directory = cacheDirectory
        if (directory != null) {
            runCatching { entry.regularFileName?.let { fileName -> directory.resolve(fileName).delete() } }
            runCatching { entry.verticalFileName?.let { fileName -> directory.resolve(fileName).delete() } }
        }
        schedulePersist()
    }

    @Synchronized
    fun setMaxSize(value: Int) {
        maxSizeBytes = value.toCanvasCacheLimitBytes()
        val directory = cacheDirectory
        if (maxSizeBytes == 0L) {
            cancelCacheJobsLocked()
            clearFilesLocked()
            map.clear()
            schedulePersist()
            return
        }
        if (directory != null) {
            trimLocked(directory)
        }
        schedulePersist()
    }

    @Synchronized
    private fun loadFromDisk() {
        val file = cacheFile ?: return
        if (!file.exists()) return
        try {
            val raw = file.readText()
            if (raw.isBlank()) return
            val restored = decodeEntries(raw)
            map.clear()
            restored
                .filter { entry -> entry.mediaId.isNotBlank() }
                .forEach { entry -> map[entry.mediaId] = entry }
            cacheDirectory?.let(::trimLocked)
            Timber.d("Canvas cache restored: ${map.size} entries from disk")
        } catch (error: Exception) {
            Timber.e(error, "Failed to restore canvas cache from disk")
            runCatching { file.delete() }
        }
    }

    private fun decodeEntries(raw: String): List<CanvasCacheEntry> =
        runCatching {
            json.decodeFromString(ListSerializer(CanvasCacheEntry.serializer()), raw)
        }.getOrElse {
            val legacy =
                json.decodeFromString(
                    kotlinx.serialization.builtins.MapSerializer(
                        String.serializer(),
                        CanvasArtwork.serializer(),
                    ),
                    raw,
                )
            val now = System.currentTimeMillis()
            legacy.map { (mediaId, artwork) ->
                CanvasCacheEntry(
                    mediaId = mediaId,
                    artwork = artwork,
                    regularFileName = null,
                    verticalFileName = null,
                    createdAtMs = now,
                    lastAccessedAtMs = now,
                )
            }
        }

    private fun schedulePersist() {
        persistJob?.cancel()
        persistJob =
            persistScope.launch {
                delay(PERSIST_DEBOUNCE_MS)
                writeToDisk()
            }
    }

    private fun persistEntry(
        directory: File,
        entry: CanvasCacheEntry,
    ) {
        synchronized(this@CanvasArtworkPlaybackCache) {
            map[entry.mediaId] = entry
            trimLocked(directory)
            schedulePersist()
        }
    }

    private fun writeToDisk(): Boolean {
        val file = cacheFile ?: return true
        return try {
            val snapshot: List<CanvasCacheEntry>
            synchronized(this@CanvasArtworkPlaybackCache) {
                snapshot = map.values.toList()
            }
            val raw = json.encodeToString(ListSerializer(CanvasCacheEntry.serializer()), snapshot)
            file.parentFile?.mkdirs()
            file.writeText(raw)
            true
        } catch (error: Exception) {
            Timber.e(error, "Failed to persist canvas cache to disk")
            false
        }
    }

    /**
     * Reads the video track out of a partially downloaded canvas clip and asks the decoder whether
     * it could play it. Null means "not readable yet", so the download simply carries on.
     *
     * This exists because the canvas clips Apple serves are 2160x2160 ten bit HEVC, which this
     * kind of device refuses at decode time - after the whole 60 MB had been fetched, cached and
     * then thrown away. Stopping at the first readable megabyte costs a rounding error instead.
     */
    private fun probeCanvasPlayability(file: File): CanvasPlayabilityVerdict? =
        runCatching {
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(file.absolutePath)
                val format =
                    (0 until extractor.trackCount)
                        .mapNotNull { index -> runCatching { extractor.getTrackFormat(index) }.getOrNull() }
                        .firstOrNull { format ->
                            (format.getString(MediaFormat.KEY_MIME) ?: "").startsWith("video/")
                        } ?: return@runCatching null
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty().lowercase(Locale.ROOT)
                val width = runCatching { format.getInteger(MediaFormat.KEY_WIDTH) }.getOrDefault(0)
                val height = runCatching { format.getInteger(MediaFormat.KEY_HEIGHT) }.getOrDefault(0)
                val profile = runCatching { format.getInteger(MediaFormat.KEY_PROFILE) }.getOrDefault(-1)
                val playbackSupport = devicePlaybackSupport(mime, width, height, profile)
                CanvasPlayabilityVerdict(
                    playable = playbackSupport.playable,
                    summary =
                        "%dx%d %s profile=%d (%s)".format(
                            width,
                            height,
                            mime,
                            profile,
                            playbackSupport.reason,
                        ),
                )
            } finally {
                runCatching { extractor.release() }
            }
        }.getOrNull()

    private fun devicePlaybackSupport(
        mime: String,
        width: Int,
        height: Int,
        profile: Int,
    ): DevicePlaybackSupport {
        if (mime.isBlank()) return DevicePlaybackSupport(true, "no mime to check")
        val decoder =
            runCatching {
                MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos.firstOrNull { info ->
                    !info.isEncoder && info.supportedTypes.any { it.equals(mime, ignoreCase = true) }
                }
            }.getOrNull() ?: return DevicePlaybackSupport(false, "no decoder for $mime")
        if (width <= 0 || height <= 0) return DevicePlaybackSupport(true, "size unknown")
        val capabilities =
            runCatching { decoder.getCapabilitiesForType(mime) }.getOrNull()
                ?: return DevicePlaybackSupport(true, "no capabilities")
        val sizeSupported =
            runCatching {
                capabilities.videoCapabilities?.isSizeSupported(width, height) ?: true
            }.getOrDefault(true)
        if (!sizeSupported) {
            return DevicePlaybackSupport(false, "${decoder.name} cannot do ${width}x$height")
        }
        if (profile >= 0) {
            val profileSupported =
                runCatching { capabilities.profileLevels.any { level -> level.profile == profile } }
                    .getOrDefault(true)
            if (!profileSupported) {
                return DevicePlaybackSupport(false, "${decoder.name} has no profile $profile")
            }
        }
        return DevicePlaybackSupport(true, "${decoder.name} can play it")
    }

    /** Drops a clip this device could not play, so it is not fetched again in this session. */
    fun markUrlUnplayable(url: String?) {
        rememberRejectedCanvasUrl(url, "the decoder refused this clip")
        Timber.tag(CanvasCacheLogTag).d("Canvas clip dropped after a playback failure")
    }

    private fun isMediaIdMemorisedAsUnplayable(mediaId: String): Boolean {
        val markedAtMs = unplayableMediaIds[mediaId] ?: return false
        if (System.currentTimeMillis() - markedAtMs > CANVAS_REJECTION_MEMO_MS) {
            unplayableMediaIds.remove(mediaId)
            return false
        }
        return true
    }

    private fun rememberUnplayableMediaId(mediaId: String) {
        if (mediaId.isBlank()) return
        if (unplayableMediaIds.size > 128) unplayableMediaIds.clear()
        unplayableMediaIds[mediaId] = System.currentTimeMillis()
    }

    private fun isCanvasUrlMemorisedAsRejected(url: String): Boolean {
        if (url.isBlank()) return false
        val rejectedAtMs = rejectedCanvasUrls[url] ?: return false
        if (System.currentTimeMillis() - rejectedAtMs > CANVAS_REJECTION_MEMO_MS) {
            rejectedCanvasUrls.remove(url)
            return false
        }
        return true
    }

    private fun rememberRejectedCanvasUrl(
        url: String?,
        reason: String,
    ) {
        if (url.isNullOrBlank()) return
        if (rejectedCanvasUrls.size > 64) rejectedCanvasUrls.clear()
        rejectedCanvasUrls[url] = System.currentTimeMillis()
        Timber.tag(CanvasCacheLogTag).d("Canvas download will not be retried: %s", reason.take(80))
    }

    private suspend fun cacheCanvasVideo(
        directory: File,
        mediaId: String,
        variant: CanvasVideoVariant,
        url: String?,
        currentFileName: String?,
    ): String? {
        if (isCanvasUrlMemorisedAsRejected(url.orEmpty())) {
            Timber.tag(CanvasCacheLogTag).d("Canvas download skipped: this file was rejected recently")
            return currentFileName
        }
        if (isMediaIdMemorisedAsUnplayable(mediaId)) {
            Timber.tag(CanvasCacheLogTag).d("Canvas download skipped: this clip cannot be decoded here")
            return currentFileName
        }
        currentFileName
            ?.takeIf { fileName ->
                directory
                    .resolve(fileName)
                    .takeIf(File::isUsableFile)
                    ?.takeIf(File::isValidCanvasVideo) != null
            }?.let { return it }
        if (url.isNullOrBlank()) return null
        val fileName = canvasFileName(mediaId, variant, url)
        val target = directory.resolve(fileName)
        if (target.isUsableFile()) {
            if (target.isValidCanvasVideo()) return fileName
            runCatching { target.delete() }
        }

        val partial = directory.resolve("$fileName.part")
        return try {
            val downloadStartedAtMs = SystemClock.elapsedRealtime()
            downloadMutex.withLock {
                downloadToFile(url = url, target = partial)
            }
            val downloadTookMs = SystemClock.elapsedRealtime() - downloadStartedAtMs
            val megabytes = partial.length() / (1024f * 1024f)
            Timber.tag(CanvasCacheLogTag).d(
                "Canvas download finished in %dms, %.1f MB (%.2f MB/s)",
                downloadTookMs,
                megabytes,
                if (downloadTookMs > 0L) megabytes / (downloadTookMs / 1000f) else 0f,
            )
            if (partial.length() <= 0L) throw IOException("Downloaded empty canvas video")
            if (!partial.isValidCanvasVideo()) throw IOException("Downloaded canvas is not a valid video")
            if (target.exists() && !target.delete()) throw IOException("Failed to replace existing canvas video")
            if (!partial.renameTo(target)) throw IOException("Failed to commit canvas video")
            fileName
        } catch (error: Throwable) {
            if (error is CancellationException) throw error
            rememberRejectedCanvasUrl(url, error.message.orEmpty())
            if (error is CanvasClipUnsupportedException) {
                rememberUnplayableMediaId(mediaId)
                Timber.tag(CanvasCacheLogTag).w(
                    "Canvas clip abandoned: %s; the download was stopped before it finished",
                    error.message.orEmpty(),
                )
            }
            Timber.w(error, "Failed to cache canvas video")
            runCatching { partial.delete() }
            currentFileName
                ?.takeIf { fileName ->
                    directory
                        .resolve(fileName)
                        .takeIf(File::isUsableFile)
                        ?.takeIf(File::isValidCanvasVideo) != null
                }
        }
    }

    private suspend fun downloadToFile(
        url: String,
        target: File,
    ) {
        kotlinx.coroutines.currentCoroutineContext().ensureActive()
        target.parentFile?.mkdirs()
        var attempt = 0
        var lastError: Throwable? = null
        while (attempt < DOWNLOAD_MAX_ATTEMPTS) {
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            try {
                downloadToPartialFile(
                    url = url,
                    target = target,
                    existingBytes = target.takeIf { file -> file.isFile }?.length()?.coerceAtLeast(0L) ?: 0L,
                )
                return
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                if (error is CanvasClipUnsupportedException) throw error
                lastError = error
                attempt += 1
                if (attempt >= DOWNLOAD_MAX_ATTEMPTS) break
                Timber.w(error, "Canvas download interrupted, retrying")
                delay(DOWNLOAD_RETRY_DELAY_MS * attempt)
            }
        }
        throw IOException("Canvas download failed after $DOWNLOAD_MAX_ATTEMPTS attempts", lastError)
    }

    private suspend fun downloadToPartialFile(
        url: String,
        target: File,
        existingBytes: Long,
    ) {
        val requestBuilder =
            Request
                .Builder()
                .url(url)
                .header("Accept", "video/mp4,video/*;q=0.9,*/*;q=0.8")
        if (existingBytes > 0L) {
            requestBuilder.header("Range", "bytes=$existingBytes-")
        }
        val request = requestBuilder.build()
        val callClient = if (request.url.isYouTubeMediaHost()) streamClient else directClient
        callClient.newCall(request).execute().use { response ->
            if (existingBytes > 0L && response.code == 416) return
            if (!response.isSuccessful) throw IOException("Canvas request failed: HTTP ${response.code}")
            val append = existingBytes > 0L && response.code == 206
            if (existingBytes > 0L && !append) {
                if (target.exists() && !target.delete()) throw IOException("Failed to restart canvas video download")
            }
            val body = response.body ?: throw IOException("Canvas response body is empty")
            val contentType =
                body
                    .contentType()
                    ?.toString()
                    ?.lowercase(Locale.ROOT)
                    .orEmpty()
            if (
                contentType.contains("mpegurl") ||
                contentType.contains("m3u8") ||
                contentType.startsWith("text/") ||
                contentType.startsWith("image/") ||
                contentType.contains("json")
            ) {
                throw IOException("Canvas response is not a downloadable video: $contentType")
            }
            val declaredLength = body.contentLength()
            var written = 0L
            var probedAtBytes = 0L
            var probeSettled = false
            body.byteStream().use { input ->
                FileOutputStream(target, append).use { output ->
                    val buffer = ByteArray(DOWNLOAD_BUFFER_SIZE_BYTES)
                    while (true) {
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        written += read.toLong()
                        if (!probeSettled && written - probedAtBytes >= CANVAS_PROBE_INTERVAL_BYTES) {
                            probedAtBytes = written
                            val verdict = probeCanvasPlayability(target)
                            if (verdict != null) {
                                probeSettled = true
                                if (!verdict.playable) throw CanvasClipUnsupportedException(verdict.summary)
                                Timber.tag(CanvasCacheLogTag).d("Canvas clip checked while downloading: %s", verdict.summary)
                            }
                        }
                    }
                }
            }
            // A connection that drops mid-body ends the stream without an exception, and what is
            // left on disk is a truncated mp4: every format check then says "not a valid video"
            // and the same download is repeated the next time the song plays. Treat a short body
            // as a failed attempt so the retry resumes from what is on disk.
            if (declaredLength > 0L) {
                val expectedTotal = if (append) existingBytes + declaredLength else declaredLength
                val writtenTotal = if (append) existingBytes + written else written
                if (writtenTotal < expectedTotal) {
                    throw IOException(
                        "Canvas download ended early: $writtenTotal of $expectedTotal bytes",
                    )
                }
            }
        }
    }

    private fun trimLocked(directory: File) {
        val activeFiles =
            map.values
                .flatMap { entry ->
                    listOfNotNull(entry.regularFileName, entry.verticalFileName)
                }.toSet()
        directory
            .listFiles()
            ?.filter { file -> file.isFile && file.name.endsWith(".mp4") && file.name !in activeFiles }
            ?.forEach { file -> runCatching { file.delete() } }
        trimToByteLimitLocked(directory)
    }

    private fun trimToByteLimitLocked(directory: File) {
        val limitBytes = maxSizeBytes
        if (limitBytes == Long.MAX_VALUE) return
        var totalBytes = map.values.sumOf { entry -> entry.byteSize(directory) }
        val iterator = map.entries.iterator()
        while (totalBytes > limitBytes && iterator.hasNext()) {
            val entry = iterator.next().value
            val entryBytes = entry.byteSize(directory)
            iterator.remove()
            runCatching { entry.regularFileName?.let { directory.resolve(it).delete() } }
            runCatching { entry.verticalFileName?.let { directory.resolve(it).delete() } }
            totalBytes -= entryBytes
        }
    }

    private fun clearFilesLocked() {
        val directory = cacheDirectory ?: return
        map.values.forEach { entry ->
            runCatching { entry.regularFileName?.let { directory.resolve(it).delete() } }
            runCatching { entry.verticalFileName?.let { directory.resolve(it).delete() } }
        }
        directory
            .listFiles()
            ?.filter { file -> file.isFile && (file.name.endsWith(".mp4") || file.name.endsWith(".part")) }
            ?.forEach { file -> runCatching { file.delete() } }
    }

    private fun cancelCacheJobsLocked() {
        cacheJobs.values.forEach { job -> job.cancel() }
        cacheJobs.clear()
    }

    private fun canvasFileName(
        mediaId: String,
        variant: CanvasVideoVariant,
        url: String,
    ): String {
        val digest =
            MessageDigest
                .getInstance("SHA-256")
                .digest("$mediaId|${variant.cacheKey}|$url".toByteArray())
                .joinToString("") { byte -> "%02x".format(byte) }
        return "${variant.cacheKey}-$digest.mp4"
    }

    private fun CanvasArtwork.downloadableRegularUrl(): String? = videoUrl.takeIfDownloadableVideo() ?: animated.takeIfDownloadableVideo()

    private fun CanvasArtwork.downloadableVerticalUrl(): String? =
        videoUrlVertical.takeIfDownloadableVideo() ?: animatedVertical.takeIfDownloadableVideo()

    private fun String?.takeIfDownloadableVideo(): String? =
        this
            ?.trim()
            ?.takeIf { value ->
                val normalized = value.lowercase(Locale.ROOT)
                value.isNotBlank() &&
                    !normalized.contains(".m3u8") &&
                    !normalized.contains("application/x-mpegurl") &&
                    (normalized.startsWith("http://") || normalized.startsWith("https://"))
            }

    @Serializable
    private data class CanvasCacheEntry(
        val mediaId: String,
        val artwork: CanvasArtwork,
        val regularFileName: String? = null,
        val verticalFileName: String? = null,
        val createdAtMs: Long,
        val lastAccessedAtMs: Long,
    ) {
        fun byteSize(directory: File): Long =
            listOfNotNull(regularFileName, verticalFileName)
                .sumOf { fileName ->
                    directory
                        .resolve(fileName)
                        .takeIf { file -> file.isUsableFile() }
                        ?.length()
                        ?: 0L
                }

        fun toPlayableArtwork(
            directory: File,
            preferCachedOnly: Boolean,
        ): CanvasArtwork? {
            val regularUri =
                regularFileName
                    ?.let(directory::resolve)
                    ?.takeIf { file -> file.isUsableFile() && file.isValidCanvasVideo() }
                    ?.let { file -> Uri.fromFile(file).toString() }
            val verticalUri =
                verticalFileName
                    ?.let(directory::resolve)
                    ?.takeIf { file -> file.isUsableFile() && file.isValidCanvasVideo() }
                    ?.let { file -> Uri.fromFile(file).toString() }
            if (regularUri == null && verticalUri == null) return null
            return artwork.copy(
                animated = if (preferCachedOnly) regularUri else artwork.animated.takeIfNotBlank() ?: regularUri,
                videoUrl = regularUri,
                animatedVertical =
                    if (preferCachedOnly) {
                        verticalUri
                    } else {
                        artwork.animatedVertical.takeIfNotBlank() ?: verticalUri
                    },
                videoUrlVertical = verticalUri,
            )
        }
    }

    private enum class CanvasVideoVariant(
        val cacheKey: String,
    ) {
        Regular(cacheKey = "regular"),
        Vertical(cacheKey = "vertical"),
    }
}

private fun okhttp3.HttpUrl.isYouTubeMediaHost(): Boolean {
    val normalizedHost = host.lowercase(Locale.ROOT)
    return normalizedHost.endsWith("googlevideo.com") ||
        normalizedHost.endsWith("googleusercontent.com") ||
        normalizedHost.endsWith("youtube.com") ||
        normalizedHost.endsWith("youtube-nocookie.com") ||
        normalizedHost.endsWith("ytimg.com")
}

private fun File.isUsableFile(): Boolean = isFile && length() > 0L

private fun File.isValidCanvasVideo(): Boolean {
    val extractor = MediaExtractor()
    var mimes: List<String> = emptyList()
    return try {
        extractor.setDataSource(absolutePath)
        val formats =
            (0 until extractor.trackCount).mapNotNull { index ->
                runCatching { extractor.getTrackFormat(index) }.getOrNull()
            }
        mimes = formats.mapNotNull { format -> format.getString(MediaFormat.KEY_MIME) }
        val videoFormats = formats.filter { format -> format.getString(MediaFormat.KEY_MIME).orEmpty().startsWith("video/") }
        when {
            videoFormats.isEmpty() -> {
                Timber.tag(CanvasCacheLogTag).w(
                    "Canvas file rejected: no video track, %d bytes, tracks=%s",
                    length(),
                    mimes,
                )
                false
            }

            // The canvas files Apple serves are mostly HEVC, and findDecoderForFormat() answers
            // null for an HEVC track format on hardware that decodes HEVC perfectly well - the
            // API matches on the colour format the track does not carry. Judging by mime instead
            // is what the player itself does, and the player still falls back to static artwork
            // if the decoder really cannot handle it.
            videoFormats.any { format ->
                (format.getString(MediaFormat.KEY_MIME) ?: "").lowercase(Locale.ROOT) in PLAYABLE_CANVAS_MIMES
            } -> {
                Timber.tag(CanvasCacheLogTag).d(
                    "Canvas file accepted: %d bytes, mimes=%s",
                    length(),
                    mimes,
                )
                true
            }

            else -> {
                val regular = MediaCodecList(MediaCodecList.REGULAR_CODECS)
                val all by lazy { MediaCodecList(MediaCodecList.ALL_CODECS) }
                val decodable =
                    videoFormats.any { format ->
                        runCatching { regular.findDecoderForFormat(format) }.getOrNull() != null ||
                            runCatching { all.findDecoderForFormat(format) }.getOrNull() != null
                    }
                if (!decodable) {
                    Timber.tag(CanvasCacheLogTag).w(
                        "Canvas file rejected: no decoder any codec list knows, %d bytes, mimes=%s",
                        length(),
                        mimes,
                    )
                }
                decodable
            }
        }
    } catch (error: Throwable) {
        Timber.tag(CanvasCacheLogTag).w(error, "Failed to inspect cached canvas video (%d bytes, tracks=%s)", length(), mimes)
        false
    } finally {
        extractor.release()
    }
}

private fun String?.takeIfNotBlank(): String? = this?.takeIf { it.isNotBlank() }

private fun Int.toCanvasCacheLimitBytes(): Long =
    when {
        this < 0 -> {
            Long.MAX_VALUE
        }

        this == 0 -> {
            0L
        }

        else -> {
            toLong()
                .coerceAtMost(Long.MAX_VALUE / 1_024L / 1_024L)
                .coerceAtLeast(0L) * 1_024L * 1_024L
        }
    }

private const val CanvasDownloadUserAgent =
    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0 Mobile Safari/537.36"
private const val CanvasCacheLogTag = "CanvasCache"

/** Mime types a canvas clip can be, as far as this cache is concerned. */
private val PLAYABLE_CANVAS_MIMES =
    setOf(
        "video/avc",
        "video/hevc",
        "video/x-vnd.on2.vp8",
        "video/x-vnd.on2.vp9",
        "video/av01",
        "video/mp4v-es",
    )

/** How long a canvas file that failed to download or validate is left alone. */
private const val CANVAS_REJECTION_MEMO_MS = 30L * 60L * 1000L

/** How much of a clip is read before asking the decoder whether it could play it. */
private const val CANVAS_PROBE_INTERVAL_BYTES = 1L * 1024L * 1024L

private class CanvasClipUnsupportedException(message: String) : java.io.IOException(message)

private class CanvasPlayabilityVerdict(
    val playable: Boolean,
    val summary: String,
)

private class DevicePlaybackSupport(
    val playable: Boolean,
    val reason: String,
)
