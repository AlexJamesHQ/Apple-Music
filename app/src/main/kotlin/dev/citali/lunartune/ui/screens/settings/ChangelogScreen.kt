/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package dev.citali.lunartune.ui.screens.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
        result
            .onSuccess { r ->
                releases = r
                error = null
                // GitHub's generated notes are often nothing but a compare link. When that is
                // the case the screen falls back to the commit history, so there is always
                // something that actually says what changed.
                if (r.firstOrNull()?.let { notesArePlaceholder(Updater.cleanReleaseNotes(it.body)) } != false) {
                    commits = Updater.getCommitHistory(count = 20).getOrDefault(emptyList())
                } else {
                    commits = emptyList()
                }
            }.onFailure { e ->
                if (releases.isEmpty()) {
                    // GitHub is rate-limited per IP and phones share carrier addresses, so a
                    // failed fetch is routine. Fall back to the commit list rather than showing
                    // an empty screen with an error on it.
                    commits = Updater.getCommitHistory(count = 20).getOrDefault(emptyList())
                    error = e.message
                }
            }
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
                            WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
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

                        itemsIndexed(releases) { index, release ->
                            if (index == 0) {
                                LatestReleaseCard(release = release)
                                if (notesArePlaceholder(Updater.cleanReleaseNotes(release.body)) && commits.isNotEmpty()) {
                                    RecentCommitsCard(commits = commits)
                                }
                            } else {
                                ReleaseRow(release = release)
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
    return if (version.isBlank()) {
        stringResource(R.string.changelog)
    } else {
        stringResource(R.string.what_changed_in, "v$version")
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
                            text = release.name.ifBlank { release.tagName },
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

/** Everything older is a compact row with a leading accent rail, iOS list style. */
@Composable
private fun ReleaseRow(release: ReleaseInfo) {
    val formattedDate = rememberReleaseDate(release)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.72f),
            ),
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier =
                    Modifier
                        .padding(vertical = 18.dp)
                        .width(3.dp)
                        .height(22.dp)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.6f), CircleShape),
            )
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .padding(start = 14.dp, top = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = changeHeading(release),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Text(
                        text = formattedDate,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val notes = remember(release.body) { Updater.cleanReleaseNotes(release.body) }
                if (!notes.isNullOrBlank()) {
                    MarkdownText(
                        markdown = notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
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
