package io.github.steffenbb.lanterntv.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.Paparazzi
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.phone.logic.LanternTab
import io.github.steffenbb.lanterntv.phone.remote.LanternAccessoryCard
import io.github.steffenbb.lanterntv.phone.remote.LanternRemotePad
import io.github.steffenbb.lanterntv.phone.remote.RemoteModeSwitch
import io.github.steffenbb.lanterntv.phone.remote.RemotePadState
import io.github.steffenbb.lanterntv.phone.tabs.LanternBottomBar
import io.github.steffenbb.lanterntv.phone.ui.HygImage

/** The phone remote for the Lantern TV app, and the now-playing card above the tabs. */
class PhoneRemoteTest {
    @get:org.junit.Rule
    val paparazzi = Paparazzi(deviceConfig = Phone, maxPercentDifference = 0.1)

    @org.junit.Test
    fun remote_pad_browsing() = paparazzi.snapshot {
        Frame {
            Screen {
                LanternRemotePad(
                    RemotePadState("Stue", title = "Borgen", subtitle = "2010 · 3 sæsoner", posterUrl = "fake://poster/borgen"),
                    onKey = {},
                    onText = {},
                    autoFocusText = false,
                )
            }
        }
    }

    @org.junit.Test
    fun remote_pad_tv_search() = paparazzi.snapshot {
        Frame {
            Screen {
                LanternRemotePad(RemotePadState("Stue", searchOpen = true), onKey = {}, onText = {}, autoFocusText = false)
            }
        }
    }

    @org.junit.Test
    fun remote_pad_while_playing() = paparazzi.snapshot {
        Frame {
            Screen {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    RemoteModeSwitch(padShown = true, onChange = {}, modifier = Modifier.padding(top = 8.dp))
                    LanternRemotePad(
                        RemotePadState("Stue", title = "Jagten", subtitle = "2012 · 1 t 55 min", posterUrl = "fake://poster/jagten", playing = true),
                        onKey = {},
                        onText = {},
                        autoFocusText = false,
                    )
                }
            }
        }
    }

    @org.junit.Test
    fun now_playing_card_above_tabs() = paparazzi.snapshot {
        Frame {
            Column(Modifier.fillMaxSize().background(LanternColors.background)) {
                Spacer(Modifier.weight(1f))
                LanternAccessoryCard {
                    // Stands in for the forked remote's mini bar.
                    Row(Modifier.fillMaxSize().padding(start = 14.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        HygImage("fake://poster/jagten", null, "Jagten", Modifier.size(24.dp, 36.dp).clip(RoundedCornerShape(4.dp)))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Jagten", color = LanternColors.text)
                            Text("Afspilles på Stue", color = LanternColors.textMuted)
                        }
                        Icon(Icons.Rounded.Pause, null, tint = LanternColors.text)
                    }
                }
                LanternBottomBar(selected = LanternTab.HOME, onSelect = {})
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun Screen(content: @androidx.compose.runtime.Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(LanternColors.background).statusBarsPadding().fillMaxWidth()) { content() }
}
