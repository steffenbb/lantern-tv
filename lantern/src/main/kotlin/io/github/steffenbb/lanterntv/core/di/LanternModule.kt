package io.github.steffenbb.lanterntv.core.di

import android.content.Context
import io.github.steffenbb.lanterntv.core.LanternConfig
import io.github.steffenbb.lanterntv.core.data.BrowseMemory
import io.github.steffenbb.lanterntv.core.data.BrowseRepository
import io.github.steffenbb.lanterntv.core.data.FeedbackRepository
import io.github.steffenbb.lanterntv.core.data.GenresRepository
import io.github.steffenbb.lanterntv.core.data.LanternPreferences
import io.github.steffenbb.lanterntv.core.data.ImpressionReporter
import io.github.steffenbb.lanterntv.core.data.KeyValueStore
import io.github.steffenbb.lanterntv.core.data.PlaybackChoices
import io.github.steffenbb.lanterntv.core.data.SharedPreferencesStore
import io.github.steffenbb.lanterntv.core.data.TrackingRepository
import io.github.steffenbb.lanterntv.core.data.PageDiskCache
import io.github.steffenbb.lanterntv.core.data.PageRepository
import io.github.steffenbb.lanterntv.core.data.PersonRepository
import io.github.steffenbb.lanterntv.core.data.ProfileScopeTracker
import io.github.steffenbb.lanterntv.core.data.SearchRepository
import io.github.steffenbb.lanterntv.core.data.TitleRepository
import io.github.steffenbb.lanterntv.core.data.WhyRepository
import io.github.steffenbb.lanterntv.core.net.AuthApiTokenRefresher
import io.github.steffenbb.lanterntv.core.update.ApiUpdateSource
import io.github.steffenbb.lanterntv.core.update.AppUpdater
import io.github.steffenbb.lanterntv.core.update.InstalledApps
import io.github.steffenbb.lanterntv.core.update.PackageInstallerApkInstaller
import io.github.steffenbb.lanterntv.core.net.ClientInfoProvider
import io.github.steffenbb.lanterntv.core.net.LanternApi
import io.github.steffenbb.lanterntv.core.net.LanternAuthPlugin
import io.github.steffenbb.lanterntv.core.net.SiloClientInfoProvider
import io.github.steffenbb.lanterntv.core.net.SiloTokenRefresher
import io.github.steffenbb.lanterntv.core.ui.BrowseSource
import io.github.steffenbb.lanterntv.core.ui.LanternBrowseViewModel
import io.github.steffenbb.lanterntv.core.ui.LanternCatalogViewModel
import io.github.steffenbb.lanterntv.core.ui.LanternPageViewModel
import io.github.steffenbb.lanterntv.core.ui.LanternPersonViewModel
import io.github.steffenbb.lanterntv.core.ui.LanternRequestViewModel
import io.github.steffenbb.lanterntv.core.ui.LanternSearchViewModel
import io.github.steffenbb.lanterntv.core.ui.LanternTitleViewModel
import io.github.steffenbb.lanterntv.core.ui.LanternWhyViewModel
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.core.module.dsl.viewModel
import org.koin.core.qualifier.named
import org.koin.dsl.module
import org.siloserver.silo.network.TokenManager
import org.siloserver.silo.network.createPlatformHttpClient
import java.io.File

private val LanternScope = named("lanternScope")
private val LanternClient = named("lanternHttpClient")

/**
 * Lantern's browsing core. Needs Silo's [TokenManager], `AuthApi` and
 * (optionally) `DeviceMetadataProvider` from the shared modules.
 *
 * View models take their arguments as parameters:
 * `koinViewModel<LanternPageViewModel> { parametersOf("home") }`,
 * `koinViewModel<LanternBrowseViewModel> { parametersOf(rowId, page) }` (page may be null),
 * `koinViewModel<LanternTitleViewModel> { parametersOf(contentId) }`,
 * `koinViewModel<LanternWhyViewModel> { parametersOf(contentId) }`,
 * `koinViewModel<LanternSearchViewModel>()`,
 * `koinViewModel<LanternCatalogViewModel> { parametersOf("movie", genre) }` (genre may be null),
 * `koinViewModel<LanternPersonViewModel> { parametersOf(tmdbPersonId) }`,
 * `koinViewModel<LanternRequestViewModel> { parametersOf("movie", tmdbId) }` ("tv" for series).
 *
 * "Se alle" grids get the session's [BrowseMemory], so sort and filters are
 * remembered per row kind.
 */
val lanternModule = module {
    includes(lanternDiscoveryModule, io.github.steffenbb.lanterntv.core.extras.lanternExtrasModule)
    single(LanternScope) { CoroutineScope(SupervisorJob() + Dispatchers.Default) }
    single { LanternConfig() }
    single<ClientInfoProvider> { SiloClientInfoProvider(getOrNull()) }
    single<SiloTokenRefresher> { AuthApiTokenRefresher(get()) }
    single(LanternClient) {
        val tokenManager = get<TokenManager>()
        val refresher = get<SiloTokenRefresher>()
        val clientInfo = get<ClientInfoProvider>()
        createPlatformHttpClient().config {
            expectSuccess = false
            install(HttpTimeout) {
                connectTimeoutMillis = 10_000
                // A page's first build of the day can take a minute upstream.
                requestTimeoutMillis = 90_000
                // OkHttp's own read timeout (10 s by default) would cut that build off.
                socketTimeoutMillis = 90_000
            }
            install(LanternAuthPlugin) {
                this.tokenManager = tokenManager
                this.refresher = refresher
                this.clientInfo = clientInfo
            }
        }
    }
    single { LanternApi(get<HttpClient>(LanternClient), get<LanternConfig>().baseUrl) }
    single { ProfileScopeTracker.from(get(), get(LanternScope)) }
    single { PageDiskCache(File(get<Context>().filesDir, "lantern/pages")) }
    single { PageRepository(get(), get(), get(), get(), get(LanternScope)) }
    single { BrowseRepository(get(), get()) }
    single { TitleRepository(get(), get(), get()) }
    single { GenresRepository(get(), get(), get()) }
    single { PersonRepository(get(), get(), get()) }
    single { BrowseMemory(get()) }
    single { WhyRepository(get(), get(), get()) }
    single { SearchRepository(get(), get()) }
    single { FeedbackRepository(get(), get(), get(), get(), get(), get(LanternScope)) }
    single { ImpressionReporter(get(), get(LanternScope), profile = get()) }
    single<KeyValueStore> {
        SharedPreferencesStore(get<Context>().getSharedPreferences("lantern", Context.MODE_PRIVATE))
    }
    single { LanternPreferences(get()) }
    // The in-app updater (docs/lantern/releases.md); the screens start it.
    single {
        val context = get<Context>()
        AppUpdater(
            source = ApiUpdateSource(get()),
            installer = PackageInstallerApkInstaller(context),
            store = get(),
            app = InstalledApps.from(context),
            scope = get(LanternScope),
        )
    }
    single { PlaybackChoices(get(), get()) }
    // "Titelmelodier": the title pages' theme player (docs/lantern/trailers-and-themes.md).
    single { io.github.steffenbb.lanterntv.core.media.LanternThemeSongs(get(), get(), get(), get()) }
    single { TrackingRepository(get(), get(), get(), get(), get(), get(), discovery = get(), extras = get()) }

    viewModel { params ->
        val pageId = params.get<String>()
        // Hjem drawn: the updater reports this build as good (docs/lantern/releases.md),
        // and crashes since the last time go to lantern-tv-api (HygCrashes).
        val onHomeLoaded: (() -> Unit)? = if (pageId == LanternPageViewModel.HOME) {
            val updater = getOrNull<AppUpdater>()
            val context = getOrNull<android.content.Context>()
            val api = get<io.github.steffenbb.lanterntv.core.net.LanternApi>()
            val scope = get<kotlinx.coroutines.CoroutineScope>(LanternScope);
            {
                updater?.onHomeLoaded()
                if (context != null) scope.launch(kotlinx.coroutines.Dispatchers.IO) { io.github.steffenbb.lanterntv.core.diag.HygCrashes.sendPending(context, api) }
            }
        } else {
            null
        }
        LanternPageViewModel(pageId, get(), get(), get(), get(), get(), onHomeLoaded)
    }
    viewModel { params ->
        LanternBrowseViewModel(
            BrowseSource.PageRow(params.get<String>(0), params.values.getOrNull(1) as String?),
            get(), get(), get(), get<BrowseMemory>(),
        )
    }
    viewModel { params ->
        LanternCatalogViewModel(params.get<String>(0), params.values.getOrNull(1) as String?, get(), get(), get(), get(), get<BrowseMemory>())
    }
    viewModel { params -> LanternPersonViewModel(params.get(), get(), get(), get()) }
    viewModel { params -> LanternTitleViewModel(params.get(), get(), get(), get(), get(), get(), get(), getOrNull(), getOrNull()) }
    viewModel { params -> LanternWhyViewModel(params.get(), get()) }
    viewModel { params -> LanternRequestViewModel(params.get<String>(0), params.get<Int>(1), get()) }
    viewModel { LanternSearchViewModel(get(), get(), get(), get()) }
}
