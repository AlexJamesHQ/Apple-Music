/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * © 2026 ΛLΞX JΛMΞS — github.com/AlexJamesHQ (fork modifications, GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package dev.citali.lunartune.ui.screens.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.foundation.Image
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.navigation.NavController
import kotlinx.coroutines.launch
import dev.citali.lunartune.BuildConfig
import dev.citali.lunartune.LocalPlayerAwareWindowInsets
import dev.citali.lunartune.R
import dev.citali.lunartune.constants.UpdateChannel
import dev.citali.lunartune.ui.component.IconButton
import dev.citali.lunartune.ui.component.MarkdownText
import dev.citali.lunartune.ui.utils.backToMain
import dev.citali.lunartune.utils.GitCommit
import dev.citali.lunartune.utils.ReleaseInfo
import dev.citali.lunartune.utils.Updater
import java.text.SimpleDateFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChangelogScreen(
    navController: NavController,
    channel: UpdateChannel = UpdateChannel.STABLE,
) {
    val coroutineScope = rememberCoroutineScope()
    var releases by remember { mutableStateOf<List<ReleaseInfo>>(emptyList()) }
    var commits by remember { mutableStateOf<List<GitCommit>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    suspend fun loadReleases(forceRefresh: Boolean) {
        val result =
            when (channel) {
                UpdateChannel.CANARY -> Updater.getAllCanaryReleases(forceRefresh = forceRefresh)
                else -> Updater.getAllReleases(forceRefresh = forceRefresh)
            }
        // Nothing from GitHub - no cache, no network - still leaves the changelog of the version
        // in hand: the notes are in the APK, so the newest card is built from them. A release
        // channel only; the canary screen is about test builds and has no bundled equivalent.
        val loaded =
            result.getOrNull().orEmpty()
                .ifEmpty {
                    if (channel == UpdateChannel.CANARY) {
                        emptyList()
                    } else {
                        listOfNotNull(Updater.getBundledReleaseInfo())
                    }
                }
        // The notes for the version in hand come from the APK, not from GitHub, so the in-app
        // changelog shows the text shipped with this build even before a GitHub release exists.
        val bundledNotes = if (channel == UpdateChannel.CANARY) null else Updater.getBundledReleaseNotes()
        releases =
            loaded.map { release ->
                if (bundledNotes != null && release.tagName.endsWith("-v${BuildConfig.VERSION_NAME}")) {
                    release.copy(body = bundledNotes)
                } else {
                    release
                }
            }
        val placeholder =
            loaded.firstOrNull()?.let { notesArePlaceholder(Updater.cleanReleaseNotes(it.body)) }
        // GitHub's generated notes are often nothing but a compare link. When that is the case
        // the screen falls back to the commit history, so there is always something that actually
        // says what changed.
        commits =
            if (placeholder != false) {
                Updater.getCommitHistory(count = 20).getOrDefault(emptyList())
            } else {
                emptyList()
            }
        error = result.exceptionOrNull()?.message?.takeIf { releases.isEmpty() }
        isLoading = false
    }

    LaunchedEffect(Unit) {
        val cachedReleases =
            when (channel) {
                UpdateChannel.CANARY -> Updater.getCachedCanaryReleases()
                else -> Updater.getCachedReleases()
            }
        if (cachedReleases.isNotEmpty()) {
            releases = cachedReleases
            isLoading = false
        }
        loadReleases(forceRefresh = true)
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(stringResource(R.string.changelog)) },
                navigationIcon = {
                    IconButton(
                        onClick = navController::navigateUp,
                        onLongClick = navController::backToMain,
                    ) {
                        Icon(
                            painterResource(R.drawable.arrow_back),
                            contentDescription = null,
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            coroutineScope.launch {
                                isLoading = releases.isEmpty()
                                loadReleases(forceRefresh = true)
                            }
                        },
                    ) {
                        Icon(
                            painterResource(R.drawable.sync),
                            contentDescription = stringResource(R.string.retry),
                        )
                    }
                },
            )
        },
    ) { paddingValues ->
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(top = paddingValues.calculateTopPadding())
                    .windowInsetsPadding(
                        LocalPlayerAwareWindowInsets.current.only(
                            WindowInsetsSides.Horizontal,
                        ),
                    ),
        ) {
            when {
                isLoading -> {
                    CircularWavyProgressIndicator(
                        modifier = Modifier.align(Alignment.Center),
                    )
                }

                error != null && releases.isEmpty() && commits.isNotEmpty() -> {
                    LazyColumn(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item { Spacer(modifier = Modifier.height(8.dp)) }
                        item {
                            Text(
                                text = stringResource(R.string.changelog_offline_notice),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        item { RecentCommitsCard(commits = commits) }
                        item { Spacer(modifier = Modifier.height(SettingsDimensions.ScreenBottomPadding)) }
                    }
                }

                error != null && releases.isEmpty() -> {
                    Column(
                        modifier =
                            Modifier
                                .align(Alignment.Center)
                                .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = stringResource(R.string.error_loading_changelog),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        TextButton(onClick = {
                            isLoading = releases.isEmpty()
                            error = null
                            coroutineScope.launch {
                                loadReleases(forceRefresh = true)
                            }
                        }, shapes = ButtonDefaults.shapes()) {
                            Text(stringResource(R.string.retry))
                        }
                    }
                }

                releases.isEmpty() -> {
                    Text(
                        text = stringResource(R.string.no_releases),
                        modifier =
                            Modifier
                                .align(Alignment.Center)
                                .padding(16.dp),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }

                else -> {
                    LazyColumn(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item { Spacer(modifier = Modifier.height(8.dp)) }

                        // Only the newest release is drawn. The history used to repeat the same
                        // heading and the same notes under the card, which read as one note told
                        // six times; the card is the changelog now.
                        item {
                            releases.firstOrNull()?.let { release ->
                                LatestReleaseCard(release = release)
                                if (notesArePlaceholder(Updater.cleanReleaseNotes(release.body)) &&
                                    commits.isNotEmpty()
                                ) {
                                    RecentCommitsCard(commits = commits)
                                }
                            }
                        }

                        item { Spacer(modifier = Modifier.height(SettingsDimensions.ScreenBottomPadding)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberReleaseDate(release: ReleaseInfo): String {
    // The date the notes carry wins: it is the date the release is meant to be read under,
    // while the API's timestamp is whenever the runner happened to finish.
    val fromNotes = remember(release.body) { Updater.noteDateOrNull(release.body) }
    val fromApi = remember(release.publishedAt) { formatReleaseDate(release.publishedAt) }
    return fromNotes ?: fromApi
}

private fun formatReleaseDate(publishedAt: String): String {
    val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    val displayDateFormat = SimpleDateFormat("MMMM d, yyyy", Locale.getDefault())
    return try {
        val date = dateFormat.parse(publishedAt.substring(0, 10))
        date?.let { displayDateFormat.format(it) } ?: publishedAt
    } catch (e: Exception) {
        publishedAt
    }
}

/**
 * The card's heading, always "What changed in v2.3" - the tag it hangs off is a git address and
 * has no business on a screen the reader is looking at.
 */
@Composable
private fun changeHeading(release: ReleaseInfo): String {
    val version = remember(release) { Updater.versionLabel(release) }
    // A dev build carries the next version number, so while the newest published release is the
    // older one this heading follows the build in hand instead of printing a number that no other
    // screen of the app reports any more.
    val shownVersion =
        Updater.displayVersion(version, BuildConfig.VERSION_NAME)
    return if (shownVersion.isBlank()) {
        stringResource(R.string.changelog)
    } else {
        stringResource(R.string.what_changed_in, "v$shownVersion")
    }
}

/** The newest release gets a hero card: big version, date and the full notes. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LatestReleaseCard(release: ReleaseInfo) {
    val formattedDate = rememberReleaseDate(release)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            ),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(
                        painter = painterResource(R.drawable.app_icon_small),
                        contentDescription = null,
                        modifier =
                            Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(11.dp)),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = Updater.releaseDisplayName(),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = formattedDate,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = "NEW",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }

            val heading = changeHeading(release)
            Text(
                text = heading,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )

            val notes = remember(release.body) { Updater.cleanReleaseNotes(release.body) }
            if (!notes.isNullOrBlank()) {
                MarkdownText(
                    markdown = notes,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

/** True when the notes carry no real text - blank, or only a "Full Changelog" compare link. */
private fun notesArePlaceholder(body: String?): Boolean {
    val text = body?.trim().orEmpty()
    if (text.isEmpty()) return true
    val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
    if (lines.isEmpty()) return true
    return lines.size <= 3 &&
        lines.all { line ->
            line.startsWith("**Full Changelog**") ||
                line.startsWith("Full Changelog") ||
                line.startsWith("<!--") ||
                line.startsWith("-->") ||
                line.startsWith("## What's Changed") ||
                line.startsWith("### What changed")
        }
}

/** The fallback changelog: the newest commits, in the same iOS card style. */
@Composable
private fun RecentCommitsCard(commits: List<GitCommit>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            ),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            Text(
                text = stringResource(R.string.recent_commits),
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 8.dp),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            commits.forEach { commit ->
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(
                        modifier =
                            Modifier
                                .padding(top = 6.dp)
                                .size(6.dp)
                                .background(MaterialTheme.colorScheme.primary, CircleShape),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = commit.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "${commit.sha} · ${formatReleaseDate(commit.date)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}
