package io.github.steffenbb.lanterntv.core.di

import io.github.steffenbb.lanterntv.core.data.DiscoveryRepository
import io.github.steffenbb.lanterntv.core.data.FinishedTitles
import io.github.steffenbb.lanterntv.core.data.LiveRefresh
import io.github.steffenbb.lanterntv.core.data.PrefsRecentSearchStore
import io.github.steffenbb.lanterntv.core.data.RecentSearchStore
import io.github.steffenbb.lanterntv.core.data.RecentSearches
import io.github.steffenbb.lanterntv.core.data.SocialRepository
import io.github.steffenbb.lanterntv.core.ui.LanternFriendViewModel
import io.github.steffenbb.lanterntv.core.ui.LanternFriendsViewModel
import io.github.steffenbb.lanterntv.core.ui.LanternListEditorViewModel
import io.github.steffenbb.lanterntv.core.ui.FinishPrompt
import io.github.steffenbb.lanterntv.core.ui.LanternBrandViewModel
import io.github.steffenbb.lanterntv.core.ui.LanternListBrowseViewModel
import io.github.steffenbb.lanterntv.core.ui.LanternCalendarViewModel
import io.github.steffenbb.lanterntv.core.ui.LanternCollectionViewModel
import io.github.steffenbb.lanterntv.core.ui.LanternListsViewModel
import io.github.steffenbb.lanterntv.core.ui.LanternSurpriseViewModel
import kotlinx.coroutines.CoroutineScope
import org.koin.core.module.dsl.viewModel
import org.koin.core.qualifier.named
import org.koin.dsl.module
import org.siloserver.silo.repository.HomeRealtimeCoordinator

/**
 * Browsing and discovery (wave contract): brand and film series pages, lists,
 * calendar, "Overrask mig", recent searches and live refresh.
 *
 * `koinViewModel<LanternBrandViewModel> { parametersOf(brandId) }`,
 * `koinViewModel<LanternCollectionViewModel> { parametersOf(collectionId) }`,
 * `koinViewModel<LanternListBrowseViewModel> { parametersOf(listId) }`,
 * `koinViewModel<LanternListsViewModel>()`, `koinViewModel<LanternCalendarViewModel>()`,
 * `koinViewModel<LanternSurpriseViewModel> { parametersOf(type) }` (type may be null).
 */
val lanternDiscoveryModule = module {
    single { DiscoveryRepository(get(), get()) }
    single { FinishedTitles(get()) }
    single<RecentSearchStore> { PrefsRecentSearchStore(get()) }
    single { RecentSearches(get(), get()) }
    // Not at start: the first Lantern page starts it (ensureStarted), after the profile is picked.
    single {
        val userItems = getOrNull<org.siloserver.silo.repository.port.UserItemStatePort>()
        LiveRefresh(
            get(), get(), get(), get<CoroutineScope>(named("lanternScope")),
            localProgress = userItems?.let { port ->
                { id: String ->
                    port.localPlaybackProgress(id, includeSent = true)
                        ?.let { it.positionSeconds.toLong() to it.durationSeconds?.toLong() }
                }
            },
            signals = { getOrNull<HomeRealtimeCoordinator>()?.refreshSignals },
        )
    }
    single { FinishPrompt(get(), get(), get(), get(), get<CoroutineScope>(named("lanternScope"))) }
    single { io.github.steffenbb.lanterntv.core.ui.TasteTestPrompt(get(), get(), get(), get<CoroutineScope>(named("lanternScope"))) }
    single { io.github.steffenbb.lanterntv.core.ui.SessionIntent(get()) }
    single { io.github.steffenbb.lanterntv.core.ui.SessionPivot(get(), get(), profile = get()) }

    viewModel { params -> LanternBrandViewModel(params.get(), get(), get(), get()) }
    viewModel { params -> LanternCollectionViewModel(params.get(), get(), get(), get()) }
    viewModel { params -> LanternListBrowseViewModel(params.get(), get(), get(), get()) }
    viewModel { LanternListsViewModel(get(), getOrNull()) }
    // The list editor and the friends hub
    single { SocialRepository(get(), get(), get(), get()) }
    viewModel { params -> LanternListEditorViewModel(params.get(), get(), get()) }
    viewModel { LanternFriendsViewModel(get()) }
    viewModel { params -> LanternFriendViewModel(params.get(), get()) }
    viewModel { LanternCalendarViewModel(get()) }
    viewModel { params ->
        LanternSurpriseViewModel(
            get(),
            params.values.getOrNull(0) as? String,
            get(),
            params.values.getOrNull(1) as? Int,
        )
    }
}
