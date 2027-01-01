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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import dev.citali.lunartune.constants.HideExplicitKey
import dev.citali.lunartune.constants.HideVideoKey
import dev.citali.lunartune.db.MusicDatabase
import dev.citali.lunartune.extensions.filterBlockedArtists
import moe.rukamori.archivetune.innertube.YouTube
import moe.rukamori.archivetune.innertube.models.BrowseEndpoint
import moe.rukamori.archivetune.innertube.models.filterExplicit
import moe.rukamori.archivetune.innertube.models.filterVideo
import moe.rukamori.archivetune.innertube.pages.ArtistItemsPageLayout
import dev.citali.lunartune.models.ItemsPage
import dev.citali.lunartune.utils.dataStore
import dev.citali.lunartune.utils.get
import dev.citali.lunartune.utils.reportException
import javax.inject.Inject
import dev.citali.lunartune.aicontentfilter.FilterAiContentUseCase
import dev.citali.lunartune.aicontentfilter.LoadAiContentFilterPolicyUseCase

@HiltViewModel
class ArtistItemsViewModel
    @Inject
    constructor(
        @ApplicationContext val context: Context,
        private val database: MusicDatabase,
        private val loadAiContentFilterPolicy: LoadAiContentFilterPolicyUseCase,
        private val filterAiContent: FilterAiContentUseCase,
        savedStateHandle: SavedStateHandle,
    ) : ViewModel() {
        private val browseId = savedStateHandle.get<String>("browseId")!!
        private val params =
            savedStateHandle
                .get<String>("params")
                ?.takeUnless { it.isBlank() || it == "null" }

        val title = MutableStateFlow("")
        val itemsPage = MutableStateFlow<ItemsPage?>(null)
        val itemsLayout = MutableStateFlow(ArtistItemsPageLayout.LIST)

        init {
            viewModelScope.launch {
                YouTube
                    .artistItems(
                        BrowseEndpoint(
                            browseId = browseId,
                            params = params,
                        ),
                    ).onSuccess { artistItemsPage ->
                        title.value = artistItemsPage.title
                        itemsLayout.value = artistItemsPage.layout
                        itemsPage.value =
                            ItemsPage(
                                items =
                                    filterAiContent(
                                        artistItemsPage.items
                                            .distinctBy { it.id }
                                            .filterExplicit(context.dataStore.get(HideExplicitKey, false))
                                            .filterVideo(context.dataStore.get(HideVideoKey, false))
                                            .filterBlockedArtists(database.getBlockedArtistIds().toSet()),
                                        loadAiContentFilterPolicy(),
                                    ),
                                continuation = artistItemsPage.continuation,
                            )
                    }.onFailure {
                        reportException(it)
                    }
            }
        }

        fun loadMore() {
            viewModelScope.launch {
                val oldItemsPage = itemsPage.value ?: return@launch
                val continuation = oldItemsPage.continuation ?: return@launch
                YouTube
                    .artistItemsContinuation(continuation)
                    .onSuccess { artistItemsContinuationPage ->
                        itemsPage.update {
                            ItemsPage(
                                items =
                                    filterAiContent(
                                        (oldItemsPage.items + artistItemsContinuationPage.items)
                                            .distinctBy { it.id }
                                            .filterExplicit(context.dataStore.get(HideExplicitKey, false))
                                            .filterVideo(context.dataStore.get(HideVideoKey, false))
                                            .filterBlockedArtists(database.getBlockedArtistIds().toSet()),
                                        loadAiContentFilterPolicy(),
                                    ),
                                continuation = artistItemsContinuationPage.continuation,
                            )
                        }
                    }.onFailure {
                        reportException(it)
                    }
            }
        }
    }
