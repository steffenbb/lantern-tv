package org.siloserver.silo.tv.ui.shell

// Lantern glue: the rail shell around the Lantern pages. TvAppNavigation
// wraps the forked TvMainShell in [LanternTvShellHost] (one call site), and
// the host no longer shows it: no "Flere funktioner", no fallback to Silo's
// own home. A page that cannot load retries in place ("Prøv igen");
// Indstillinger and Skift profil in the profile menu are the app's own.

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.steffenbb.lanterntv.tv.LocalLanternTvNavigator
import io.github.steffenbb.lanterntv.tv.common.LanternTvShell
import io.github.steffenbb.lanterntv.tv.common.RailDestination
import io.github.steffenbb.lanterntv.tv.page.LanternTvPage
import org.koin.compose.koinInject
import org.siloserver.silo.repository.ProfileRepository
import org.siloserver.silo.tv.ui.navigation.ProvideLanternTv

/**
 * Shows Lantern's rail shell. [classic] (the forked shell) is never drawn
 * any more: it was the way into Silo's own pages ("Flere funktioner") and
 * the fallback when lantern-tv-api could not be reached, which stuck once
 * taken. The pages now say what failed and retry in place. [classicFirst]
 * (back from managing servers in settings) opens the settings again.
 */
@Composable
@Suppress("UNUSED_PARAMETER")
internal fun LanternTvShellHost(classicFirst: Boolean = false, classic: @Composable () -> Unit) {
    val context = LocalContext.current
    val profiles: ProfileRepository = koinInject()
    val profileName by produceState("", profiles) {
        value = runCatching { profiles.getActiveProfile()?.name }.getOrNull().orEmpty()
    }
    var selected by rememberSaveable { mutableStateOf(RailDestination.Home) }
    val tabs = rememberSaveableStateHolder()
    // The phone remote's Hjem and Søg (and its typing, which opens Søg).
    LaunchedEffect(Unit) {
        org.siloserver.silo.tv.cast.LanternTvRemoteShell.destinations.collect { dest ->
            selected = dest
            org.siloserver.silo.tv.cast.LanternTvRemoteShell.clearDestination()
        }
    }
    LaunchedEffect(selected) { org.siloserver.silo.tv.cast.LanternTvRemoteShell.railShown(selected) }
    ProvideLanternTv {
        val navigator = LocalLanternTvNavigator.current
        val calm = io.github.steffenbb.lanterntv.tv.calm.LocalLanternMotion.current.calm
        LanternTvShell(
            selected = selected,
            onSelect = { dest ->
                if (dest == RailDestination.MyList) navigator.openMyList() else selected = dest
            },
            profileName = profileName,
            onSettings = navigator::openSettings,
            onSwitchProfile = navigator::switchProfile,
            onExit = { context.findActivity()?.finish() },
        ) {
            Crossfade(selected, animationSpec = tween(if (calm) 0 else 180), label = "tab") { dest ->
                tabs.SaveableStateProvider(dest.name) {
                    when (dest) {
                        RailDestination.Home -> LanternTvPage(pageId = "home", handleBack = true)
                        RailDestination.Movies -> LanternTvPage("movie", handleBack = true)
                        RailDestination.Series -> LanternTvPage("tv", handleBack = true)
                        // "Nyt og kommende": rows only, no hero; the page starts on its first row.
                        RailDestination.NewAndComing -> LanternTvPage("new", handleBack = true)
                        RailDestination.Search -> LanternTvSearchBody(topInset = 0.dp, entryFocusRequester = null)
                        RailDestination.MyList -> Unit
                    }
                }
            }
        }
    }
}

private fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
