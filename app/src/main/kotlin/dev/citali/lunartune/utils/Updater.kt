/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * © 2026 ΛLΞX JΛMΞS — github.com/AlexJamesHQ (fork modifications, GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.utils

import androidx.datastore.preferences.core.edit
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.headers
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import dev.citali.lunartune.about.Owner
import dev.citali.lunartune.App
import dev.citali.lunartune.BuildConfig
import dev.citali.lunartune.constants.CanaryReleasesEtagKey
import dev.citali.lunartune.constants.CanaryReleasesFingerprintKey
import dev.citali.lunartune.constants.CanaryReleasesJsonKey
import dev.citali.lunartune.constants.CanaryReleasesLastCheckedAtKey
import dev.citali.lunartune.constants.GitHubReleasesCacheVersionKey
import dev.citali.lunartune.constants.GitHubReleasesEtagKey
import dev.citali.lunartune.constants.GitHubReleasesFingerprintKey
import dev.citali.lunartune.constants.GitHubReleasesJsonKey
import dev.citali.lunartune.constants.GitHubReleasesLastCheckedAtKey
import org.json.JSONArray
import org.json.JSONObject

data class GitCommit(
    val sha: String,
    val message: String,
    val author: String,
    val date: String,
    val url: String,
    val authorAvatarUrl: String? = null,
)

data class ReleaseInfo(
    val tagName: String,
    val name: String,
    val body: String?,
    val publishedAt: String,
    val htmlUrl: String,
    val downloadUrl: String? = null,
)

private data class ReleasesNetworkResult(
    val status: HttpStatusCode,
    val body: String?,
    val etag: String?,
)

object Updater {
    private const val ArtifactBaseName = "Apple-Music"

    /**
     * The changelog that ships in the APK.
     *
     * The notes have always come from GitHub, which leaves a phone with no connection looking at
     * the version it runs and no word about it. The same text is inside the package, so the
     * screens read it when the network cannot answer.
     */
    private const val BundledReleaseNotesAsset = "dev_release_notes.md"
    private val client = HttpClient()
    private const val ReleaseCacheCheckIntervalMs: Long = 6 * 60 * 60 * 1000L

    /**
     * Version of the cached release list. Bumped when the repository moved to its new name, so
     * every install drops the list it cached before the move - which still had the deleted
     * releases on it and pointed its compare links at the old address.
     */
    private const val ReleasesCacheVersion = 2
    /**
     * The one repository this build ships from. Nothing else may offer an update.
     * Keep in sync with [dev.citali.lunartune.about.Owner.RepositoryUrl].
     */
    private const val OwnRepositoryUrl = "https://github.com/AlexJamesHQ/Apple-Music"
    private const val StableReleaseBaseUrl = "$OwnRepositoryUrl/releases"
    private const val CanaryReleaseBaseUrl =
        "https://github.com/AlexJamesHQ/Apple-Music/releases"
    private const val CanaryWorkflowRunsUrl =
        "https://api.github.com/repos/AlexJamesHQ/Apple-Music/actions/workflows/build.yml/runs" +
            "?branch=main&status=success&per_page=1&exclude_pull_requests=true"
    var lastCheckTime = -1L
        private set
    private var latestReleaseTag: String? = null
    private var latestCanaryReleaseTag: String? = null
    private var latestReleaseDownloadUrl: String? = null
    private var latestCanaryDownloadUrl: String? = null

    private val isUpdaterDistribution: Boolean
        get() =
            BuildConfig.UPDATER_AVAILABLE &&
                when (BuildConfig.DISTRIBUTION) {
                    "gms", "foss" -> true
                    else -> false
                }

    private val canDownloadUpdatesDirectly: Boolean
        get() = BuildConfig.DISTRIBUTION == "gms"

    private val releaseArtifactPrefix: String
        get() =
            when (BuildConfig.DISTRIBUTION) {
                "gms" -> "gms-"
                "foss" -> "foss-"
                else -> ""
            }

    /**
     * Older releases carried the variant in the name; the asset is `Apple-Music.apk` now, so
     * this suffix is only a preference when several APKs hang off one release.
     */
    private fun stableArtifactSuffix(): String =
        "-$releaseArtifactPrefix${BuildConfig.DEVICE}-${BuildConfig.ARCHITECTURE}-release.apk"

    private fun canaryArtifactSuffix(): String =
        "-$releaseArtifactPrefix${BuildConfig.DEVICE}-${BuildConfig.ARCHITECTURE}-nightly.apk"

    // One file name for the APK, with no version in it: the release it hangs off already says
    // which version it is, and a name that never changes cannot be half-copied by a link.
    private fun stableReleaseArtifactName(): String = "$ArtifactBaseName.apk"

    private fun canaryReleaseArtifactName(): String = "$ArtifactBaseName-nightly.apk"

    private fun workflowArtifactName(): String = ArtifactBaseName

    private fun workflowArtifactDownloadUrl(): String {
        val artifactUrl =
            "https://nightly.link/AlexJamesHQ/Apple-Music/workflows/build/main/${workflowArtifactName()}"
        return if (canDownloadUpdatesDirectly) "$artifactUrl.zip" else artifactUrl
    }

    private data class SemVer(
        val major: Int,
        val minor: Int,
        val patch: Int,
        val preRelease: List<PreReleaseIdentifier>,
    ) : Comparable<SemVer> {
        override fun compareTo(other: SemVer): Int {
            val majorCompare = major.compareTo(other.major)
            if (majorCompare != 0) return majorCompare
            val minorCompare = minor.compareTo(other.minor)
            if (minorCompare != 0) return minorCompare
            val patchCompare = patch.compareTo(other.patch)
            if (patchCompare != 0) return patchCompare

            val thisIsStable = preRelease.isEmpty()
            val otherIsStable = other.preRelease.isEmpty()
            if (thisIsStable && !otherIsStable) return 1
            if (!thisIsStable && otherIsStable) return -1

            val maxIndex = minOf(preRelease.size, other.preRelease.size)
            for (i in 0 until maxIndex) {
                val c = preRelease[i].compareTo(other.preRelease[i])
                if (c != 0) return c
            }
            return preRelease.size.compareTo(other.preRelease.size)
        }

        fun normalizedName(): String =
            if (preRelease.isEmpty()) {
                "$major.$minor.$patch"
            } else {
                "$major.$minor.$patch-" + preRelease.joinToString(".") { it.raw }
            }
    }

    private sealed interface PreReleaseIdentifier : Comparable<PreReleaseIdentifier> {
        val raw: String
    }

    private data class NumericIdentifier(
        override val raw: String,
        val value: Long,
    ) : PreReleaseIdentifier {
        override fun compareTo(other: PreReleaseIdentifier): Int =
            when (other) {
                is NumericIdentifier -> value.compareTo(other.value)
                is AlphaIdentifier -> -1
            }
    }

    private data class AlphaIdentifier(
        override val raw: String,
    ) : PreReleaseIdentifier {
        override fun compareTo(other: PreReleaseIdentifier): Int =
            when (other) {
                is NumericIdentifier -> 1
                is AlphaIdentifier -> raw.compareTo(other.raw)
            }
    }

    private val semVerRegex =
        Regex("""(?i)\bv?(\d+)\.(\d+)\.(\d+)(?:-([0-9A-Za-z.-]+))?(?:\+[0-9A-Za-z.-]+)?\b""")
    private val canaryTagRegex = Regex("""N\d{8}""")

    private fun parseSemVerOrNull(text: String): SemVer? {
        val match = semVerRegex.find(text) ?: return null
        val major = match.groupValues.getOrNull(1)?.toIntOrNull() ?: return null
        val minor = match.groupValues.getOrNull(2)?.toIntOrNull() ?: return null
        val patch = match.groupValues.getOrNull(3)?.toIntOrNull() ?: return null
        val preReleaseText = match.groupValues.getOrNull(4)?.takeIf { it.isNotBlank() }
        val preRelease =
            preReleaseText
                ?.split('.')
                ?.filter { it.isNotBlank() }
                ?.map { identifier ->
                    if (identifier.all { it.isDigit() }) {
                        NumericIdentifier(raw = identifier, value = identifier.toLong())
                    } else {
                        AlphaIdentifier(raw = identifier)
                    }
                }
                ?: emptyList()
        return SemVer(
            major = major,
            minor = minor,
            patch = patch,
            preRelease = preRelease,
        )
    }

    private fun parseReleaseSemVerOrNull(release: ReleaseInfo): SemVer? =
        parseSemVerOrNull(release.tagName) ?: parseSemVerOrNull(release.name)

    /**
     * This build's own version is written short (`2.1`), while a GitHub tag comes back padded
     * (`v2.1` -> `2.1.0`). Compared as plain strings those never match, which is why an app
     * that had already installed the newest release still kept asking for an update. Every
     * comparison now goes through this lenient reader, where a missing minor or patch part
     * simply counts as zero.
     */
    private fun parseVersionOrNull(text: String): SemVer? {
        parseSemVerOrNull(text)?.let { return it }
        val cleaned = text.trim().removePrefix("v").removePrefix("V")
        if (cleaned.isEmpty()) return null
        val dash = cleaned.indexOf('-')
        val core = (if (dash >= 0) cleaned.substring(0, dash) else cleaned).trim()
        val preReleaseText = if (dash >= 0) cleaned.substring(dash + 1) else ""
        val parts = core.split('.')
        if (parts.isEmpty() || parts.size > 3) return null
        if (parts.any { part -> part.isEmpty() || part.any { !it.isDigit() } }) return null
        val numbers = parts.mapNotNull { it.toIntOrNull() }
        if (numbers.size != parts.size) return null
        val preRelease =
            preReleaseText
                .split('.')
                .filter { it.isNotBlank() }
                .map { identifier ->
                    if (identifier.all { it.isDigit() }) {
                        NumericIdentifier(raw = identifier, value = identifier.toLongOrNull() ?: 0L)
                    } else {
                        AlphaIdentifier(raw = identifier)
                    }
                }
        return SemVer(
            major = numbers.getOrElse(0) { 0 },
            minor = numbers.getOrElse(1) { 0 },
            patch = numbers.getOrElse(2) { 0 },
            preRelease = preRelease,
        )
    }

    internal fun isSameVersion(
        a: String,
        b: String,
    ): Boolean {
        val aSemVer = parseVersionOrNull(a)
        val bSemVer = parseVersionOrNull(b)
        return if (aSemVer != null && bSemVer != null) {
            aSemVer.major == bSemVer.major &&
                aSemVer.minor == bSemVer.minor &&
                aSemVer.patch == bSemVer.patch &&
                aSemVer.preRelease == bSemVer.preRelease
        } else {
            a.trim() == b.trim()
        }
    }

    /** True only for releases whose page belongs to this fork's repository. */
    internal fun isOwnRelease(release: ReleaseInfo): Boolean =
        release.htmlUrl.startsWith(OwnRepositoryUrl, ignoreCase = true)

    /**
     * The version the update and changelog screens print as "the newest build known".
     *
     * A dev build carries the next version number while the newest published release is still the
     * older one, so printing the release number there told the reader that a screen of the app was
     * on 2.3 while every other screen said 2.3.1. When nothing newer has been published, the build
     * in hand is the newest thing known and that is what gets printed.
     */
    internal fun displayVersion(
        latestVersion: String?,
        currentVersion: String,
    ): String =
        when {
            latestVersion.isNullOrBlank() -> currentVersion
            isUpdateAvailable(latestVersion, currentVersion) -> latestVersion
            else -> currentVersion
        }

    internal fun isUpdateAvailable(
        latestVersion: String,
        currentVersion: String,
    ): Boolean {
        // A dev test build never asks for an update, but the Updates screen and changelog stay as they are.
        if (BuildConfig.SHOW_BUILD_HASH) return false
        val latestSemVer = parseVersionOrNull(latestVersion)
        val currentSemVer = parseVersionOrNull(currentVersion)
        return if (latestSemVer != null && currentSemVer != null) {
            latestSemVer > currentSemVer
        } else {
            !isSameVersion(latestVersion, currentVersion)
        }
    }

    internal fun findLatestRelease(releases: List<ReleaseInfo>): ReleaseInfo? {
        if (releases.isEmpty()) return null
        // Only releases that actually live in our own repository are candidates. Anything
        // pointing at another account is dropped, so a foreign build can never be offered.
        val ownReleases = releases.filter { release -> isOwnRelease(release) }
        if (ownReleases.isEmpty()) return null
        val parsed =
            ownReleases.mapNotNull { release ->
                parseReleaseSemVerOrNull(release)?.let { version -> version to release }
            }

        if (parsed.isEmpty()) return ownReleases.firstOrNull()

        val stable = parsed.filter { it.first.preRelease.isEmpty() }
        val candidates = stable.ifEmpty { parsed }
        return candidates.maxWithOrNull(compareBy({ it.first }, { it.second.publishedAt }))?.second
    }

    internal fun findLatestCanaryRelease(releases: List<ReleaseInfo>): ReleaseInfo? {
        val ownReleases = releases.filter { release -> isOwnRelease(release) }
        if (ownReleases.isEmpty()) return null
        return ownReleases.maxByOrNull { release ->
            val dateTag = release.tagName.removePrefix("N").takeWhile { it.isDigit() }
            dateTag.toLongOrNull() ?: 0L
        }
    }

    /** Matches a date written the way the release notes write it: `December 20, 2026`. */
    private val noteDateFormat =
        Regex(
            "\\b(January|February|March|April|May|June|July|August|September|October|" +
                "November|December) \\d{1,2}, \\d{4}\\b",
        )

    private val versionNumber = Regex("\\d+(?:\\.\\d+)*")

    /**
     * The version as the app should say it - `2.3`.
     *
     * A tag such as `v2.3-build230-colours` is a git address, not something to put in front of
     * a reader, so only the number part survives.
     */
    /** The name every release is published under, so the screens never show a tag. */
    private const val ReleaseDisplayName = "Apple Music"

    /** The one name the update screens print, without a version. */
    internal fun releaseDisplayName(): String = ReleaseDisplayName

    /** `Apple Music v2.3` - the one label the update screens print. */
    internal fun withReleaseName(version: String?): String =
        listOfNotNull(
            ReleaseDisplayName,
            version?.trim()?.takeIf { it.isNotEmpty() }?.let { "v$it" },
        ).joinToString(" ")

    internal fun versionLabel(release: ReleaseInfo): String =
        versionNumber.find(getReleaseVersionName(release))?.value.orEmpty()

    /** The date the release notes carry, if they carry one. */
    internal fun noteDateOrNull(body: String?): String? =
        body
            ?.lineSequence()
            ?.map { it.replace("*", "").trim() }
            ?.firstOrNull { noteDateFormat.matches(it) }

    /**
     * The notes as the app should print them.
     *
     * GitHub's page wants a heading naming the tag and a compare link between two tags; the
     * screen prints its own heading and a reader holding the app has no use for a link full of
     * version numbers. Both are dropped, along with the date line, which the card shows on its
     * own. Old releases written the old way come out clean through the same door.
     */
    internal fun cleanReleaseNotes(body: String?): String? {
        val text = body ?: return null
        val kept =
            text
                .lineSequence()
                .filterNot { line ->
                    val trimmed = line.replace("*", "").trim().trimStart('#').trim()
                    trimmed.startsWith("What changed in", ignoreCase = true) ||
                        trimmed.startsWith("Full changelog", ignoreCase = true) ||
                        noteDateFormat.matches(trimmed)
                }.joinToString("\n")
                .trim()
        return kept.ifBlank { null }
    }

    internal fun getReleaseVersionName(release: ReleaseInfo): String {
        // A canary tag carries the date and nothing else, so it is shown as it is.
        if (canaryTagRegex.containsMatchIn(release.tagName)) {
            return release.name.ifBlank { release.tagName }
        }
        // Otherwise the number part wins, from the tag first: `v2.3-build230-r2` is version 2.3,
        // and the build suffix must never be read as part of the version - an update check that
        // compares `Apple-Music` against `2.3` offers the same build forever.
        return versionNumber.find(release.tagName)?.value
            ?: versionNumber.find(release.name)?.value
            ?: release.name.ifBlank { release.tagName }
    }

    private fun parseReleasesJson(
        json: String,
        expectedArtifactSuffix: String,
    ): List<ReleaseInfo> {
        val jsonArray = JSONArray(json)
        val releases = ArrayList<ReleaseInfo>(jsonArray.length())
        for (i in 0 until jsonArray.length()) {
            val item = jsonArray.getJSONObject(i)
            val assets = item.optJSONArray("assets")
            val assetDownloadUrl =
                assets?.let { releaseAssets ->
                    val apkObjects =
                        (0 until releaseAssets.length())
                            .asSequence()
                            .mapNotNull(releaseAssets::optJSONObject)
                            // The release asset is called AppleMusic.apk now, so the exact
                            // per-device suffix is only a preference; any APK will do.
                            .filter { asset -> asset.optString("name").endsWith(".apk", ignoreCase = true) }
                            .toList()
                    val preferred = apkObjects.firstOrNull { it.optString("name").endsWith(expectedArtifactSuffix) }
                    listOfNotNull(preferred).plus(apkObjects)
                        .firstOrNull()
                        ?.optString("browser_download_url")
                        ?.takeIf { it.isNotBlank() }
                }
            releases.add(
                ReleaseInfo(
                    tagName = item.optString("tag_name", ""),
                    name = item.optString("name", ""),
                    body = if (item.isNull("body")) null else item.optString("body"),
                    publishedAt = item.optString("published_at", ""),
                    htmlUrl = item.optString("html_url", ""),
                    downloadUrl =
                        if (item.isNull("download_url")) {
                            null
                        } else {
                            item.optString("download_url").takeIf { it.isNotBlank() }
                        }
                            ?: assetDownloadUrl,
                ),
            )
        }
        return releases
    }

    private fun encodeReleasesJson(releases: List<ReleaseInfo>): String =
        JSONArray().apply {
            releases.forEach { release ->
                put(
                    JSONObject().apply {
                        put("tag_name", release.tagName)
                        put("name", release.name)
                        put("body", release.body ?: JSONObject.NULL)
                        put("published_at", release.publishedAt)
                        put("html_url", release.htmlUrl)
                        put("download_url", release.downloadUrl ?: JSONObject.NULL)
                    },
                )
            }
        }.toString()

    private fun getTopReleaseFingerprint(releases: List<ReleaseInfo>): String {
        val latest = findLatestRelease(releases) ?: return ""
        return listOf(
            latest.tagName,
            latest.name,
            latest.publishedAt,
            latest.body.orEmpty(),
            latest.htmlUrl,
        ).joinToString("||")
    }

    private suspend fun fetchReleasesNetwork(
        perPage: Int,
        cachedEtag: String?,
    ): ReleasesNetworkResult {
        val response: HttpResponse =
            client.get("https://api.github.com/repos/AlexJamesHQ/Apple-Music/releases?per_page=$perPage") {
                headers {
                    append("Accept", "application/vnd.github+json")
                    append("User-Agent", "Apple-Music")
                    if (!cachedEtag.isNullOrBlank()) {
                        append("If-None-Match", cachedEtag)
                    }
                }
            }
        val etag = response.headers["ETag"]
        return when (response.status) {
            HttpStatusCode.NotModified -> {
                ReleasesNetworkResult(
                    status = response.status,
                    body = null,
                    etag = cachedEtag ?: etag,
                )
            }

            else -> {
                ReleasesNetworkResult(
                    status = response.status,
                    body = response.bodyAsText(),
                    etag = etag,
                )
            }
        }
    }

    suspend fun getCachedReleases(): List<ReleaseInfo> {
        if (!isUpdaterDistribution) {
            return emptyList()
        }

        val cachedJson = App.instance.dataStore.getAsync(GitHubReleasesJsonKey)
        return cachedJson
            ?.takeIf { it.isNotBlank() }
            ?.let { runCatching { parseReleasesJson(it, stableArtifactSuffix()) }.getOrNull() }
            ?: emptyList()
    }

    suspend fun getLatestVersionName(): Result<String> = getLatestReleaseInfo().map(::getReleaseVersionName)

    /** The notes written into the APK, or null when the package somehow carries none. */
    suspend fun getBundledReleaseNotes(): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                    App.instance.assets.open(BundledReleaseNotesAsset).bufferedReader().use { it.readText() }
                }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
        }

    /**
     * A stand-in release built from the notes inside the APK, so a screen with nothing from the
     * network still has the changelog of the version the reader is holding.
     */
    suspend fun getBundledReleaseInfo(): ReleaseInfo? {
        val notes = getBundledReleaseNotes() ?: return null
        return ReleaseInfo(
            tagName = "$ArtifactBaseName-v${BuildConfig.VERSION_NAME}",
            name = releaseDisplayName(),
            body = notes,
            publishedAt = "",
            htmlUrl = StableReleaseBaseUrl,
        )
    }

    /**
     * The notes as the screens should print them: GitHub's when it answers, the bundled copy when
     * it cannot, and the original failure only when neither exists.
     */
    suspend fun getLatestReleaseNotes(): Result<String?> {
        val remote = getLatestReleaseInfo()
        val body = remote.getOrNull()?.body?.takeIf { it.isNotBlank() }
        if (body != null) {
            return Result.success(body)
        }
        val bundled = getBundledReleaseNotes()
        if (bundled != null) {
            return Result.success(bundled)
        }
        return remote.map { it.body }
    }

    suspend fun getLatestReleaseInfo(forceRefresh: Boolean = false): Result<ReleaseInfo> =
        runCatchingCancellable {
            if (!isUpdaterDistribution) {
                throw IllegalStateException("Updater is not available for this distribution")
            }

            val releases = getAllReleases(forceRefresh = forceRefresh).getOrThrow()
            val latest =
                findLatestRelease(releases)
                    ?: throw IllegalStateException("No releases found")
            lastCheckTime = System.currentTimeMillis()
            latestReleaseTag = latest.tagName
            latestReleaseDownloadUrl = latest.downloadUrl
            latest
        }

    suspend fun getCommitHistory(
        count: Int = 20,
        branch: String = "main",
    ): Result<List<GitCommit>> =
        runCatchingCancellable {
            if (!isUpdaterDistribution) {
                return@runCatchingCancellable emptyList()
            }

            // The commits API is rate-limited per address, and phones share carrier
            // addresses, so a refusal is routine. The Atom feed GitHub serves for the web
            // view of the branch has no such limit, so the list is never left empty.
            val fromApi =
                runCatching {
                    val response =
                        client
                            .get("https://api.github.com/repos/AlexJamesHQ/Apple-Music/commits?sha=$branch&per_page=$count")
                            .bodyAsText()
                    val jsonArray = JSONArray(response)
                    val commits = mutableListOf<GitCommit>()
                    for (i in 0 until jsonArray.length()) {
                        val commitObj = jsonArray.getJSONObject(i)
                        val commit = commitObj.getJSONObject("commit")
                        val authorObj = commit.optJSONObject("author")
                        // One project, one account: every row carries the app's own name and
                        // portrait. Some history was pushed from an address GitHub links to an
                        // unrelated profile, and a row with a stranger's picture on it reads as
                        // a stranger's commit - so the owner's identity is used for all of them.
                        val authorName = Owner.Name
                        val authorAvatarUrl = Owner.AvatarUrl
                        commits.add(
                            GitCommit(
                                sha = commitObj.optString("sha", "").take(7),
                                message = commit.optString("message", "").lines().firstOrNull() ?: "",
                                author = authorName,
                                date = authorObj?.optString("date", "") ?: "",
                                url = commitObj.optString("html_url", ""),
                                authorAvatarUrl = authorAvatarUrl,
                            ),
                        )
                    }
                    commits
                }.getOrNull()

            if (!fromApi.isNullOrEmpty()) {
                fromApi
            } else {
                fetchCommitFeed(branch = branch, count = count)
            }
        }

    /**
     * Reads the Atom feed behind the repository's commit page. Same commits, no API quota.
     *
     * Every entry in this repository is ours, and the feed carries the old noreply login in
     * its author block, so the portrait is the owner's rather than whatever the login maps to.
     */
    private suspend fun fetchCommitFeed(
        branch: String,
        count: Int,
    ): List<GitCommit> {
        val xml =
            client
                .get("${Owner.RepositoryUrl}/commits/$branch.atom")
                .bodyAsText()
        val entries = Regex("<entry>(.*?)</entry>", RegexOption.DOT_MATCHES_ALL).findAll(xml)
            .map { it.groupValues[1] }
            .take(count)
        return entries.mapNotNull { entry ->
            val sha =
                Regex("<id>[^<]*Grit::Commit/([0-9a-f]{7,40})</id>").find(entry)
                    ?.groupValues?.get(1)?.take(7) ?: return@mapNotNull null
            val message =
                Regex("<title>(.*?)</title>", RegexOption.DOT_MATCHES_ALL).find(entry)
                    ?.groupValues?.get(1)?.trim()?.lines()?.firstOrNull().orEmpty()
            val date = Regex("<updated>(.*?)</updated>").find(entry)?.groupValues?.get(1).orEmpty()
            val url =
                Regex("<link[^>]*rel=\"alternate\"[^>]*href=\"([^\"]+)\"").find(entry)
                    ?.groupValues?.get(1).orEmpty()
            GitCommit(
                sha = sha,
                message = message,
                author = Owner.Name,
                date = date,
                url = url,
                authorAvatarUrl = Owner.AvatarUrl,
            )
        }.toList()
    }

    fun getLatestDownloadUrl(): String {
        if (!isUpdaterDistribution) {
            return ""
        }

        if (!canDownloadUpdatesDirectly) {
            return "$StableReleaseBaseUrl/latest"
        }

        val artifactName = stableReleaseArtifactName()
        latestReleaseDownloadUrl?.let { return it }
        val tag = latestReleaseTag
        if (tag != null) {
            return "$StableReleaseBaseUrl/download/$tag/$artifactName"
        }
        return "$StableReleaseBaseUrl/latest/download/$artifactName"
    }

    suspend fun getLatestCanaryVersionName(): Result<String> =
        getLatestCanaryReleaseInfo().map(::getReleaseVersionName)

    suspend fun getLatestCanaryReleaseNotes(): Result<String?> = getLatestCanaryReleaseInfo().map { it.body }

    suspend fun getLatestCanaryReleaseInfo(forceRefresh: Boolean = false): Result<ReleaseInfo> =
        runCatchingCancellable {
            if (!isUpdaterDistribution) {
                throw IllegalStateException("Updater is not available for this distribution")
            }

            val releases = getAllCanaryReleases(forceRefresh = forceRefresh).getOrThrow()
            val latest =
                findLatestCanaryRelease(releases)
                    ?: throw IllegalStateException("No Canary releases found")
            lastCheckTime = System.currentTimeMillis()
            latestCanaryReleaseTag = latest.tagName
            latestCanaryDownloadUrl = latest.downloadUrl
            latest
        }

    suspend fun getCachedCanaryReleases(): List<ReleaseInfo> {
        if (!isUpdaterDistribution) {
            return emptyList()
        }

        val cachedJson = App.instance.dataStore.getAsync(CanaryReleasesJsonKey)
        return cachedJson
            ?.takeIf { it.isNotBlank() }
            ?.let { runCatching { parseReleasesJson(it, canaryArtifactSuffix()) }.getOrNull() }
            ?: emptyList()
    }

    suspend fun getAllCanaryReleases(
        perPage: Int = 10,
        forceRefresh: Boolean = false,
    ): Result<List<ReleaseInfo>> {
        if (!isUpdaterDistribution) {
            return Result.success(emptyList())
        }

        return runCatchingCancellable {
            val now = System.currentTimeMillis()
            val cachedJson = App.instance.dataStore.getAsync(CanaryReleasesJsonKey)
            val cachedEtag = App.instance.dataStore.getAsync(CanaryReleasesEtagKey)
            val lastCheckedAt = App.instance.dataStore.getAsync(CanaryReleasesLastCheckedAtKey, 0L)
            val cachedFingerprint = App.instance.dataStore.getAsync(CanaryReleasesFingerprintKey)

            val cachedReleases =
                cachedJson
                    ?.takeIf { it.isNotBlank() }
                    ?.let { runCatching { parseReleasesJson(it, canaryArtifactSuffix()) }.getOrNull() }

            val shouldCheckNetwork =
                forceRefresh || cachedJson.isNullOrBlank() || (now - lastCheckedAt) >= ReleaseCacheCheckIntervalMs

            if (!shouldCheckNetwork) {
                return@runCatchingCancellable cachedReleases ?: emptyList()
            }

            val networkResult =
                try {
                    fetchCanaryReleasesNetwork(
                        perPage = perPage,
                        cachedEtag = cachedEtag,
                    )
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    null
                }

            when {
                networkResult?.status == HttpStatusCode.NotModified && cachedReleases != null -> {
                    App.instance.dataStore.edit { settings ->
                        settings[CanaryReleasesLastCheckedAtKey] = now
                        networkResult.etag?.let { settings[CanaryReleasesEtagKey] = it }
                    }
                    return@runCatchingCancellable cachedReleases
                }

                networkResult != null &&
                    networkResult.status.value in 200..299 &&
                    !networkResult.body.isNullOrBlank() -> {
                    val networkBody = networkResult.body
                    val releases = parseReleasesJson(networkBody, canaryArtifactSuffix())
                    if (releases.isNotEmpty()) {
                        val newFingerprint = getCanaryTopReleaseFingerprint(releases)
                        val hasPayloadChanged = cachedJson != networkBody
                        val hasTopReleaseChanged = cachedFingerprint != newFingerprint

                        App.instance.dataStore.edit { settings ->
                            settings[CanaryReleasesLastCheckedAtKey] = now
                            networkResult.etag?.let { settings[CanaryReleasesEtagKey] = it }
                            if (hasPayloadChanged || hasTopReleaseChanged || cachedJson.isNullOrBlank()) {
                                settings[CanaryReleasesJsonKey] = networkBody
                                settings[CanaryReleasesFingerprintKey] = newFingerprint
                            }
                        }
                        return@runCatchingCancellable releases
                    }
                }
            }

            val releasePageFallback =
                try {
                    fetchLatestCanaryReleasePage()
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    null
                }
            val workflowFallback =
                if (releasePageFallback == null) {
                    try {
                        fetchLatestWorkflowRelease()
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        null
                    }
                } else {
                    null
                }
            val fallbackRelease = releasePageFallback ?: workflowFallback
            if (fallbackRelease != null) {
                val cachedLatest = cachedReleases?.let(::findLatestCanaryRelease)
                if (
                    cachedLatest != null &&
                    findLatestCanaryRelease(listOf(cachedLatest, fallbackRelease)) === cachedLatest
                ) {
                    return@runCatchingCancellable cachedReleases
                }

                val fallbackReleases = listOf(fallbackRelease)
                val fallbackJson = encodeReleasesJson(fallbackReleases)
                App.instance.dataStore.edit { settings ->
                    settings[CanaryReleasesLastCheckedAtKey] = now
                    settings.remove(CanaryReleasesEtagKey)
                    settings[CanaryReleasesJsonKey] = fallbackJson
                    settings[CanaryReleasesFingerprintKey] = getCanaryTopReleaseFingerprint(fallbackReleases)
                }
                return@runCatchingCancellable fallbackReleases
            }

            cachedReleases ?: throw IllegalStateException("No Canary update source is currently available")
        }
    }

    private suspend fun fetchLatestCanaryReleasePage(): ReleaseInfo? {
        val response: HttpResponse =
            client.get("$CanaryReleaseBaseUrl/latest") {
                headers {
                    append("User-Agent", "Apple-Music")
                }
            }
        response.bodyAsText()
        if (response.status.value !in 200..299) return null

        val resolvedUrl = response.call.request.url.toString()
        val tagName =
            resolvedUrl
                .substringAfter("/tag/", missingDelimiterValue = "")
                .substringBefore('?')
                .trimEnd('/')
        if (!canaryTagRegex.matches(tagName)) return null

        val date = tagName.removePrefix("N")
        return ReleaseInfo(
            tagName = tagName,
            name = tagName,
            body = null,
            publishedAt =
                "${date.substring(0, 4)}-${date.substring(4, 6)}-${date.substring(6, 8)}T00:00:00Z",
            htmlUrl = resolvedUrl,
            downloadUrl = "$CanaryReleaseBaseUrl/download/$tagName/${canaryReleaseArtifactName()}",
        )
    }

    private suspend fun fetchCanaryReleasesNetwork(
        perPage: Int,
        cachedEtag: String?,
    ): ReleasesNetworkResult {
        val response: HttpResponse =
            client.get("https://api.github.com/repos/AlexJamesHQ/Apple-Music/releases?per_page=$perPage") {
                headers {
                    append("Accept", "application/vnd.github+json")
                    append("User-Agent", "Apple-Music")
                    if (!cachedEtag.isNullOrBlank()) {
                        append("If-None-Match", cachedEtag)
                    }
                }
            }
        val etag = response.headers["ETag"]
        return when (response.status) {
            HttpStatusCode.NotModified -> {
                ReleasesNetworkResult(
                    status = response.status,
                    body = null,
                    etag = cachedEtag ?: etag,
                )
            }

            else -> {
                ReleasesNetworkResult(
                    status = response.status,
                    body = response.bodyAsText(),
                    etag = etag,
                )
            }
        }
    }

    private suspend fun fetchLatestWorkflowRelease(): ReleaseInfo? {
        val response: HttpResponse =
            client.get(CanaryWorkflowRunsUrl) {
                headers {
                    append("Accept", "application/vnd.github+json")
                    append("User-Agent", "Apple-Music")
                }
            }
        val responseBody = response.bodyAsText()
        if (response.status.value !in 200..299) return null

        val workflowRun =
            JSONObject(responseBody)
                .optJSONArray("workflow_runs")
                ?.optJSONObject(0)
                ?: return null
        val publishedAt =
            workflowRun
                .optString("run_started_at")
                .ifBlank { workflowRun.optString("created_at") }
        val date = publishedAt.take(10).filter(Char::isDigit)
        if (date.length != 8) return null

        val tagName = "N$date"
        return ReleaseInfo(
            tagName = tagName,
            name = tagName,
            body = null,
            publishedAt = publishedAt,
            htmlUrl = workflowRun.optString("html_url"),
            downloadUrl = workflowArtifactDownloadUrl(),
        )
    }

    private fun getCanaryTopReleaseFingerprint(releases: List<ReleaseInfo>): String {
        val latest = findLatestCanaryRelease(releases) ?: return ""
        return listOf(
            latest.tagName,
            latest.name,
            latest.publishedAt,
            latest.body.orEmpty(),
            latest.htmlUrl,
        ).joinToString("||")
    }

    fun getLatestCanaryDownloadUrl(): String {
        if (!isUpdaterDistribution) {
            return ""
        }

        if (!canDownloadUpdatesDirectly) {
            return "$CanaryReleaseBaseUrl/latest"
        }

        latestCanaryDownloadUrl?.let { return it }
        val artifactName = canaryReleaseArtifactName()
        val tag = latestCanaryReleaseTag
        if (tag != null) {
            return "$CanaryReleaseBaseUrl/download/$tag/$artifactName"
        }
        return "$CanaryReleaseBaseUrl/latest/download/$artifactName"
    }

    suspend fun getAllReleases(
        perPage: Int = 30,
        forceRefresh: Boolean = false,
    ): Result<List<ReleaseInfo>> {
        if (!isUpdaterDistribution) {
            return Result.success(emptyList())
        }

        return runCatchingCancellable {
            val now = System.currentTimeMillis()
            // A cache written by an older build can list releases that have since been deleted
            // and compare links to a name the repository no longer has. When the stored version
            // is not the current one, the cache is treated as absent and refetched.
            val cacheIsCurrent =
                App.instance.dataStore.getAsync(GitHubReleasesCacheVersionKey, 0) == ReleasesCacheVersion
            val cachedJson =
                if (cacheIsCurrent) App.instance.dataStore.getAsync(GitHubReleasesJsonKey) else null
            val cachedEtag =
                if (cacheIsCurrent) App.instance.dataStore.getAsync(GitHubReleasesEtagKey) else null
            val lastCheckedAt = App.instance.dataStore.getAsync(GitHubReleasesLastCheckedAtKey, 0L)
            val cachedFingerprint = App.instance.dataStore.getAsync(GitHubReleasesFingerprintKey)

            val cachedReleases =
                cachedJson
                    ?.takeIf { it.isNotBlank() }
                    ?.let { runCatching { parseReleasesJson(it, stableArtifactSuffix()) }.getOrNull() }

            val shouldCheckNetwork =
                forceRefresh || cachedJson.isNullOrBlank() || (now - lastCheckedAt) >= ReleaseCacheCheckIntervalMs

            if (!shouldCheckNetwork) {
                lastCheckTime = now
                return@runCatchingCancellable cachedReleases ?: emptyList()
            }

            val networkResult =
                try {
                    fetchReleasesNetwork(
                        perPage = perPage,
                        cachedEtag = cachedEtag,
                    )
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    null
                }

            if (networkResult == null) {
                val fallback = cachedReleases
                if (fallback != null) {
                    lastCheckTime = now
                    return@runCatchingCancellable fallback
                }
                throw IllegalStateException("Failed to fetch releases")
            }

            when {
                networkResult.status == HttpStatusCode.NotModified -> {
                    App.instance.dataStore.edit { settings ->
                        settings[GitHubReleasesLastCheckedAtKey] = now
                        networkResult.etag?.let { settings[GitHubReleasesEtagKey] = it }
                    }
                    val fallback = cachedReleases
                    if (fallback != null) {
                        lastCheckTime = now
                        return@runCatchingCancellable fallback
                    }
                    throw IllegalStateException("Release cache is empty")
                }

                networkResult.status.value in 200..299 && !networkResult.body.isNullOrBlank() -> {
                    val networkBody = networkResult.body
                    val releases = parseReleasesJson(networkBody, stableArtifactSuffix())
                    val newFingerprint = getTopReleaseFingerprint(releases)
                    val hasPayloadChanged = cachedJson != networkBody
                    val hasTopReleaseChanged = cachedFingerprint != newFingerprint

                    App.instance.dataStore.edit { settings ->
                        settings[GitHubReleasesLastCheckedAtKey] = now
                        networkResult.etag?.let { settings[GitHubReleasesEtagKey] = it }
                        if (hasPayloadChanged || hasTopReleaseChanged || cachedJson.isNullOrBlank()) {
                            settings[GitHubReleasesJsonKey] = networkBody
                            settings[GitHubReleasesFingerprintKey] = newFingerprint
                        }
                        settings[GitHubReleasesCacheVersionKey] = ReleasesCacheVersion
                    }
                    lastCheckTime = now
                    releases
                }

                else -> {
                    val fallback = cachedReleases
                    if (fallback != null) {
                        lastCheckTime = now
                        fallback
                    } else {
                        throw IllegalStateException("Failed to fetch releases: HTTP ${networkResult.status.value}")
                    }
                }
            }
        }
    }

    private inline fun <T> runCatchingCancellable(block: () -> T): Result<T> =
        try {
            Result.success(block())
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            Result.failure(error)
        }
}
