package io.github.steffenbb.lanterntv.tv.snap

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.tv.design.HygText
import io.github.steffenbb.lanterntv.tv.design.TvType
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.tv.rows.HygRow
import io.github.steffenbb.lanterntv.tv.rows.TileActions
import org.junit.Rule
import org.junit.Test

/**
 * Every row style, unfocused (top) and with its second tile focused (bottom).
 * Record with `./gradlew :lantern-tv:recordPaparazziDebug`.
 */
class RowStylesSnapshotTest {
    @get:Rule
    val paparazzi = tvPaparazzi(TvTall)

    private fun Row.unfocusedCopy() = copy(id = "u-$id", items = items.map { it.copy(id = "u-${it.id}") })

    private fun shoot(row: Row, focusIndex: Int = 1, dimTop: Boolean = true, key: String? = null) = paparazzi.snapshot {
        val focusKey = key ?: row.items.getOrNull(focusIndex)?.id
        TvSnapshot(focusKey = focusKey) {
            Column(Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Label("${row.style.name} – uden fokus")
                HygRow(row.unfocusedCopy(), TileActions.None, dimmed = dimTop)
                Label("${row.style.name} – med fokus")
                HygRow(row, TileActions.None)
            }
        }
    }

    @Composable
    private fun Label(text: String) =
        HygText(text, TvType.label, LanternColors.textFaint, modifier = Modifier.padding(start = 48.dp))

    @Test fun hero() = shoot(FakeData.heroRow, key = "spotlight-info:series-borgen")
    @Test fun continueWatching() = shoot(FakeData.continueRow)
    @Test fun poster() = shoot(FakeData.posterRow)
    @Test fun landscape() = shoot(FakeData.landscapeRow)
    @Test fun top10() = shoot(FakeData.top10Row)
    @Test fun spotlight() = shoot(FakeData.spotlightRow, key = "spotlight-play:movie-druk")
    @Test fun because() = shoot(FakeData.becauseRow)
    @Test fun collection() = shoot(FakeData.collectionRow, focusIndex = 1)
    @Test fun people() = shoot(FakeData.peopleRow)
    @Test fun friends() = shoot(FakeData.friendsRow)
    @Test fun mood() = shoot(FakeData.moodRow)
    @Test fun coming() = shoot(FakeData.comingRow)
    @Test fun trailers() = shoot(FakeData.trailersRow)
    @Test fun grid() = shoot(FakeData.gridRow)

    @Suppress("unused")
    private val styles = Style.entries
}
