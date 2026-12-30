package org.siloserver.silo.tv.ui.navigation

// Lantern glue for wave 4: the "Dit år" / "Din måned" route and the app's
// own deep links (`silo://lantern/title/<id>` from the screensaver and the
// launcher's Watch Next and preview channel).

import android.net.Uri
import androidx.compose.runtime.CompositionLocalProvider
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import io.github.steffenbb.lanterntv.tv.extras.LanternTvWrapupScreen

internal object LanternTvExtrasRoutes {
    const val ARG_YEAR = "year"
    const val ARG_MONTH = "month"
    const val WRAPUP = "lantern_wrapup/{$ARG_YEAR}?$ARG_MONTH={$ARG_MONTH}"

    fun wrapup(year: Int, month: Int?) = "lantern_wrapup/$year" + (month?.let { "?$ARG_MONTH=$it" } ?: "")

    /** The route a `silo://lantern/…` link opens, or null when it is not one. */
    fun forLink(host: String?, segments: List<String>): String? {
        if (host != HOST) return null
        return when (segments.firstOrNull()) {
            "title" -> segments.getOrNull(1)?.takeIf { it.isNotBlank() }?.let { LanternTvRoutes.title(it) }
            "wrapup" -> segments.getOrNull(1)?.toIntOrNull()?.let { wrapup(it, segments.getOrNull(2)?.toIntOrNull()) }
            else -> null
        }
    }

    const val HOST = "lantern"
}

/** Opens a `silo://lantern/…` link; true when it was one (and is spent). */
internal fun NavHostController.openLanternTvLink(uri: Uri): Boolean {
    if (uri.host != LanternTvExtrasRoutes.HOST) return false
    LanternTvExtrasRoutes.forLink(uri.host, uri.pathSegments)?.let { route ->
        runCatching { navigate(route) { launchSingleTop = true } }
    }
    return true
}

internal fun NavGraphBuilder.lanternTvExtrasDestinations(navController: NavHostController) {
    composable(
        route = LanternTvExtrasRoutes.WRAPUP,
        arguments = listOf(
            navArgument(LanternTvExtrasRoutes.ARG_YEAR) { type = NavType.IntType },
            navArgument(LanternTvExtrasRoutes.ARG_MONTH) {
                type = NavType.IntType
                defaultValue = 0
            },
        ),
    ) { entry ->
        val year = entry.arguments?.getInt(LanternTvExtrasRoutes.ARG_YEAR) ?: 0
        val month = entry.arguments?.getInt(LanternTvExtrasRoutes.ARG_MONTH)?.takeIf { it in 1..12 }
        CompositionLocalProvider(LocalLanternOuterNav provides navController) {
            ProvideLanternTv { LanternTvWrapupScreen(year, month) }
        }
    }
}
