/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * © 2026 ΛLΞX JΛMΞS — github.com/AlexJamesHQ (fork modifications, GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.viewmodels

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import dev.citali.lunartune.constants.HideVideoKey
import dev.citali.lunartune.db.MusicDatabase
import dev.citali.lunartune.extensions.filterBlockedArtists
import dev.citali.lunartune.extensions.filterVideo
import moe.rukamori.archivetune.innertube.YouTube
import moe.rukamori.archivetune.innertube.models.AlbumItem
import dev.citali.lunartune.utils.dataStore
import dev.citali.lunartune.utils.reportException
import timber.log.Timber
import javax.inject.Inject
import dev.citali.lunartune.aicontentfilter.FilterAiContentUseCase
import dev.citali.lunartune.aicontentfilter.LoadAiContentFilterPolicyUseCase

private const val ALBUM_LOG_TAG = "Album"

sealed interface AlbumUiState {
    data object Loading : AlbumUiState

    data object Content : AlbumUiState

    data object Empty : AlbumUiState

    data class Error(
        val isNotFound: Boolean = false,
    ) : AlbumUiState
}

private sealed interface FetchState {
    data object Pending : FetchState

    data object Success : FetchState

    data class Failed(
        val isNotFound: Boolean = false,
    ) : FetchState
}

@HiltViewModel
class AlbumViewModel
    @Inject
    constructor(
        @ApplicationContext context: Context,
        private val database: MusicDatabase,
        private val loadAiContentFilterPolicy: LoadAiContentFilterPolicyUseCase,
        private val filterAiContent: FilterAiContentUseCase,
        savedStateHandle: SavedStateHandle,
    ) : ViewModel() {
        val albumId = savedStateHandle.get<String>("albumId")!!
        val playlistId = MutableStateFlow("")
        val albumWithSongs =
            combine(
                database.albumWithSongs(albumId),
                context.dataStore.data
                    .map { preferences -> preferences[HideVideoKey] ?: false }
                    .distinctUntilChanged(),
            ) { album, hideVideo ->
                album?.copy(
                    songs =
                        if (album.artists.any { it.blockedAt != null }) {
                            emptyList()
                        } else {
                            album.songs
                                .filterBlockedArtists()
                                .filterVideo(hideVideo)
                        },
                )
            }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
        var otherVersions = MutableStateFlow<List<AlbumItem>>(emptyList())

        private val _fetchState = MutableStateFlow<FetchState>(FetchState.Pending)

        val uiState: StateFlow<AlbumUiState> =
            combine(albumWithSongs, _fetchState) { data, fetch ->
                when {
                    data != null && data.songs.isNotEmpty() -> AlbumUiState.Content
                    fetch is FetchState.Pending -> AlbumUiState.Loading
                    fetch is FetchState.Failed && data == null -> AlbumUiState.Error(fetch.isNotFound)
                    fetch is FetchState.Success && data != null && data.songs.isEmpty() -> AlbumUiState.Empty
                    fetch is FetchState.Failed && data != null && data.songs.isNotEmpty() -> AlbumUiState.Content
                    else -> AlbumUiState.Loading
                }
            }.stateIn(viewModelScope, SharingStarted.Eagerly, AlbumUiState.Loading)

        init {
            retry()
        }

        fun retry() {
            viewModelScope.launch {
                _fetchState.value = FetchState.Pending
                val album = database.album(albumId).first()
                val startedAt = System.currentTimeMillis()
                Timber.tag(ALBUM_LOG_TAG).i("album %s: fetch start (cached=%s)", albumId, album != null)
                YouTube
                    .album(albumId)
                    .onSuccess {
                        Timber.tag(ALBUM_LOG_TAG).i(
                            "album %s: %d tracks in %d ms",
                            albumId,
                            it.songs.size,
                            System.currentTimeMillis() - startedAt,
                        )
                        playlistId.value = it.album.playlistId
                        val blockedArtistIds = database.getBlockedArtistIds().toSet()
                        otherVersions.value =
                            filterAiContent(
                                it.otherVersions.filter { version ->
                                    version.artists.orEmpty().none { artist -> artist.id in blockedArtistIds }
                                },
                                loadAiContentFilterPolicy(),
                            )
                        database.withTransaction {
                            if (album == null) {
                                insert(it)
                            } else {
                                update(album.album, it, album.artists)
                            }
                        }
                        _fetchState.value = FetchState.Success
                    }.onFailure {
                        Timber.tag(ALBUM_LOG_TAG).w(it, "album %s: fetch failed", albumId)
                        reportException(it)
                        val isNotFound = it.message?.contains("NOT_FOUND") == true
                        if (isNotFound) {
                            database.query {
                                album?.album?.let(::delete)
                            }
                        }
                        _fetchState.value = FetchState.Failed(isNotFound = isNotFound)
                    }
            }
        }
    }
