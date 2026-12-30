package io.github.steffenbb.lanterntv.tv.page

/** What one press of Back does on a Lantern TV page (design.md: sheet → row start → page top → rail → exit). */
enum class BackStep { CloseSheet, RowStart, PageTop, FocusRail, ConfirmExit }

object PageBack {
    fun decide(sheetOpen: Boolean, rowScrolled: Boolean, pageScrolled: Boolean, inRail: Boolean): BackStep = when {
        sheetOpen -> BackStep.CloseSheet
        inRail -> BackStep.ConfirmExit
        rowScrolled -> BackStep.RowStart
        pageScrolled -> BackStep.PageTop
        else -> BackStep.FocusRail
    }
}
