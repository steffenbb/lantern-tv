package io.github.steffenbb.lanterntv.core.ui

import io.github.steffenbb.lanterntv.core.FakeProfile
import io.github.steffenbb.lanterntv.core.MockApi
import io.github.steffenbb.lanterntv.core.data.FeedbackRepository
import io.github.steffenbb.lanterntv.core.data.ImpressionReporter
import io.github.steffenbb.lanterntv.core.data.PageDiskCache
import io.github.steffenbb.lanterntv.core.data.PageRepository
import io.github.steffenbb.lanterntv.core.data.SearchRepository
import io.github.steffenbb.lanterntv.core.data.TitleRepository
import io.github.steffenbb.lanterntv.core.data.WhyRepository
import io.github.steffenbb.lanterntv.core.json
import io.github.steffenbb.lanterntv.core.nav.NavIntent
import io.github.steffenbb.lanterntv.core.net.ClientInfo
import io.github.steffenbb.lanterntv.core.net.ClientInfoProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import java.nio.file.Files
import java.util.Collections
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SearchSuggestionsTest {
    private val profile = FakeProfile()
    private val asked = Collections.synchronizedList(mutableListOf<String>())

    private val mock = MockApi { request ->
        val path = request.url.encodedPath
        when {
            path.endsWith("/v1/search/suggest") -> {
                val q = request.url.parameters["q"].orEmpty()
                asked += q
                json(
                    """{"query":"$q","suggestions":[
                       {"kind":"title","id":"series-1","text":"Game of Thrones","year":2011,"mediaType":"tv"},
                       {"kind":"person","id":"22970","text":"Peter Dinklage"}]}""",
                )
            }
            path.endsWith("/v1/search") -> json("""{"query":"x","items":[]}""")
            else -> json("""{"error":"not_mocked"}""", io.ktor.http.HttpStatusCode.NotFound)
        }
    }

    private fun TestScope.viewModel(): LanternSearchViewModel {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        mock.dispatcher = StandardTestDispatcher(testScheduler)
        val titles = TitleRepository(mock.api, profile.tracker)
        val pages = PageRepository(
            mock.api, PageDiskCache(Files.createTempDirectory("s").toFile()), profile.tracker,
            ClientInfoProvider { ClientInfo("mobile", "da") }, backgroundScope,
        )
        val why = WhyRepository(mock.api, profile.tracker)
        val feedback = FeedbackRepository(mock.api, pages, titles, why, profile.tracker, backgroundScope)
        return LanternSearchViewModel(SearchRepository(mock.api, profile.tracker), feedback, ImpressionReporter(mock.api, backgroundScope))
    }

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun suggestionsFollowTypingAndOnlyTheLastTextIsAsked() = runTest {
        val vm = viewModel()
        for (text in listOf("g", "ga", "gam", "game")) {
            vm.setText(text)
            advanceTimeBy(40)
        }
        advanceUntilIdle()
        assertEquals(listOf("game"), asked.toList())
        assertEquals(listOf("series-1", "22970"), vm.state.value.suggestions.map { it.id })
    }

    @Test
    fun oneLetterOrAClearedFieldShowsNoSuggestions() = runTest {
        val vm = viewModel()
        vm.setText("game")
        advanceUntilIdle()
        assertTrue(vm.state.value.suggestions.isNotEmpty())
        vm.setText("")
        advanceUntilIdle()
        assertTrue(vm.state.value.suggestions.isEmpty())
        vm.setText("g")
        advanceUntilIdle()
        assertTrue(vm.state.value.suggestions.isEmpty())
        assertEquals(listOf("game"), asked.toList())
    }

    @Test
    fun aSuggestionOpensItsTitleOrPerson() = runTest {
        val vm = viewModel()
        vm.setText("game")
        advanceUntilIdle()
        val (title, person) = vm.state.value.suggestions
        assertEquals(NavIntent.OpenTitle("series-1"), vm.openSuggestion(title))
        assertEquals(NavIntent.OpenPerson("22970"), vm.openSuggestion(person))
        assertEquals("2011 · Serie", SuggestionLabels.line(title, "Serie"))
        assertEquals("Person", SuggestionLabels.line(person, "Person"))
    }

    @Test
    fun moodModeShowsNoSuggestions() = runTest {
        val vm = viewModel()
        vm.setText("game")
        advanceUntilIdle()
        vm.setMode(io.github.steffenbb.lanterntv.core.data.SearchMode.MOOD)
        advanceUntilIdle()
        assertTrue(vm.state.value.suggestions.isEmpty())
    }
}
