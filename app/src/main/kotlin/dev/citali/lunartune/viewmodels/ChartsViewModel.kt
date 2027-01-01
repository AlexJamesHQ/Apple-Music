/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * © 2026 ΛLΞX JΛMΞS — github.com/AlexJamesHQ (fork modifications, GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import dev.citali.lunartune.aicontentfilter.FilterAiContentUseCase
import dev.citali.lunartune.aicontentfilter.LoadAiContentFilterPolicyUseCase
import dev.citali.lunartune.innertube.ChartsApi
import moe.rukamori.archivetune.innertube.pages.ChartsPage
import javax.inject.Inject

@HiltViewModel
class ChartsViewModel
    @Inject
    constructor(
        private val loadAiContentFilterPolicy: LoadAiContentFilterPolicyUseCase,
        private val filterAiContent: FilterAiContentUseCase,
    ) : ViewModel() {
        private val _chartsPage = MutableStateFlow<ChartsPage?>(null)
        val chartsPage = _chartsPage.asStateFlow()

        private val _isLoading = MutableStateFlow(false)
        val isLoading = _isLoading.asStateFlow()

        private val _error = MutableStateFlow<String?>(null)
        val error = _error.asStateFlow()

        fun loadCharts() {
            viewModelScope.launch {
                _isLoading.value = true
                _error.value = null

                ChartsApi
                    .getChartsPage()
                    .onSuccess { page ->
                        _chartsPage.value = page.withoutAiChannels()
                    }.onFailure { e ->
                        _error.value = "Failed to load charts: ${e.message}"
                    }

                _isLoading.value = false
            }
        }

        fun loadMore() {
            viewModelScope.launch {
                _chartsPage.value?.continuation?.let { continuation ->
                    _isLoading.value = true
                    ChartsApi
                        .getChartsPage(continuation)
                        .onSuccess { newPage ->
                            val filteredNewSections = newPage.withoutAiChannels().sections
                            _chartsPage.value =
                                _chartsPage.value?.copy(
                                    sections = _chartsPage.value?.sections.orEmpty() + filteredNewSections,
                                    continuation = newPage.continuation,
                                )
                        }.onFailure { e ->
                            _error.value = "Failed to load more: ${e.message}"
                        }
                    _isLoading.value = false
                }
            }
        }

        /** Charts are a browse page like any other, so the AI channel list applies here too. */
        private suspend fun ChartsPage.withoutAiChannels(): ChartsPage {
            val policy = loadAiContentFilterPolicy()
            if (!policy.enabled) return this
            return copy(
                sections = sections.map { section -> section.copy(items = filterAiContent(section.items, policy)) },
            )
        }
    }
