package io.github.steffenbb.lanterntv.phone.remote

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.steffenbb.lanterntv.core.design.LanternColors

/** Height of the card that rests above Lantern's bottom tabs. */
val LanternAccessoryHeight: Dp = 52.dp

private val CardShape = RoundedCornerShape(50)

/**
 * The card that holds a now-playing bar (the TV remote's, the audiobook
 * player's) above Lantern's bottom tabs. It gives [content] a fixed height
 * and its own surface: the forked bars fill whatever they get and draw no
 * card of their own there (the forked tab bar draws it for them), so without
 * this a bar took the whole screen as one invisible button.
 */
@Composable
fun LanternAccessoryCard(
    modifier: Modifier = Modifier,
    height: Dp = LanternAccessoryHeight,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .widthIn(max = 440.dp)
            .fillMaxWidth()
            .height(height)
            .clip(CardShape)
            .background(Brush.horizontalGradient(listOf(LanternColors.surface2, LanternColors.surface)))
            .border(1.dp, LanternColors.outline, CardShape),
        contentAlignment = Alignment.CenterStart,
    ) {
        CompositionLocalProvider(LocalContentColor provides LanternColors.text) { content() }
    }
}
