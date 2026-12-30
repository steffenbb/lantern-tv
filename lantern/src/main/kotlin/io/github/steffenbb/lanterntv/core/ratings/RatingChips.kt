package io.github.steffenbb.lanterntv.core.ratings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.steffenbb.lanterntv.core.R
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.ratings.TitleRatings.Badge
import io.github.steffenbb.lanterntv.core.ratings.TitleRatings.Kind

/** The marks' colours: plain shapes and words, no copied logos. */
object RatingColors {
    val tomato = Color(0xFFE5482F)
    val rotten = Color(0xFF6FB35A)
    val popcorn = Color(0xFFF2B33D)
    val spilled = Color(0xFF8E8496)
    val imdb = Color(0xFFF5C518)
    val tmdb = Color(0xFF3CBEC9)
    val trakt = Color(0xFFD8453C)
    val ink = Color(0xFF14100F)
}

/**
 * A title's ratings as small chips on one line: a drawn mark (tomato,
 * popcorn bucket, a word badge for IMDb, TMDB and Trakt) and the number.
 * [style] is the platform's label or meta style; the marks follow its size.
 */
@Composable
fun RatingChips(badges: List<Badge>, style: TextStyle, modifier: Modifier = Modifier, spacing: Dp = 8.dp, plain: Boolean = false) {
    if (badges.isEmpty()) return
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(spacing), verticalAlignment = Alignment.CenterVertically) {
        badges.forEach { RatingChip(it, style, plain) }
    }
}

/** One mark and number; [plain] leaves out the pill behind it (over a backdrop, beside other facts). */
@Composable
fun RatingChip(badge: Badge, style: TextStyle, plain: Boolean = false) {
    val description = when (badge.kind) {
        Kind.RT_FRESH -> stringResource(R.string.hyg_rating_rt_fresh, badge.value)
        Kind.RT_ROTTEN -> stringResource(R.string.hyg_rating_rt_rotten, badge.value)
        Kind.AUDIENCE_UPRIGHT, Kind.AUDIENCE_SPILLED -> stringResource(R.string.hyg_rating_audience, badge.value)
        Kind.IMDB -> stringResource(R.string.hyg_rating_imdb, badge.value)
        Kind.TMDB -> stringResource(R.string.hyg_rating_tmdb, badge.value)
        Kind.TRAKT -> stringResource(R.string.hyg_rating_trakt, badge.value)
    }
    val markSize = with(LocalDensity.current) { style.fontSize.toDp() } * 1.1f
    Row(
        Modifier
            .clearAndSetSemantics { contentDescription = description }
            .then(
                if (plain) Modifier else Modifier.background(LanternColors.surface2, RoundedCornerShape(50)).padding(start = 6.dp, end = 9.dp, top = 3.dp, bottom = 3.dp),
            ),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (badge.kind) {
            Kind.RT_FRESH -> Tomato(markSize, RatingColors.tomato, leaf = true)
            Kind.RT_ROTTEN -> Tomato(markSize, RatingColors.rotten, leaf = false)
            Kind.AUDIENCE_UPRIGHT -> Popcorn(markSize, RatingColors.popcorn, spilled = false)
            Kind.AUDIENCE_SPILLED -> Popcorn(markSize, RatingColors.spilled, spilled = true)
            Kind.IMDB -> WordMark("IMDb", RatingColors.imdb, RatingColors.ink, style)
            Kind.TMDB -> WordMark("TMDB", RatingColors.tmdb, RatingColors.ink, style)
            Kind.TRAKT -> WordMark("Trakt", RatingColors.trakt, LanternColors.text, style)
        }
        BasicText(badge.value, style = style.copy(color = LanternColors.text, fontWeight = FontWeight.SemiBold))
    }
}

/** A round fruit; fresh ones keep a little green leaf on top. */
@Composable
private fun Tomato(size: Dp, color: Color, leaf: Boolean) {
    Canvas(Modifier.size(size)) {
        val r = this.size.minDimension / 2f
        drawCircle(color, radius = r * 0.86f, center = Offset(r, r * 1.1f))
        if (leaf) {
            drawOval(RatingColors.rotten, topLeft = Offset(r * 0.55f, 0f), size = Size(r * 0.9f, r * 0.42f))
        }
    }
}

/** A bucket, wider at the top; a spilled one lies on its side. */
@Composable
private fun Popcorn(size: Dp, color: Color, spilled: Boolean) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val bucket = Path().apply {
            if (!spilled) {
                moveTo(w * 0.1f, h * 0.3f); lineTo(w * 0.9f, h * 0.3f)
                lineTo(w * 0.75f, h); lineTo(w * 0.25f, h); close()
            } else {
                moveTo(w * 0.3f, h * 0.15f); lineTo(w * 0.3f, h * 0.95f)
                lineTo(w, h * 0.8f); lineTo(w, h * 0.3f); close()
            }
        }
        drawPath(bucket, color)
        val kernel = w * 0.13f
        if (!spilled) {
            listOf(0.28f, 0.5f, 0.72f).forEach { x -> drawCircle(LanternColors.text, kernel, Offset(w * x, h * 0.22f)) }
        } else {
            listOf(0.1f to 0.45f, 0.12f to 0.75f).forEach { (x, y) -> drawCircle(LanternColors.text, kernel, Offset(w * x, h * y)) }
        }
    }
}

/** A site's name in a small filled box, in its own colour. */
@Composable
private fun WordMark(word: String, fill: Color, ink: Color, style: TextStyle) {
    Box(Modifier.background(fill, RoundedCornerShape(3.dp)).padding(horizontal = 3.dp)) {
        BasicText(word, style = style.copy(color = ink, fontWeight = FontWeight.Bold, fontSize = style.fontSize * 0.78f))
    }
}
