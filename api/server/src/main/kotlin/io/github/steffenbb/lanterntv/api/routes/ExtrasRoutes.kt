package io.github.steffenbb.lanterntv.api.routes

import io.github.steffenbb.lanterntv.api.auth.ApiProblem
import io.github.steffenbb.lanterntv.api.service.Services
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.route
import java.time.LocalDate

/**
 * Wave 4 extras (docs/lantern/wave-contract.md, "Wave 4"): the cast panel,
 * the recap point, the screensaver's picks and Wrapped / the month's recap.
 */
fun Route.extrasRoutes(services: Services) = route("/v1") {
    suspend fun io.ktor.server.application.ApplicationCall.identity() = services.identities.resolve(this)

    get("/titles/{id}/cast") {
        val id = call.safeId()
        val episode = call.request.queryParameters["episode"]?.trim()?.ifEmpty { null }?.let(::validatePathSegment)
        call.respond(services.extras.cast(call.identity(), id, episode))
    }

    get("/titles/{id}/recap/point") {
        val id = call.safeId()
        call.respond(services.extras.recapPoint(call.identity(), id))
    }

    get("/screensaver") {
        val family = call.request.queryParameters["family"] == "1"
        call.respond(services.extras.screensaver(call.identity(), family))
    }

    get("/wrapup") {
        val params = call.request.queryParameters
        val year = params["year"]?.let { it.toIntOrNull() ?: throw ApiProblem(400, "bad_value") } ?: LocalDate.now().year
        val month = params["month"]?.let { it.toIntOrNull() ?: throw ApiProblem(400, "bad_value") }
        call.respond(services.extras.wrapup(call.identity(), year, month))
    }
}
