package io.github.steffenbb.lanterntv.core.ui

import org.siloserver.silo.model.request.RequestAvailability
import org.siloserver.silo.model.request.RequestMediaDetail
import org.siloserver.silo.model.request.RequestState
import kotlin.test.Test
import kotlin.test.assertEquals

class LanternRequestStageTest {
    private fun detail(request: RequestState, availability: String = RequestAvailability.Missing, library: String? = null) =
        RequestMediaDetail(mediaType = "movie", tmdbId = 603, title = "The Matrix", availability = availability, libraryContentId = library, request = request)

    @Test
    fun stages() {
        assertEquals(RequestStage.REQUESTABLE, LanternRequestViewModel.stageOf(detail(RequestState(requestable = true))))
        assertEquals(RequestStage.UNAVAILABLE, LanternRequestViewModel.stageOf(detail(RequestState(requestable = false, reason = "Ikke tilladt"))))
        assertEquals(RequestStage.PENDING, LanternRequestViewModel.stageOf(detail(RequestState(status = "pending", state = "pending"))))
        assertEquals(RequestStage.COMING, LanternRequestViewModel.stageOf(detail(RequestState(status = "downloading"))))
        assertEquals(RequestStage.COMING, LanternRequestViewModel.stageOf(detail(RequestState(status = "completed", state = "processing"))))
        assertEquals(RequestStage.AVAILABLE, LanternRequestViewModel.stageOf(detail(RequestState(), RequestAvailability.Available, "movie-603")))
        val state = LanternRequestViewModel.stateOf(detail(RequestState(), RequestAvailability.Available, "movie-603"))
        assertEquals("movie-603", state.libraryContentId)
    }
}
