/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * © 2026 ΛLΞX JΛMΞS — github.com/AlexJamesHQ (fork modifications, GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.viewmodels

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import dev.citali.lunartune.aicontentfilter.FilterAiContentUseCase
import dev.citali.lunartune.aicontentfilter.LoadAiContentFilterPolicyUseCase
import dev.citali.lunartune.constants.HideExplicitKey
import dev.citali.lunartune.constants.HideVideoKey
import dev.citali.lunartune.db.MusicDatabase
import dev.citali.lunartune.extensions.filterBlockedArtists
import moe.rukamori.archivetune.innertube.YouTube
import moe.rukamori.archivetune.innertube.models.AlbumItem
import moe.rukamori.archivetune.innertube.models.AlbumReleaseType
import moe.rukamori.archivetune.innertube.models.filterExplicit
import moe.rukamori.archivetune.innertube.models.filterVideo
import dev.citali.lunartune.utils.dataStore
import dev.citali.lunartune.utils.get
import dev.citali.lunartune.utils.reportException
import javax.inject.Inject

@Immutable
data class NewReleaseContent(
    val albums: List<AlbumItem>,
    val singles: List<AlbumItem>,
    val eps: List<AlbumItem>,
) {
    val totalReleases: Int
        get() = albums.size + singles.size + eps.size

    val isEmpty: Boolean
        get() = totalReleases == 0
}

sealed interface NewReleaseUiState {
    data object Loading : NewReleaseUiState

    data class Success(
        val content: NewReleaseContent,
    ) : NewReleaseUiState

    data object Empty : NewReleaseUiState

    data object Error : NewReleaseUiState
}

private const val NEW_RELEASE_LOG_TAG = "NewRelease"
private const val NEW_RELEASE_TIMEOUT_MS = 15_000L

/**
 * How long a list that already loaded stays good enough to show without asking YouTube again.
 * Re-opening the page inside this window shows the cached list and does nothing else - the point
 * is that a second visit is not a refresh.
 */
private const val NEW_RELEASE_MIN_REFRESH_MS = 10 * 60 * 1000L

/**
 * How long the whole-library "order by play time" query may hold the list back. The list itself
 * is already on screen by then; this only decides the order of it.
 */
private const val ARTIST_RANK_TIMEOUT_MS = 2_000L

@HiltViewModel
class NewReleaseViewModel
    @Inject
    constructor(
        @ApplicationContext val context: Context,
        private val database: MusicDatabase,
        private val loadAiContentFilterPolicy: LoadAiContentFilterPolicyUseCase,
        private val filterAiContent: FilterAiContentUseCase,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow<NewReleaseUiState>(NewReleaseUiState.Loading)
        val uiState = _uiState.asStateFlow()

        init {
            load()
        }

        /** A retry is a deliberate act, so it always asks YouTube, throttle or not. */
        fun retry() {
            load(force = true)
        }

        private fun load(force: Boolean = false) {
            viewModelScope.launch(Dispatchers.IO) {
                // What was last loaded is shown at once, so opening the page again is instant
                // while the network fills in anything new behind it.
                val remembered = lastContent
                if (remembered != null) {
                    _uiState.value = NewReleaseUiState.Success(remembered)
                    if (!force && System.currentTimeMillis() - lastFetchAtMs < NEW_RELEASE_MIN_REFRESH_MS) {
                        // Fresh enough: the page is not a refresh, nothing is requested.
                        return@launch
                    }
                } else {
                    _uiState.value = NewReleaseUiState.Loading
                }
                try {
                    // The artist ranking comes from the library and can be gathered while the
                    // request is out; it used to run after it, one wait behind the other.
                    val rankStartedAt = System.currentTimeMillis()
                    val artistsByPlayTime =
                        async {
                            // This is a whole-library aggregate ("order by total play time") and on
                            // a large library it took the better part of a minute, holding the
                            // screen on its spinner long after the network had answered. It only
                            // decides the order, so a miss keeps YouTube Music's own order instead
                            // of costing the list.
                            withTimeoutOrNull(ARTIST_RANK_TIMEOUT_MS) {
                                database.allArtistsByPlayTime().first()
                            }.orEmpty()
                        }
                    val fetchStartedAt = System.currentTimeMillis()
                    val albums =
                        withTimeoutOrNull(NEW_RELEASE_TIMEOUT_MS) {
                            YouTube.newReleaseAlbums().getOrThrow()
                        } ?: run {
                            Timber.tag(NEW_RELEASE_LOG_TAG).w(
                                "new releases: no answer within %d ms, showing the previous list",
                                NEW_RELEASE_TIMEOUT_MS,
                            )
                            emptyList()
                        }
                    Timber.tag(NEW_RELEASE_LOG_TAG).i(
                        "new releases: %d albums in %d ms",
                        albums.size,
                        System.currentTimeMillis() - fetchStartedAt,
                    )
                    lastFetchAtMs = System.currentTimeMillis()
                    val blockedArtistIds = database.getBlockedArtistIds().toSet()
                    val aiContentFilterPolicy = loadAiContentFilterPolicy()
                    val baseFiltered =
                        albums
                            .filterExplicit(context.dataStore.get(HideExplicitKey, false))
                            .filterVideo(context.dataStore.get(HideVideoKey, false))
                            .filterBlockedArtists(blockedArtistIds)
                    // What YouTube Music sent goes up the moment it arrives; the ranking below
                    // only changes the order, so waiting for it must never keep the spinner on.
                    val unrankedContent =
                        filterAiContent(baseFiltered, aiContentFilterPolicy)
                            .distinctBy { it.id }
                            .toNewReleaseContent()
                    // Only the first load shows the unranked list straight away: it is the one
                    // case where there is nothing on screen yet. On a later visit the remembered
                    // list stays put and only the final order is published once, so the grid is
                    // never re-shuffled twice in front of the listener.
                    if (!unrankedContent.isEmpty && remembered == null) {
                        lastContent = unrankedContent
                        _uiState.value = NewReleaseUiState.Success(unrankedContent)
                    }
                    val artistRanks: MutableMap<String, Int> = mutableMapOf()
                    val favouriteArtistRanks: MutableMap<String, Int> = mutableMapOf()
                    artistsByPlayTime.await().let { list ->
                        var favIndex = 0
                        for ((artistsIndex, artist) in list.withIndex()) {
                            artistRanks[artist.id] = artistsIndex
                            if (artist.artist.bookmarkedAt != null) {
                                favouriteArtistRanks[artist.id] = favIndex
                                favIndex++
                            }
                        }
                    }
                    val filtered =
                        filterAiContent(
                            baseFiltered.sortedBy { album ->
                                val artistIds = album.artists.orEmpty().mapNotNull { it.id }
                                val firstArtistKey =
                                    artistIds.firstNotNullOfOrNull { artistId ->
                                        favouriteArtistRanks[artistId] ?: artistRanks[artistId]
                                    } ?: Int.MAX_VALUE
                                firstArtistKey
                            },
                            aiContentFilterPolicy,
                        ).distinctBy { it.id }
                    val content = filtered.toNewReleaseContent()
                    Timber.tag(NEW_RELEASE_LOG_TAG).i(
                        "new releases: kept %d of %d (albums=%d singles=%d eps=%d, library ranking %d ms)",
                        filtered.size,
                        albums.size,
                        content.albums.size,
                        content.singles.size,
                        content.eps.size,
                        System.currentTimeMillis() - rankStartedAt,
                    )
                    if (content.isEmpty) {
                        // an empty answer is not worth remembering over a good list
                        if (remembered == null) _uiState.value = NewReleaseUiState.Empty
                    } else if (content != lastContent) {
                        lastContent = content
                        _uiState.value = NewReleaseUiState.Success(content)
                    }
                } catch (t: Throwable) {
                    Timber.tag(NEW_RELEASE_LOG_TAG).w(t, "new releases: fetch failed")
                    reportException(t)
                    if (remembered == null) _uiState.value = NewReleaseUiState.Error
                }
            }
        }

        private companion object {
            /** the last list that loaded, kept for the life of the process */
            private var lastContent: NewReleaseContent? = null

            /** when that list was last fetched, so a quick second visit does not refetch it */
            private var lastFetchAtMs = 0L
        }

        private fun List<AlbumItem>.toNewReleaseContent(): NewReleaseContent =
            NewReleaseContent(
                albums = filter { it.releaseType == AlbumReleaseType.ALBUM },
                singles = filter { it.releaseType == AlbumReleaseType.SINGLE },
                eps = filter { it.releaseType == AlbumReleaseType.EP },
            )
    }
