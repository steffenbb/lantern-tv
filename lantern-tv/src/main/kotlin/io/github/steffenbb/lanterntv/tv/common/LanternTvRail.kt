package io.github.steffenbb.lanterntv.tv.common

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.steffenbb.lanterntv.core.R
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.design.LanternMotion
import io.github.steffenbb.lanterntv.core.design.LanternSpacing
import io.github.steffenbb.lanterntv.tv.R as TvR
import io.github.steffenbb.lanterntv.tv.design.HygIcon
import io.github.steffenbb.lanterntv.tv.design.HygText
import io.github.steffenbb.lanterntv.tv.design.TvType
import io.github.steffenbb.lanterntv.tv.design.hygPressable
import io.github.steffenbb.lanterntv.tv.design.rememberFocusState
import io.github.steffenbb.lanterntv.tv.rows.Avatar

/** The rail's destinations, in the spec's order. */
enum class RailDestination { Search, Home, Movies, Series, NewAndComing, MyList }

/**
 * The left rail from design.md: icons at 72 dp, icons and names at 240 dp
 * while it has focus, laid over the content (which doesn't reflow).
 * Film, Serier and Nyt og kommende appear only when [showMovies] /
 * [showSeries] / [showNew].
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun LanternTvRail(
    selected: RailDestination,
    onSelect: (RailDestination) -> Unit,
    profileName: String,
    onProfile: () -> Unit,
    modifier: Modifier = Modifier,
    showMovies: Boolean = true,
    showSeries: Boolean = true,
    /** "Nyt og kommende" (page "new"), between Serier and Min liste. */
    showNew: Boolean = true,
    forceExpanded: Boolean = false,
    /** Put on the selected item, so Back can bring focus to the rail. */
    selectedRequester: FocusRequester? = null,
    onFocusChanged: (Boolean) -> Unit = {},
) {
    var hasFocus by remember { mutableStateOf(false) }
    val expanded = hasFocus || forceExpanded
    val width by animateDpAsState(
        if (expanded) LanternSpacing.tvRailExpanded else LanternSpacing.tvRailCollapsed,
        tween(LanternMotion.sheetInMs, easing = LanternMotion.emphasizedDecelerate),
        label = "rail",
    )
    Column(
        modifier
            .width(width)
            .fillMaxHeight()
            .background(
                if (expanded) {
                    Brush.horizontalGradient(0.7f to LanternColors.surface, 1f to LanternColors.surface.copy(alpha = 0.92f))
                } else {
                    Brush.horizontalGradient(listOf(LanternColors.background.copy(alpha = 0.85f), Color.Transparent))
                },
            )
            .onFocusChanged {
                hasFocus = it.hasFocus
                onFocusChanged(it.hasFocus)
            }
            // Left from the page comes in on the selected tab, not on whichever icon is level with the tile.
            .focusProperties { enter = { selectedRequester ?: FocusRequester.Default } }
            .focusGroup()
            .padding(vertical = LanternSpacing.tvSafeVertical + 8.dp, horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val items = buildList {
            add(Triple(RailDestination.Search, Icons.Rounded.Search, R.string.hyg_search))
            add(Triple(RailDestination.Home, Icons.Rounded.Home, R.string.hyg_home))
            if (showMovies) add(Triple(RailDestination.Movies, Icons.Rounded.Movie, R.string.hyg_movies))
            if (showSeries) add(Triple(RailDestination.Series, Icons.Rounded.Tv, R.string.hyg_series))
            if (showNew) add(Triple(RailDestination.NewAndComing, Icons.Rounded.AutoAwesome, R.string.hyg_new_and_coming))
            add(Triple(RailDestination.MyList, Icons.Rounded.Bookmark, R.string.hyg_my_list))
        }
        Spacer(Modifier.height(48.dp))
        items.forEach { (dest, icon, label) ->
            RailItem(
                icon,
                stringResource(label),
                dest == selected,
                expanded,
                if (dest == selected && selectedRequester != null) Modifier.focusRequester(selectedRequester) else Modifier,
            ) { onSelect(dest) }
        }
        Spacer(Modifier.weight(1f))
        val flag = rememberFocusState("rail:profile")
        Row(
            Modifier
                .fillMaxWidth()
                .background(if (flag.focused) LanternColors.text else Color.Transparent, RoundedCornerShape(24.dp))
                .hygPressable(flag, stringResource(TvR.string.hyg_tv_profile), onProfile)
                .padding(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Avatar(profileName, null, size = 36.dp)
            if (expanded) HygText(profileName, TvType.meta.copy(fontWeight = FontWeight.SemiBold), if (flag.focused) LanternColors.background else LanternColors.text)
        }
    }
}

@Composable
private fun RailItem(icon: ImageVector, label: String, selected: Boolean, expanded: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val flag = rememberFocusState("rail:$label")
    val focused = flag.focused
    val content = when {
        focused -> LanternColors.background
        selected -> LanternColors.text
        else -> LanternColors.textMuted
    }
    Row(
        modifier
            .fillMaxWidth()
            .height(48.dp)
            .background(if (focused) LanternColors.text else Color.Transparent, RoundedCornerShape(24.dp))
            .hygPressable(flag, label, onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // The item says its name (hygPressable); the icon says nothing, so it is not read twice.
            HygIcon(icon, content, size = 24.dp)
            Box(
                Modifier
                    .padding(top = 3.dp)
                    .size(16.dp, 3.dp)
                    .background(if (selected && !focused) LanternColors.accent else Color.Transparent, RoundedCornerShape(2.dp)),
            )
        }
        if (expanded) HygText(label, TvType.meta.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium), content)
    }
}
