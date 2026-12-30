package io.github.steffenbb.lanterntv.tv.logic

import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.tv.calm.LanternMotionPolicy
import io.github.steffenbb.lanterntv.tv.rows.ImpressionGate
import io.github.steffenbb.lanterntv.tv.rows.RowStyles
import io.github.steffenbb.lanterntv.tv.rows.TvTileSize
import io.github.steffenbb.lanterntv.tv.rows.tileSize
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TvWaveLogicTest {
    @Test fun offScreenRowsReportOnlyOnceInView() {
        val sent = mutableListOf<Pair<String, List<String>>>()
        val gate = ImpressionGate()
        gate.onScreen = false
        gate.offer("r", listOf("a", "b")) { id, ids -> sent += id to ids }
        gate.offer("r", listOf("b", "c")) { id, ids -> sent += id to ids }
        assertTrue(sent.isEmpty())
        gate.onScreen = true
        gate.release { id, ids -> sent += id to ids }
        assertEquals(listOf("r" to listOf("b", "c")), sent)
        gate.release { id, ids -> sent += id to ids }
        assertEquals(1, sent.size)
        gate.offer("r", listOf("d")) { id, ids -> sent += id to ids }
        assertEquals(2, sent.size)
    }

    @Test fun logoRowsFitAndHaveNoGrid() {
        val row = Row("brands", "brands", Style.LOGO, fallbackStyle = Style.MOOD, title = "Netværk og studier", items = List(12) { Card("network-$it", CardKind.BRAND, "N$it") })
        assertEquals(Style.LOGO, RowStyles.resolve(row))
        assertFalse(RowStyles.showsSeeAll(row))
        assertFalse(RowStyles.headerOpensGrid(row))
        assertTrue(tileSize(Style.LOGO).second <= TvTileSize.maxRowTile)
        // An older build without LOGO draws the fallback.
        assertEquals(Style.MOOD, RowStyles.resolve(Style.LOGO, Style.MOOD, Style.entries.toSet() - Style.LOGO))
    }

    @Test fun calendarWeekTilesFitThePageRowRule() {
        // Their room for the focus ring and glow included.
        assertTrue(io.github.steffenbb.lanterntv.tv.rows.CalendarTileSize.entryH <= TvTileSize.maxRowTile)
    }

    @Test fun calmModeAndLowRamTurnMotionDown() {
        val calm = LanternMotionPolicy.decide(calmSetting = true, animatorScale = 1f, lowRamDevice = false)
        assertFalse(calm.springs)
        assertFalse(calm.entrance)
        val lowRam = LanternMotionPolicy.decide(calmSetting = false, animatorScale = 1f, lowRamDevice = true)
        assertTrue(lowRam.springs)
        assertFalse(lowRam.entrance)
        val full = LanternMotionPolicy.decide(calmSetting = false, animatorScale = 1f, lowRamDevice = false)
        assertTrue(full.entrance)
    }
}
