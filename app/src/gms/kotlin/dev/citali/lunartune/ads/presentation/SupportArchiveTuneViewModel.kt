/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * © 2026 ΛLΞX JΛMΞS — github.com/AlexJamesHQ (fork modifications, GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.ads.presentation

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import dev.citali.lunartune.ads.domain.OpenSupportPageUseCase
import dev.citali.lunartune.ads.domain.SupportPageOpenResult
import javax.inject.Inject

internal sealed interface SupportAppleMusicScreenState {
    @Immutable
    data object Loading : SupportAppleMusicScreenState

    @Immutable
    data object Success : SupportAppleMusicScreenState

    @Immutable
    data object Empty : SupportAppleMusicScreenState

    @Immutable
    data class Error(
        val reason: SupportAppleMusicError,
    ) : SupportAppleMusicScreenState
}

internal enum class SupportAppleMusicError {
    PageUnavailable,
}

internal enum class SupportAppleMusicUiEvent {
    OpenFailed,
}

@HiltViewModel
internal class SupportAppleMusicViewModel
    @Inject
    constructor(
        private val openSupportPage: OpenSupportPageUseCase,
    ) : ViewModel() {
        private val _screenState =
            MutableStateFlow<SupportAppleMusicScreenState>(SupportAppleMusicScreenState.Success)
        val screenState: StateFlow<SupportAppleMusicScreenState> = _screenState.asStateFlow()

        private val eventChannel = Channel<SupportAppleMusicUiEvent>(Channel.BUFFERED)
        val events = eventChannel.receiveAsFlow()

        fun onSupportAppleMusicClick() {
            if (_screenState.value is SupportAppleMusicScreenState.Loading) return
            _screenState.value = SupportAppleMusicScreenState.Loading
            when (openSupportPage()) {
                SupportPageOpenResult.Opened -> {
                    _screenState.value = SupportAppleMusicScreenState.Success
                }

                SupportPageOpenResult.Unavailable -> {
                    _screenState.value =
                        SupportAppleMusicScreenState.Error(SupportAppleMusicError.PageUnavailable)
                    eventChannel.trySend(SupportAppleMusicUiEvent.OpenFailed)
                }
            }
        }
    }
