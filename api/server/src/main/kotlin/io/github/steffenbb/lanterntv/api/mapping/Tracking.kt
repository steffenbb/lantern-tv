package io.github.steffenbb.lanterntv.api.mapping

import io.github.steffenbb.lanterntv.api.model.TrackStatus
import io.github.steffenbb.lanterntv.api.model.TrackingState
import io.github.steffenbb.lanterntv.api.lanterntrack.ThTracking

object Tracking {
    private val byWire = TrackStatus.entries.associateBy { it.wire() }

    fun status(wire: String?): TrackStatus? = byWire[wire?.trim()?.lowercase()]

    fun state(th: ThTracking) = TrackingState(
        tracked = th.tracked,
        status = status(th.status),
        score = th.score?.toFloat(),
        progress = th.progress,
        progressTotal = th.progressTotal,
        startDate = th.startDate?.ifBlank { null },
        endDate = th.endDate?.ifBlank { null },
        notes = th.notes?.ifBlank { null },
        rewatches = th.rewatches,
        lists = th.lists,
    )
}

/** A status's name on the wire ("watching"). */
fun TrackStatus.wire(): String = TrackStatus.serializer().descriptor.getElementName(ordinal)
