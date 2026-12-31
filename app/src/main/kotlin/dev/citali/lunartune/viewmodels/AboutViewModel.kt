/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * © 2026 ΛLΞX JΛMΞS — github.com/AlexJamesHQ (fork modifications, GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.viewmodels

import dev.citali.lunartune.about.Owner
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import dev.citali.lunartune.BuildConfig
import dev.citali.lunartune.R
import dev.citali.lunartune.about.AboutContributor
import dev.citali.lunartune.about.AboutContributorCollection
import dev.citali.lunartune.about.AboutDependencyLicense
import dev.citali.lunartune.about.AboutDependencyLicenseCollection
import dev.citali.lunartune.about.FetchAboutContributorsUseCase
import dev.citali.lunartune.about.FetchAboutDependencyLicensesUseCase
import dev.citali.lunartune.currentBuildHash
import javax.inject.Inject

sealed interface AboutScreenState {
    data object Loading : AboutScreenState

    data class Success(
        val model: AboutUiModel,
    ) : AboutScreenState

    data object Empty : AboutScreenState

    data class Error(
        @StringRes val messageResId: Int,
    ) : AboutScreenState
}

@Immutable
data class AboutUiModel(
    @StringRes val appNameResId: Int,
    val versionName: String,
    val buildHash: String?,
    val buildVariant: String,
    val primaryLinks: AboutLinkCollection,
    val leadDeveloper: TeamMember,
    val credits: TeamMemberCollection,
    val collaborators: TeamMemberCollection,
    val contributorsState: AboutContributorsUiState,
    val contributorsReadMoreUrl: String,
    val activeDialog: AboutDialog,
    val dependencyLicensesState: AboutDependencyLicensesUiState,
)

@Immutable
data class TeamMember(
    val avatarUrl: String,
    val name: String,
    @StringRes val positionResId: Int,
    val profileUrl: String?,
    val links: AboutLinkCollection,
    /**
     * A packaged portrait, for an entry that is a project rather than a person and so has no
     * avatar to fetch. Drawn when [avatarUrl] is blank: a remote picture cannot be assumed to
     * exist for every name in this list, and a packaged one avoids a grey circle.
     */
    @DrawableRes val avatarResId: Int? = null,
)

@Immutable
data class TeamMemberCollection private constructor(
    private val values: List<TeamMember>,
) {
    val size: Int get() = values.size

    operator fun get(index: Int): TeamMember = values[index]

    companion object {
        fun of(vararg values: TeamMember): TeamMemberCollection = TeamMemberCollection(values.toList())
    }
}

@Immutable
data class AboutLinkUiModel(
    val id: String,
    @DrawableRes val iconResId: Int,
    @StringRes val labelResId: Int,
    val url: String,
)

@Immutable
data class AboutLinkCollection private constructor(
    private val values: List<AboutLinkUiModel>,
) {
    val size: Int get() = values.size

    operator fun get(index: Int): AboutLinkUiModel = values[index]

    fun forEach(action: (AboutLinkUiModel) -> Unit) {
        values.forEach(action)
    }

    companion object {
        val Empty = AboutLinkCollection(emptyList())

        fun of(vararg values: AboutLinkUiModel): AboutLinkCollection = AboutLinkCollection(values.toList())
    }
}

sealed interface AboutContributorsUiState {
    data object Loading : AboutContributorsUiState

    data class Success(
        val contributors: AboutContributorUiCollection,
    ) : AboutContributorsUiState

    data object Empty : AboutContributorsUiState

    data class Error(
        @StringRes val messageResId: Int,
    ) : AboutContributorsUiState
}

enum class AboutDialog {
    NONE,
    DEPENDENCY_LICENSES,
}

sealed interface AboutDependencyLicensesUiState {
    data object Loading : AboutDependencyLicensesUiState

    data class Success(
        val licenses: AboutDependencyLicenseUiCollection,
    ) : AboutDependencyLicensesUiState

    data object Empty : AboutDependencyLicensesUiState

    data class Error(
        @StringRes val messageResId: Int,
    ) : AboutDependencyLicensesUiState
}

@Immutable
data class AboutDependencyLicenseUiModel(
    val name: String,
    val version: String?,
    val licenses: String?,
)

@Immutable
data class AboutDependencyLicenseUiCollection private constructor(
    private val values: List<AboutDependencyLicenseUiModel>,
) {
    val size: Int get() = values.size
    val isEmpty: Boolean get() = values.isEmpty()

    operator fun get(index: Int): AboutDependencyLicenseUiModel = values[index]

    companion object {
        fun from(values: List<AboutDependencyLicenseUiModel>): AboutDependencyLicenseUiCollection =
            AboutDependencyLicenseUiCollection(values.toList())
    }
}

@Immutable
data class AboutContributorUiModel(
    val login: String,
    val avatarUrl: String,
    val profileUrl: String,
)

@Immutable
data class AboutContributorUiCollection private constructor(
    private val values: List<AboutContributorUiModel>,
) {
    val size: Int get() = values.size
    val isEmpty: Boolean get() = values.isEmpty()

    operator fun get(index: Int): AboutContributorUiModel = values[index]

    fun forEach(action: (AboutContributorUiModel) -> Unit) {
        values.forEach(action)
    }

    companion object {
        val Empty = AboutContributorUiCollection(emptyList())

        fun from(values: List<AboutContributorUiModel>): AboutContributorUiCollection = AboutContributorUiCollection(values.toList())
    }
}

sealed interface AboutScreenEffect {
    data class OpenUri(
        val uri: String,
    ) : AboutScreenEffect
}

@HiltViewModel
class AboutViewModel
    @Inject
    constructor(
        private val fetchAboutContributors: FetchAboutContributorsUseCase,
        private val fetchDependencyLicenses: FetchAboutDependencyLicensesUseCase,
    ) : ViewModel() {
        private val _state = MutableStateFlow<AboutScreenState>(AboutScreenState.Loading)
        val state: StateFlow<AboutScreenState> = _state.asStateFlow()

        private val _effects = MutableSharedFlow<AboutScreenEffect>(extraBufferCapacity = 1)
        val effects = _effects.asSharedFlow()

        private var contributorsJob: Job? = null
        private var dependencyLicensesJob: Job? = null
        private var contributorsState: AboutContributorsUiState = AboutContributorsUiState.Loading
        private var dependencyLicensesState: AboutDependencyLicensesUiState = AboutDependencyLicensesUiState.Loading
        private var activeDialog = AboutDialog.NONE

        init {
            updateState()
        }

        fun retryContributors() {
            loadContributors(force = true)
        }

        fun openDependencyLicenses() {
            activeDialog = AboutDialog.DEPENDENCY_LICENSES
            updateState()
            loadDependencyLicenses()
        }

        fun dismissDialog() {
            activeDialog = AboutDialog.NONE
            updateState()
        }

        fun retryDependencyLicenses() {
            loadDependencyLicenses(force = true)
        }

        fun openUri(uri: String) {
            if (uri.isBlank()) return
            _effects.tryEmit(AboutScreenEffect.OpenUri(uri))
        }

        private fun loadContributors(force: Boolean = false) {
            if (!force && contributorsJob?.isActive == true) return
            contributorsJob?.cancel()
            contributorsState = AboutContributorsUiState.Loading
            updateState()
            contributorsJob =
                viewModelScope.launch(Dispatchers.IO) {
                    contributorsState =
                        try {
                            fetchAboutContributors()
                                .fold(
                                    onSuccess = { contributors ->
                                        val contributorUiModels =
                                            contributors
                                                .take(MaxDisplayedContributors)
                                                .toUiCollection()
                                        if (contributorUiModels.isEmpty) {
                                            AboutContributorsUiState.Empty
                                        } else {
                                            AboutContributorsUiState.Success(contributorUiModels)
                                        }
                                    },
                                    onFailure = {
                                        AboutContributorsUiState.Error(R.string.error_unknown)
                                    },
                                )
                        } catch (throwable: Throwable) {
                            if (throwable is CancellationException) throw throwable
                            AboutContributorsUiState.Error(R.string.error_unknown)
                        }
                    updateState()
                }
        }

        private fun loadDependencyLicenses(force: Boolean = false) {
            if (!force && dependencyLicensesJob?.isActive == true) return
            if (!force && dependencyLicensesState is AboutDependencyLicensesUiState.Success) return
            dependencyLicensesJob?.cancel()
            dependencyLicensesState = AboutDependencyLicensesUiState.Loading
            updateState()
            dependencyLicensesJob =
                viewModelScope.launch(Dispatchers.IO) {
                    dependencyLicensesState =
                        try {
                            fetchDependencyLicenses()
                                .fold(
                                    onSuccess = { licenses ->
                                        val licenseUiModels = licenses.toUiCollection()
                                        if (licenseUiModels.isEmpty) {
                                            AboutDependencyLicensesUiState.Empty
                                        } else {
                                            AboutDependencyLicensesUiState.Success(licenseUiModels)
                                        }
                                    },
                                    onFailure = {
                                        AboutDependencyLicensesUiState.Error(R.string.error_unknown)
                                    },
                                )
                        } catch (throwable: Throwable) {
                            if (throwable is CancellationException) throw throwable
                            AboutDependencyLicensesUiState.Error(R.string.error_unknown)
                        }
                    updateState()
                }
        }

        private fun updateState() {
            _state.value = AboutScreenState.Success(buildUiModel())
        }

        private fun buildUiModel(): AboutUiModel =
            AboutUiModel(
                appNameResId = R.string.app_name,
                versionName = BuildConfig.VERSION_NAME,
                // A stable release is named by its version and its variant: the commit hash is a
                // build address nobody installing from the releases page needs to read.
                buildHash = null,
                buildVariant = if (BuildConfig.DEBUG) DebugBuildBadge else BuildConfig.ARCHITECTURE.uppercase(),
                primaryLinks =
                    AboutLinkCollection.of(
                        AboutLinkUiModel(
                            id = "github",
                            iconResId = R.drawable.github,
                            labelResId = R.string.about_content_desc_github,
                            url = "https://github.com/AlexJamesHQ/Apple-Music",
                        ),
                        AboutLinkUiModel(
                            id = "website",
                            iconResId = R.drawable.website,
                            labelResId = R.string.about_content_desc_website,
                            url = "https://alexjameshq.github.io/Apple-Music/",
                        ),
                        // Straight to the issue templates, so anything broken can be reported
                        // with one tap instead of "find the GitHub page first".
                        AboutLinkUiModel(
                            id = "support",
                            iconResId = R.drawable.support,
                            labelResId = R.string.about_content_desc_support,
                            url = "${Owner.RepositoryUrl}/issues/new/choose",
                        ),
                    ),
                leadDeveloper =
                    TeamMember(
                        avatarUrl = Owner.AvatarUrl,
                        name = OwnerDisplayName,
                        positionResId = R.string.about_position_lead_dev,
                        profileUrl = OwnerProfileUrl,
                        links = AboutLinkCollection.Empty,
                    ),
                credits = TeamMemberCollection.of(),
                // The Team section lives off this list; leaving it empty is why About showed a
                // "Team" header with nothing under it. The maintainer plus the upstream project
                // this fork is built on - nothing else is credited as a developer.
                collaborators =
                    TeamMemberCollection.of(
                        TeamMember(
                            avatarUrl = Owner.AvatarUrl,
                            name = OwnerDisplayName,
                            positionResId = R.string.about_position_maintainer,
                            profileUrl = OwnerProfileUrl,
                            links = AboutLinkCollection.Empty,
                        ),
                        TeamMember(
                            avatarUrl = ForkBaseAvatarUrl,
                            name = ForkBaseName,
                            positionResId = R.string.about_position_applemusic_base,
                            profileUrl = ForkBaseUrl,
                            links = AboutLinkCollection.Empty,
                        ),
                        TeamMember(
                            avatarUrl = UpstreamProjectAvatarUrl,
                            name = UpstreamProjectName,
                            positionResId = R.string.about_position_original,
                            profileUrl = UpstreamProjectUrl,
                            links = AboutLinkCollection.Empty,
                        ),
                    ),
                contributorsState = contributorsState,
                contributorsReadMoreUrl = ContributorsReadMoreUrl,
                activeDialog = activeDialog,
                dependencyLicensesState = dependencyLicensesState,
            )

        private fun AboutContributorCollection.toUiCollection(): AboutContributorUiCollection {
            val contributors = ArrayList<AboutContributorUiModel>(MaxDisplayedContributors)
            forEach { contributor ->
                contributors.add(contributor.toUiModel())
            }
            return AboutContributorUiCollection.from(contributors)
        }

        private fun AboutContributor.toUiModel(): AboutContributorUiModel =
            AboutContributorUiModel(
                login = login,
                avatarUrl = avatarUrl,
                profileUrl = profileUrl,
            )

        private fun AboutDependencyLicenseCollection.toUiCollection(): AboutDependencyLicenseUiCollection {
            val licenses = ArrayList<AboutDependencyLicenseUiModel>(size)
            for (index in 0 until size) {
                licenses.add(this[index].toUiModel())
            }
            return AboutDependencyLicenseUiCollection.from(licenses)
        }

        private fun AboutDependencyLicense.toUiModel(): AboutDependencyLicenseUiModel =
            AboutDependencyLicenseUiModel(
                name = name,
                version = version,
                licenses = licenses,
            )

        private companion object {
            /**
             * Shown as "Lead Developer" on the About screen. Single source of truth: edit it
             * here (or run tools/set-owner.sh "Your Name") and the whole screen follows.
             */
            val OwnerDisplayName: String = Owner.Name

            /** The project this fork is built on, credited as the base framework. */
            const val UpstreamProjectName: String = "ArchiveTune"

            const val UpstreamProjectUrl: String = "https://github.com/rukamori/ArchiveTune"

            /** The Apple-Music fork this one descends from. */
            const val ForkBaseName: String = "cognitiveshadows03"

            const val ForkBaseUrl: String = "https://github.com/cognitiveshadows03"

            const val ForkBaseAvatarUrl: String = "https://avatars.githubusercontent.com/cognitiveshadows03?size=256"

            const val UpstreamProjectAvatarUrl: String = "https://avatars.githubusercontent.com/rukamori?size=256"

            /** Optional profile link for the lead developer row; null hides the link. */
            val OwnerProfileUrl: String? = Owner.ProfileUrl

            const val MaxDisplayedContributors = 20
            const val DebugBuildBadge = "DEBUG"
            val ContributorsReadMoreUrl: String =
                "${Owner.RepositoryUrl}/graphs/contributors"
        }
    }
