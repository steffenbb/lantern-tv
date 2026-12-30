package io.github.steffenbb.lanterntv.api.model

import kotlinx.serialization.Serializable

@Serializable
data class Health(
    val status: String,
    val version: String,
)

/** GET /health/ready: each upstream's state, for monitoring only. */
@Serializable
data class Readiness(
    val status: String,
    val version: String,
    /** "ok" or a short failure per upstream ("silo", "lanterntrack"). */
    val checks: Map<String, String>,
)
