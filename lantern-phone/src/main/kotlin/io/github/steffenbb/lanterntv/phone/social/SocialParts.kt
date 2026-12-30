package io.github.steffenbb.lanterntv.phone.social

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.steffenbb.lanterntv.core.R as CoreR
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.ui.SocialMessage
import io.github.steffenbb.lanterntv.phone.R
import io.github.steffenbb.lanterntv.phone.home.TopBarHeight
import io.github.steffenbb.lanterntv.phone.ui.Gutter
import io.github.steffenbb.lanterntv.phone.ui.PrimaryButton
import io.github.steffenbb.lanterntv.phone.ui.SecondaryButton
import io.github.steffenbb.lanterntv.phone.ui.Type

/** The line a [SocialMessage] shows. */
@StringRes
fun socialMessage(message: SocialMessage): Int = when (message) {
    SocialMessage.SAVED -> CoreR.string.hyg_so_msg_saved
    SocialMessage.FAILED -> CoreR.string.hyg_so_msg_failed
    SocialMessage.NOT_ALLOWED -> CoreR.string.hyg_so_msg_not_allowed
    SocialMessage.ADDED -> CoreR.string.hyg_so_msg_added
    SocialMessage.REMOVED -> CoreR.string.hyg_so_msg_removed
    SocialMessage.DELETED -> CoreR.string.hyg_so_msg_deleted
    SocialMessage.LEFT -> CoreR.string.hyg_so_msg_left
    SocialMessage.SENT -> CoreR.string.hyg_so_msg_sent
    SocialMessage.THANKED -> CoreR.string.hyg_so_msg_thanked
    SocialMessage.ACCEPTED -> CoreR.string.hyg_so_msg_accepted
}

/** A screen's top bar: back (when [onBack]), the title, then [actions]. */
@Composable
fun SocialTopBar(title: String, onBack: (() -> Unit)?, modifier: Modifier = Modifier, statusBar: Boolean = true, actions: @Composable RowScope.() -> Unit = {}) {
    val statusTop = if (statusBar) WindowInsets.statusBars.asPaddingValues().calculateTopPadding() else 0.dp
    Row(
        modifier
            .fillMaxWidth()
            .background(LanternColors.background.copy(alpha = 0.96f))
            .padding(top = statusTop)
            .height(TopBarHeight)
            .padding(start = if (onBack != null) 4.dp else Gutter, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            RoundIcon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.hyg_ph_back), onBack)
            Spacer(Modifier.width(4.dp))
        }
        Text(title, style = Type.headline, color = LanternColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        actions()
    }
}

/** A 44 dp round icon button. */
@Composable
fun RoundIcon(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = LanternColors.text, container: Color = Color.Transparent, enabled: Boolean = true) {
    Box(
        modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(container)
            .semantics { contentDescription = description }
            .combinedClickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = if (enabled) tint else LanternColors.textFaint, modifier = Modifier.size(22.dp)) }
}

/** A text pill on the top bar ("Rediger", "Færdig"). */
@Composable
fun BarTextButton(text: String, onClick: () -> Unit, accent: Boolean = false) {
    Text(
        text,
        style = Type.label.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
        color = if (accent) LanternColors.onAccent else LanternColors.text,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .then(if (accent) Modifier.background(LanternColors.accentGradient) else Modifier.background(LanternColors.surface2))
            .combinedClickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
    )
}

/** A section title inside a screen. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, count: Int? = null) {
    Row(modifier.fillMaxWidth().padding(horizontal = Gutter).padding(top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = Type.rowTitle, color = LanternColors.text)
        if (count != null && count > 0) {
            Spacer(Modifier.width(8.dp))
            Text(
                count.toString(),
                style = Type.label.copy(fontWeight = FontWeight.Bold),
                color = LanternColors.onAccent,
                modifier = Modifier.background(LanternColors.accent, RoundedCornerShape(50)).padding(horizontal = 7.dp, vertical = 1.dp),
            )
        }
    }
}

/** A text field in Lantern's colours. */
@Composable
fun SocialField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, singleLine: Boolean = true, leading: ImageVector? = null) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 46.dp)
            .background(LanternColors.surface2, RoundedCornerShape(12.dp))
            .border(1.dp, LanternColors.outline, RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            Icon(leading, null, tint = LanternColors.textMuted, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
        }
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(placeholder, style = Type.body, color = LanternColors.textFaint)
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = singleLine,
                textStyle = Type.body.copy(color = LanternColors.text),
                cursorBrush = SolidColor(LanternColors.accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** "Slet liste?", "Fjern som ven?": the question, a calm line, and the two answers. */
@Composable
fun ConfirmContent(question: String, hint: String?, confirm: String, onConfirm: () -> Unit, onCancel: () -> Unit) {
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Gutter).padding(top = 8.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(question, style = Type.rowTitle, color = LanternColors.text)
        hint?.let { Text(it, style = Type.body, color = LanternColors.textMuted) }
        Spacer(Modifier.height(4.dp))
        PrimaryButton(confirm, null, onClick = onConfirm, modifier = Modifier.fillMaxWidth())
        SecondaryButton(stringResource(CoreR.string.hyg_so_cancel), onClick = onCancel, modifier = Modifier.fillMaxWidth())
    }
}
