package io.github.steffenbb.lanterntv.core.data

import io.github.steffenbb.lanterntv.api.model.Filter
import io.github.steffenbb.lanterntv.api.model.Sort
import io.github.steffenbb.lanterntv.core.FakeProfile
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BrowseMemoryTest {
    @Test
    fun baseKinds() {
        assertEquals("theme", BrowseMemory.baseKind("movie.theme:2"))
        assertEquals("because", BrowseMemory.baseKind("because:42"))
        assertEquals("top10", BrowseMemory.baseKind("top10"))
        assertEquals("row/theme", BrowseMemory.keyForRow("tv.theme:7"))
        assertEquals("catalog/tv", BrowseMemory.keyForCatalog("tv"))
    }

    @Test
    fun remembersPerKeyForgetsDefaultsAndProfileSwitches() = runTest {
        val profile = FakeProfile()
        val memory = BrowseMemory(profile.tracker)
        val krimi = Filter(genres = setOf("Krimi"))
        memory.remember("row/theme", Sort.TITLE, krimi, Sort.RECOMMENDED)
        assertEquals(RememberedBrowse(Sort.TITLE, krimi), memory["row/theme"])
        assertNull(memory["row/because"])

        memory.remember("row/theme", Sort.RECOMMENDED, Filter(), Sort.RECOMMENDED)
        assertNull(memory["row/theme"])

        memory.remember("catalog/movie", Sort.RATING, Filter(), Sort.POPULAR)
        profile.tracker.current()
        profile.key = "server|acc|p2"
        profile.tracker.current()
        assertNull(memory["catalog/movie"])
    }
}
