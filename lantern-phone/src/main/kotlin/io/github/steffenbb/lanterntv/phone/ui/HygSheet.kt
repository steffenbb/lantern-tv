package io.github.steffenbb.lanterntv.phone.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.phone.feedback.SheetFrame
import io.github.steffenbb.lanterntv.phone.feedback.SheetHandle

/**
 * A bottom sheet in Lantern's colours. In previews and screenshot tests
 * (inspection mode), where a modal sheet's own window is not drawn, it is
 * drawn in place over a scrim instead, at the bottom of its parent.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HygSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    if (LocalInspectionMode.current) {
        Box(Modifier.fillMaxSize().background(LanternColors.scrim.copy(alpha = 0.6f)), contentAlignment = Alignment.BottomCenter) {
            SheetFrame(content = content)
        }
        return
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = SheetShape,
        containerColor = LanternColors.surface,
        scrimColor = LanternColors.scrim.copy(alpha = 0.6f),
        dragHandle = { SheetHandle() },
    ) {
        Column(content = content)
    }
}
