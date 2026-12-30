package io.github.steffenbb.lanterntv.core.ui

import io.github.steffenbb.lanterntv.api.model.Page
import io.github.steffenbb.lanterntv.core.data.PageState
import io.github.steffenbb.lanterntv.core.net.ApiFailure
import io.github.steffenbb.lanterntv.core.ui.LanternPageViewModel.Companion.loaded
import io.github.steffenbb.lanterntv.core.ui.LanternPageViewModel.Companion.toUi
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** When Hjem counts as loaded, so the updater reports the build as good. */
class PageLoadedTest {
    private val page = Page(id = "home")

    @Test
    fun aPageWithoutAFailureIsLoaded() {
        assertTrue(PageState("home", page = page).toUi(emptySet()).loaded)
        assertTrue(PageState("home", page = page, fromCache = true, loading = true).toUi(emptySet()).loaded)
    }

    @Test
    fun nothingYetOrAFailureIsNot() {
        assertFalse(PageUiState("home").loaded)
        assertFalse(PageState("home", loading = true).toUi(emptySet()).loaded)
        assertFalse(PageState("home", failure = ApiFailure.Network()).toUi(emptySet()).loaded)
        assertFalse(PageState("home", page = page, failure = ApiFailure.Busy(null)).toUi(emptySet()).loaded)
    }
}
