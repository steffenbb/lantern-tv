package org.siloserver.silo.android.lantern

// Lantern glue for the discovery pages (studio/network pages, film series,
// "Mine lister", one list and the full calendar), kept apart from LanternPhoneGlue: routes
// added to AppNavigation's NavHost, and the PhoneDiscoveryRouter the
// Lantern navigator's openBrand/openCollection/openList/openLists use.

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import io.github.steffenbb.lanterntv.phone.PhoneDiscoveryRouter
import io.github.steffenbb.lanterntv.phone.calendar.LanternPhoneCalendar
import io.github.steffenbb.lanterntv.phone.discovery.LanternPhoneBrand
import io.github.steffenbb.lanterntv.phone.discovery.LanternPhoneCollection
import io.github.steffenbb.lanterntv.phone.discovery.LanternPhoneLists
import io.github.steffenbb.lanterntv.phone.social.LanternPhoneFriend
import io.github.steffenbb.lanterntv.phone.social.LanternPhoneFriends
import io.github.steffenbb.lanterntv.phone.social.LanternPhoneListPage
import io.github.steffenbb.lanterntv.phone.ui.LanternPhoneHost
import java.lang.ref.WeakReference
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

internal object LanternPhoneDiscoveryRoutes {
    const val BRAND = "lantern_brand/{id}"
    const val COLLECTION = "lantern_collection/{id}"
    const val LIST = "lantern_list/{id}"
    const val LISTS = "lantern_lists"
    const val MY_LIST = "lantern_my_list"
    const val CALENDAR = "lantern_calendar"
    const val FRIENDS = "lantern_friends"
    const val FRIEND = "lantern_friend/{id}"
    const val WRAPUP = "lantern_wrapup/{year}?month={month}"

    fun brand(id: String) = "lantern_brand/${id.encode()}"
    fun collection(id: String) = "lantern_collection/${id.encode()}"
    fun list(id: String) = "lantern_list/${id.encode()}"
    fun friend(username: String) = "lantern_friend/${username.encode()}"
    fun wrapup(year: Int, month: Int?) = "lantern_wrapup/$year" + (month?.let { "?month=$it" } ?: "")

    private fun String.encode(): String = URLEncoder.encode(this, StandardCharsets.UTF_8.name()).replace("+", "%20")
}

/**
 * Adds the discovery routes to [graph] and points [PhoneDiscoveryRouter] at
 * [navController] (held weakly: the activity owns it).
 */
fun lanternPhoneDiscoveryDestinations(graph: NavGraphBuilder, navController: NavHostController) = with(graph) {
    val nav = WeakReference(navController)
    PhoneDiscoveryRouter.navigate = { target ->
        val route = when (target) {
            is PhoneDiscoveryRouter.Target.Brand -> LanternPhoneDiscoveryRoutes.brand(target.id)
            is PhoneDiscoveryRouter.Target.Collection -> LanternPhoneDiscoveryRoutes.collection(target.id)
            is PhoneDiscoveryRouter.Target.List -> LanternPhoneDiscoveryRoutes.list(target.id)
            PhoneDiscoveryRouter.Target.Lists -> LanternPhoneDiscoveryRoutes.LISTS
            PhoneDiscoveryRouter.Target.MyList -> LanternPhoneDiscoveryRoutes.MY_LIST
            PhoneDiscoveryRouter.Target.Calendar -> LanternPhoneDiscoveryRoutes.CALENDAR
            PhoneDiscoveryRouter.Target.Friends -> LanternPhoneDiscoveryRoutes.FRIENDS
            is PhoneDiscoveryRouter.Target.Friend -> LanternPhoneDiscoveryRoutes.friend(target.username)
            is PhoneDiscoveryRouter.Target.Wrapup -> LanternPhoneDiscoveryRoutes.wrapup(target.year, target.month)
            is PhoneDiscoveryRouter.Target.Person -> LanternPhoneRoutes.person(target.id)
        }
        nav.get()?.navigate(route) { launchSingleTop = true }
    }
    composable(LanternPhoneDiscoveryRoutes.BRAND, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
        val id = entry.arguments?.getString("id").orEmpty()
        DiscoveryStandalone(navController) { inset -> LanternPhoneBrand(id, bottomInset = inset) }
    }
    composable(LanternPhoneDiscoveryRoutes.COLLECTION, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
        val id = entry.arguments?.getString("id").orEmpty()
        DiscoveryStandalone(navController) { inset -> LanternPhoneCollection(id, bottomInset = inset) }
    }
    composable(LanternPhoneDiscoveryRoutes.LIST, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
        val id = entry.arguments?.getString("id").orEmpty()
        // The list with its editor (owner and collaborators); a friend's list reads only
        DiscoveryStandalone(navController) { inset -> LanternPhoneListPage(id, bottomInset = inset) }
    }
    // Min liste from Min side: newest on the list first.
    composable(LanternPhoneDiscoveryRoutes.MY_LIST) {
        DiscoveryStandalone(navController) { inset -> io.github.steffenbb.lanterntv.phone.browse.LanternPhoneMyList(bottomInset = inset) }
    }
    composable(LanternPhoneDiscoveryRoutes.LISTS) {
        DiscoveryStandalone(navController) { inset -> LanternPhoneLists(bottomInset = inset) }
    }
    // "Venner" from Min side, and a friend's page from it.
    composable(LanternPhoneDiscoveryRoutes.FRIENDS) {
        DiscoveryStandalone(navController) { inset -> LanternPhoneFriends(bottomInset = inset) }
    }
    composable(LanternPhoneDiscoveryRoutes.FRIEND, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
        val username = entry.arguments?.getString("id").orEmpty()
        DiscoveryStandalone(navController) { inset -> LanternPhoneFriend(username, bottomInset = inset) }
    }
    // Wave 4: "Dit år" / "Din måned" (Min side, the Hjem card), full screen.
    composable(
        LanternPhoneDiscoveryRoutes.WRAPUP,
        arguments = listOf(
            navArgument("year") { type = NavType.IntType },
            navArgument("month") { type = NavType.IntType; defaultValue = 0 },
        ),
    ) { entry ->
        val year = entry.arguments?.getInt("year") ?: 0
        val month = entry.arguments?.getInt("month")?.takeIf { it in 1..12 }
        DiscoveryStandalone(navController) { _ -> io.github.steffenbb.lanterntv.phone.extras.LanternPhoneWrapup(year, month) }
    }
    // "Hele kalenderen" from Nyt og kommende's "Denne uge".
    composable(LanternPhoneDiscoveryRoutes.CALENDAR) {
        DiscoveryStandalone(navController) { inset -> LanternPhoneCalendar(bottomInset = inset) }
    }
}

/** A discovery page on its own route: host, player and the Watch Party guard, as the other Lantern routes. */
@Composable
private fun DiscoveryStandalone(navController: NavHostController, content: @Composable (bottomInset: Dp) -> Unit) {
    val playback = rememberLanternPlayback(navController)
    val navigator = rememberLanternNavigator(navController, playback::play, playWith = playback::play)
    val inset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LanternPhoneHost(navigator) { content(inset) }
    playback.Dialog()
}
