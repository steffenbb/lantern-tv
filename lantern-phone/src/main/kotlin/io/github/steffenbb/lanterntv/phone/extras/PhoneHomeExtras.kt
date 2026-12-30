package io.github.steffenbb.lanterntv.phone.extras

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.steffenbb.lanterntv.core.R
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.extras.WrapupOffer
import io.github.steffenbb.lanterntv.core.extras.ui.SeasonalOverlay
import io.github.steffenbb.lanterntv.core.extras.ui.appLocale
import io.github.steffenbb.lanterntv.core.extras.ui.monthName
import io.github.steffenbb.lanterntv.core.extras.ui.rememberExtrasPreferences
import io.github.steffenbb.lanterntv.core.extras.ui.rememberExtrasRepository
import io.github.steffenbb.lanterntv.core.extras.ui.rememberFestive
import io.github.steffenbb.lanterntv.core.net.getOrNull
import io.github.steffenbb.lanterntv.phone.LocalLanternNavigator
import io.github.steffenbb.lanterntv.phone.ui.Gutter
import io.github.steffenbb.lanterntv.phone.ui.HygSheet
import io.github.steffenbb.lanterntv.phone.ui.LocalCalmMode
import io.github.steffenbb.lanterntv.phone.ui.PrimaryButton
import io.github.steffenbb.lanterntv.phone.ui.SecondaryButton
import io.github.steffenbb.lanterntv.phone.ui.Type
import java.time.LocalDate

/** "Sæsonpynt" over Hjem (draw-only; not in Calm mode or on low-RAM devices). */
@Composable
fun PhoneSeasonalOverlay(modifier: Modifier = Modifier) {
    val festive = rememberFestive(LocalCalmMode.current) ?: return
    SeasonalOverlay(festive, modifier.fillMaxSize())
}

/** The "Dit år" (1–14 January) / "Din måned" (1st–5th) card on Hjem, once per period, when there is something to show. */
@Composable
fun PhoneWrapupOffer() {
    if (LocalInspectionMode.current) return
    val prefs = rememberExtrasPreferences() ?: return
    val navigator = LocalLanternNavigator.current
    val offer = remember { WrapupOffer.at(LocalDate.now()) } ?: return
    var shown by remember { mutableStateOf(!prefs.dismissedOffer(offer.key)) }
    if (!shown) return
    val repository = rememberExtrasRepository()
    val ready by produceState(false, repository, offer) {
        value = repository?.wrapup(offer.year, offer.month)?.getOrNull()?.slides?.isNotEmpty() == true
    }
    if (!ready) return
    val later = {
        prefs.dismissOffer(offer.key)
        shown = false
    }
    HygSheet(onDismiss = later) {
        PhoneWrapupOfferContent(offer, onOpen = { later(); navigator.openWrapup(offer.year, offer.month) }, onLater = later)
    }
}

@Composable
fun PhoneWrapupOfferContent(offer: WrapupOffer, onOpen: () -> Unit, onLater: () -> Unit) {
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Gutter).padding(bottom = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Rounded.AutoAwesome, null, tint = LanternColors.accent)
            val title = if (offer.month == null) stringResource(R.string.hyg_x_wrapped_card_title, offer.year)
            else stringResource(R.string.hyg_x_month_card_title, monthName(offer.month!!, appLocale()))
            Text(title, style = Type.headline, color = LanternColors.text)
        }
        Spacer(Modifier.height(6.dp))
        Text(stringResource(R.string.hyg_x_wrapped_card_text), style = Type.body, color = LanternColors.textMuted)
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton(stringResource(R.string.hyg_x_open_recap), null, onOpen)
            SecondaryButton(stringResource(R.string.hyg_x_later), onLater)
        }
    }
}
