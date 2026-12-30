package io.github.steffenbb.lanterntv.phone.social

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.FriendRef
import io.github.steffenbb.lanterntv.api.model.ListMember
import io.github.steffenbb.lanterntv.api.model.UserList
import io.github.steffenbb.lanterntv.core.R as CoreR
import io.github.steffenbb.lanterntv.core.data.TrackingRepository
import io.github.steffenbb.lanterntv.core.design.LanternColors
import io.github.steffenbb.lanterntv.core.nav.ActionRouter
import io.github.steffenbb.lanterntv.core.net.LanternResult
import io.github.steffenbb.lanterntv.core.ui.LanternListEditorViewModel
import io.github.steffenbb.lanterntv.core.ui.ListEditorUiState
import io.github.steffenbb.lanterntv.phone.LocalLanternNavigator
import io.github.steffenbb.lanterntv.phone.discovery.CalmEmpty
import io.github.steffenbb.lanterntv.phone.go
import io.github.steffenbb.lanterntv.phone.home.HygSnackbar
import io.github.steffenbb.lanterntv.phone.rows.PosterTile
import io.github.steffenbb.lanterntv.phone.rows.RowActions
import io.github.steffenbb.lanterntv.phone.ui.Avatar
import io.github.steffenbb.lanterntv.phone.ui.AvatarStack
import io.github.steffenbb.lanterntv.phone.ui.ErrorState
import io.github.steffenbb.lanterntv.phone.ui.Gutter
import io.github.steffenbb.lanterntv.phone.ui.HygImage
import io.github.steffenbb.lanterntv.phone.ui.HygSheet
import io.github.steffenbb.lanterntv.phone.ui.PrimaryButton
import io.github.steffenbb.lanterntv.phone.ui.SecondaryButton
import io.github.steffenbb.lanterntv.phone.ui.Skeleton
import io.github.steffenbb.lanterntv.phone.ui.TileShape
import io.github.steffenbb.lanterntv.phone.ui.Type
import org.koin.compose.getKoin
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import kotlin.math.roundToInt

/** What the list page can do. Every call has a do-nothing default (previews). */
interface ListPageActions {
    fun back() {}
    fun open(card: Card) {}
    fun edit(on: Boolean) {}
    fun save(name: String, description: String) {}
    fun toggleShowOnHome(show: Boolean) {}
    fun saveAiPrompt(prompt: String) {}
    fun refreshAi() {}
    fun remove(card: Card) {}
    fun move(from: Int, to: Int) {}
    fun query(text: String) {}
    fun add(card: Card) {}
    fun collaborator(username: String, add: Boolean) {}
    fun delete() {}
    fun leave() {}
    fun retry() {}

    object None : ListPageActions
}

/** The sheets the list page opens. */
enum class ListSheet { ADD, MEMBERS, DELETE, LEAVE }

/**
 * One list (`GET /v1/lists/{id}`): its titles in the list's own order and,
 * for the owner and collaborators, "Rediger": name and description, order
 * (hold and drag, or the arrows), remove, "Tilføj titler", "Deltagere",
 * "Slet liste" (owner) and "Forlad listen" (collaborator). [onBack] null
 * (the tablet's right pane) leaves the back button out; [onClosed] runs
 * after the list was deleted or left.
 */
@Composable
fun LanternPhoneListPage(
    listId: String,
    modifier: Modifier = Modifier,
    bottomInset: Dp = 0.dp,
    onBack: (() -> Unit)? = LocalLanternNavigator.current::back,
    onClosed: () -> Unit = { onBack?.invoke() },
    statusBar: Boolean = true,
) {
    val navigator = LocalLanternNavigator.current
    val vm = koinViewModel<LanternListEditorViewModel>(key = "lantern-list-editor-$listId") { parametersOf(listId) }
    val state by vm.state.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    var friends by remember { mutableStateOf<List<FriendRef>?>(null) }
    val tracking = if (LocalInspectionMode.current) null else getKoin().getOrNull<TrackingRepository>()
    LaunchedEffect(state.message) {
        val message = state.message ?: return@LaunchedEffect
        vm.consumeMessage()
        snackbar.currentSnackbarData?.dismiss()
        snackbar.showSnackbar(context.getString(socialMessage(message)))
    }
    LaunchedEffect(state.closed) { if (state.closed) onClosed() }
    LaunchedEffect(state.owner) {
        if (state.owner && friends == null) {
            val result = tracking?.friends()
            if (result is LanternResult.Ok) friends = result.value
        }
    }
    val actions = remember(vm, navigator, onBack) {
        object : ListPageActions {
            override fun back() { onBack?.invoke() }
            override fun open(card: Card) = navigator.go(ActionRouter.route(card), null, card.artwork.poster, card.artwork.thumbHash)
            override fun edit(on: Boolean) = vm.setEditing(on)
            override fun save(name: String, description: String) = vm.save(name, description)
            override fun toggleShowOnHome(show: Boolean) = vm.toggleShowOnHome(show)
            override fun saveAiPrompt(prompt: String) = vm.saveAiPrompt(prompt)
            override fun refreshAi() = vm.refreshAi()
            override fun remove(card: Card) = vm.remove(card)
            override fun move(from: Int, to: Int) = vm.move(from, to)
            override fun query(text: String) = vm.setQuery(text)
            override fun add(card: Card) = vm.add(card)
            override fun collaborator(username: String, add: Boolean) = vm.collaborator(username, add)
            override fun delete() = vm.delete()
            override fun leave() = vm.leave()
            override fun retry() = vm.retry()
        }
    }
    Box(modifier.fillMaxSize()) {
        PhoneListPageContent(state, actions, friends = friends, showBack = onBack != null, bottomInset = bottomInset, statusBar = statusBar)
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = bottomInset + 12.dp, start = Gutter, end = Gutter)) { HygSnackbar(it) }
    }
}

@Composable
fun PhoneListPageContent(
    state: ListEditorUiState,
    actions: ListPageActions,
    modifier: Modifier = Modifier,
    friends: List<FriendRef>? = null,
    showBack: Boolean = true,
    bottomInset: Dp = 0.dp,
    statusBar: Boolean = true,
    sheet: ListSheet? = null,
) {
    var open by rememberSaveable(sheet) { mutableStateOf(sheet) }
    val info = state.info
    Column(modifier.fillMaxSize().background(LanternColors.background)) {
        SocialTopBar(
            title = info?.name.orEmpty(),
            onBack = if (showBack) actions::back else null,
            statusBar = statusBar,
        ) {
            if (state.editable) {
                if (state.editing) BarTextButton(stringResource(CoreR.string.hyg_so_done), { actions.edit(false) }, accent = true)
                else BarTextButton(stringResource(CoreR.string.hyg_so_edit), { actions.edit(true) })
            }
        }
        when {
            info == null && state.loading -> Column(Modifier.padding(Gutter), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Skeleton(Modifier.fillMaxWidth(0.6f).height(26.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { repeat(3) { Skeleton(Modifier.size(104.dp, 156.dp)) } }
            }
            info == null -> ErrorState(state.failure, actions::retry, Modifier.fillMaxSize())
            else -> BoxWithConstraints(Modifier.fillMaxSize()) {
                val columns = ((maxWidth - Gutter * 2 + 10.dp) / (112.dp)).toInt().coerceIn(3, 8)
                LazyVerticalGrid(
                    columns = GridCells.Fixed(if (state.editing) 1 else columns),
                    contentPadding = PaddingValues(start = Gutter, end = Gutter, bottom = bottomInset + 32.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(if (state.editing) 8.dp else 14.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    full("header") { ListHeader(info, state.items.size, actions) }
                    if (state.editing) {
                        full("fields") { EditFields(info, actions) }
                        full("tools") {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                                PrimaryButton(stringResource(CoreR.string.hyg_so_add_titles), Icons.Rounded.Add, onClick = { open = ListSheet.ADD }, modifier = Modifier.weight(1f))
                                SecondaryButton(stringResource(CoreR.string.hyg_so_members), onClick = { open = ListSheet.MEMBERS }, icon = Icons.Rounded.Group, modifier = Modifier.weight(1f))
                            }
                        }
                        if (state.items.isEmpty()) {
                            full("empty") { CalmEmpty(Icons.Rounded.AutoAwesome, stringResource(CoreR.string.hyg_so_list_empty_edit)) }
                        }
                        editableItems(state.items, actions)
                        full("danger") {
                            Column(Modifier.padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (info.canDelete) DangerButton(stringResource(CoreR.string.hyg_so_delete_list), Icons.Rounded.DeleteOutline) { open = ListSheet.DELETE }
                                if (info.role == UserList.ROLE_COLLABORATOR) DangerButton(stringResource(CoreR.string.hyg_so_leave_list), Icons.AutoMirrored.Rounded.Logout) { open = ListSheet.LEAVE }
                            }
                        }
                    } else {
                        if (info.members.size > 1) {
                            full("members") { MembersLine(info.members) { open = ListSheet.MEMBERS } }
                        }
                        if (state.items.isEmpty() && !state.loading) {
                            full("empty") { CalmEmpty(Icons.Rounded.AutoAwesome, stringResource(CoreR.string.hyg_so_list_empty)) }
                        }
                        items(state.items, key = { it.id }) { card ->
                            Column {
                                PosterTile(card, "list-${card.id}", null, object : RowActions {
                                    override fun open(card: Card, row: io.github.steffenbb.lanterntv.api.model.Row?, sharedKey: String?) = actions.open(card)
                                }, fill = true)
                                Spacer(Modifier.height(6.dp))
                                Text(card.title, style = Type.label, color = LanternColors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
    when (open) {
        ListSheet.ADD -> HygSheet({ open = null }) { AddTitlesSheet(state, actions) }
        ListSheet.MEMBERS -> HygSheet({ open = null }) { if (info != null) MembersSheet(info, friends, actions) }
        ListSheet.DELETE -> HygSheet({ open = null }) {
            ConfirmContent(
                stringResource(CoreR.string.hyg_so_delete_list_question, info?.name.orEmpty()),
                stringResource(CoreR.string.hyg_so_delete_list_hint),
                stringResource(CoreR.string.hyg_so_delete_list),
                onConfirm = {
                    open = null
                    actions.delete()
                },
                onCancel = { open = null },
            )
        }
        ListSheet.LEAVE -> HygSheet({ open = null }) {
            val owner = info?.members?.firstOrNull { it.owner }?.name ?: info?.owner.orEmpty()
            ConfirmContent(
                stringResource(CoreR.string.hyg_so_leave_list_question, info?.name.orEmpty()),
                stringResource(CoreR.string.hyg_so_leave_list_hint, owner),
                stringResource(CoreR.string.hyg_so_leave_list),
                onConfirm = {
                    open = null
                    actions.leave()
                },
                onCancel = { open = null },
            )
        }
        null -> Unit
    }
}

private fun LazyGridScope.full(key: String, content: @Composable () -> Unit) {
    item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }
}

/** Name, description, AI filter chips + refresh button, and "12 titler · Din liste". */
@Composable
private fun ListHeader(info: UserList, shown: Int, actions: ListPageActions = ListPageActions.None) {
    Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        info.description?.let { Text(it, style = Type.body, color = LanternColors.textMuted, maxLines = 3, overflow = TextOverflow.Ellipsis) }
        val owner = info.members.firstOrNull { it.owner }?.name ?: info.owner.orEmpty()
        val role = when {
            info.isAi -> stringResource(CoreR.string.hyg_so_ai_badge)
            info.role == UserList.ROLE_OWNER -> stringResource(CoreR.string.hyg_so_role_owner)
            info.role == UserList.ROLE_COLLABORATOR -> stringResource(CoreR.string.hyg_so_role_collaborator, owner)
            info.role == UserList.ROLE_VIEWER -> stringResource(CoreR.string.hyg_so_role_viewer, owner)
            info.role == UserList.ROLE_SMART -> stringResource(CoreR.string.hyg_so_role_smart)
            else -> null
        }
        val count = pluralStringResource(CoreR.plurals.hyg_w_titles_count, maxOf(info.count, shown), maxOf(info.count, shown))
        val aiMedia = if (info.isAi) when (info.aiMediaType?.lowercase()) {
            "movie" -> stringResource(CoreR.string.hyg_so_ai_media_movie)
            "tv" -> stringResource(CoreR.string.hyg_so_ai_media_tv)
            else -> stringResource(CoreR.string.hyg_so_ai_media_both)
        } else null
        val aiUpdated = if (info.isAi) info.aiLastRefreshed?.takeIf { it.isNotBlank() }?.let { raw ->
            stringResource(CoreR.string.hyg_so_ai_refreshed, raw.take(16).replace('T', ' '))
        } else null
        Text(listOfNotNull(count, role, aiMedia, aiUpdated).joinToString(" · "), style = Type.meta, color = LanternColors.textFaint)
        if (info.isAi) {
            if (info.aiChips.isNotEmpty()) {
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(info.aiChips.size) { i ->
                        val chip = info.aiChips[i]
                        Text(
                            chip.label,
                            style = Type.label,
                            color = LanternColors.text,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(LanternColors.surface2)
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(CoreR.string.hyg_so_ai_auto_hint), style = Type.label, color = LanternColors.textFaint, modifier = Modifier.weight(1f))
                if (info.editable) {
                    SecondaryButton(stringResource(CoreR.string.hyg_so_ai_refresh), onClick = actions::refreshAi, icon = Icons.Rounded.AutoAwesome)
                }
            }
        }
    }
}

/** Avatars of who is on the list, "Med Mette og Bo"; opens "Deltagere". */
@Composable
private fun MembersLine(members: List<ListMember>, onOpen: () -> Unit) {
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(LanternColors.surface)
            .combinedClickable(role = Role.Button, onClick = onOpen)
            .padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AvatarStack(members.map { it.name to it.avatar }, size = 26.dp)
        Spacer(Modifier.width(8.dp))
        Text(stringResource(CoreR.string.hyg_so_shared_with, namesLine(members.map { it.name })), style = Type.meta, color = LanternColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** "Mette", "Mette og Bo", "Mette, Bo og Anna". */
@Composable
internal fun namesLine(names: List<String>): String {
    val and = if (io.github.steffenbb.lanterntv.phone.ui.currentLanguage() == "da") "og" else "and"
    return when (names.size) {
        0 -> ""
        1 -> names[0]
        else -> names.dropLast(1).joinToString(", ") + " $and " + names.last()
    }
}

@Composable
private fun EditFields(info: UserList, actions: ListPageActions) {
    var name by rememberSaveable(info.id, info.name) { mutableStateOf(info.name) }
    var description by rememberSaveable(info.id, info.description) { mutableStateOf(info.description.orEmpty()) }
    var aiPrompt by rememberSaveable(info.id, info.aiPrompt) { mutableStateOf(info.aiPrompt.orEmpty()) }
    val changed = name.trim() != info.name && name.isNotBlank() || description.trim() != info.description.orEmpty()
    val promptChanged = info.isAi && aiPrompt.trim() != info.aiPrompt.orEmpty() && aiPrompt.isNotBlank()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 4.dp)) {
        Text(stringResource(CoreR.string.hyg_so_name), style = Type.label, color = LanternColors.textMuted)
        SocialField(name, { name = it.take(255) }, stringResource(CoreR.string.hyg_so_name))
        Text(stringResource(CoreR.string.hyg_so_description), style = Type.label, color = LanternColors.textMuted)
        SocialField(description, { description = it.take(2000) }, stringResource(CoreR.string.hyg_so_description_hint), singleLine = false)
        if (changed) {
            PrimaryButton(stringResource(CoreR.string.hyg_so_save), null, onClick = { actions.save(name, description) }, modifier = Modifier.fillMaxWidth())
        }
        if (info.isAi) {
            Spacer(Modifier.height(4.dp))
            Text(stringResource(CoreR.string.hyg_so_ai_edit_prompt), style = Type.label, color = LanternColors.textMuted)
            SocialField(aiPrompt, { aiPrompt = it.take(400) }, stringResource(CoreR.string.hyg_so_ai_prompt_hint), singleLine = false)
            if (promptChanged) {
                PrimaryButton(stringResource(CoreR.string.hyg_so_save), Icons.Rounded.AutoAwesome, onClick = { actions.saveAiPrompt(aiPrompt) }, modifier = Modifier.fillMaxWidth())
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .clip(TileShape)
                .background(LanternColors.surface)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(CoreR.string.hyg_so_show_on_home), style = Type.body, color = LanternColors.text)
                Text(stringResource(CoreR.string.hyg_so_show_on_home_hint), style = Type.label, color = LanternColors.textFaint)
            }
            androidx.compose.material3.Switch(
                checked = info.showOnHome,
                onCheckedChange = actions::toggleShowOnHome,
            )
        }
    }
}

private val EditRowHeight = 76.dp

/**
 * The titles while editing: hold the handle and drag to move (the row
 * follows the finger and lands where it is let go), or the arrows; the
 * cross takes a title off.
 */
private fun LazyGridScope.editableItems(items: List<Card>, actions: ListPageActions) {
    itemsIndexed(items, key = { _, card -> "edit-${card.id}" }) { index, card ->
        val rowPx = with(LocalDensity.current) { (EditRowHeight + 8.dp).toPx() }
        var dragY by remember(card.id) { mutableFloatStateOf(0f) }
        var dragging by remember(card.id) { mutableStateOf(false) }
        val dragHint = stringResource(CoreR.string.hyg_so_drag)
        Row(
            Modifier
                .fillMaxWidth()
                .height(EditRowHeight)
                .zIndex(if (dragging) 1f else 0f)
                .graphicsLayer {
                    translationY = if (dragging) dragY else 0f
                    shadowElevation = if (dragging) 12f else 0f
                    shape = TileShape
                    clip = true
                }
                .background(if (dragging) LanternColors.surface2 else LanternColors.surface)
                .padding(end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(40.dp, EditRowHeight)
                    .semantics { contentDescription = dragHint }
                    .pointerInput(card.id, index, items.size) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                dragging = true
                                dragY = 0f
                            },
                            onDrag = { change, amount ->
                                change.consume()
                                dragY += amount.y
                            },
                            onDragEnd = {
                                val to = (index + (dragY / rowPx).roundToInt()).coerceIn(0, items.size - 1)
                                dragging = false
                                dragY = 0f
                                if (to != index) actions.move(index, to)
                            },
                            onDragCancel = {
                                dragging = false
                                dragY = 0f
                            },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.DragIndicator, null, tint = LanternColors.textFaint) }
            HygImage(card.artwork.poster, card.artwork.thumbHash, card.title, Modifier.size(40.dp, 60.dp).clip(RoundedCornerShape(6.dp)))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(card.title, style = Type.body.copy(fontWeight = FontWeight.Medium), color = LanternColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val meta = listOfNotNull(card.year?.toString()) + card.meta.take(1)
                if (meta.isNotEmpty()) Text(meta.joinToString(" · "), style = Type.meta, color = LanternColors.textMuted, maxLines = 1)
            }
            RoundIcon(Icons.Rounded.KeyboardArrowUp, stringResource(CoreR.string.hyg_so_move_up), { actions.move(index, index - 1) }, enabled = index > 0)
            RoundIcon(Icons.Rounded.KeyboardArrowDown, stringResource(CoreR.string.hyg_so_move_down), { actions.move(index, index + 1) }, enabled = index < items.size - 1)
            RoundIcon(Icons.Rounded.Close, stringResource(CoreR.string.hyg_so_remove_from_list, card.title), { actions.remove(card) }, tint = LanternColors.accentDeep)
        }
    }
}

@Composable
private fun DangerButton(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(50))
            .border(1.dp, LanternColors.accentDeep.copy(alpha = 0.6f), RoundedCornerShape(50))
            .combinedClickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = LanternColors.accentDeep, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = Type.body.copy(fontWeight = FontWeight.SemiBold), color = LanternColors.accentDeep)
    }
}

/** "Tilføj titler": search, then + on a result (✓ when it is on the list). */
@Composable
fun AddTitlesSheet(state: ListEditorUiState, actions: ListPageActions) {
    var text by rememberSaveable { mutableStateOf(state.query) }
    val ids = state.ids
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
        Text(stringResource(CoreR.string.hyg_so_add_titles), style = Type.rowTitle, color = LanternColors.text, modifier = Modifier.padding(horizontal = Gutter, vertical = 6.dp))
        SocialField(
            text,
            {
                text = it
                actions.query(it)
            },
            stringResource(CoreR.string.hyg_so_search_titles),
            Modifier.padding(horizontal = Gutter),
            leading = Icons.Rounded.Search,
        )
        Spacer(Modifier.height(8.dp))
        Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
            if (state.searching && state.results.isEmpty()) {
                repeat(3) { Skeleton(Modifier.padding(horizontal = Gutter, vertical = 6.dp).fillMaxWidth().height(56.dp)) }
            }
            state.results.forEach { card ->
                val on = card.id in ids
                Row(
                    Modifier
                        .fillMaxWidth()
                        .combinedClickable(enabled = !on, role = Role.Button, onClick = { actions.add(card) })
                        .padding(horizontal = Gutter, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HygImage(card.artwork.poster, card.artwork.thumbHash, card.title, Modifier.size(38.dp, 57.dp).clip(RoundedCornerShape(6.dp)))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(card.title, style = Type.body.copy(fontWeight = FontWeight.Medium), color = LanternColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        card.year?.let { Text(it.toString(), style = Type.meta, color = LanternColors.textMuted) }
                    }
                    if (on) {
                        Icon(Icons.Rounded.CheckCircle, stringResource(CoreR.string.hyg_so_on_list), tint = LanternColors.success, modifier = Modifier.size(24.dp))
                    } else {
                        Box(Modifier.size(32.dp).clip(CircleShape).background(LanternColors.accentGradient), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Add, null, tint = LanternColors.onAccent, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }
}

/** "Deltagere": who is on the list; the owner adds friends and removes people. */
@Composable
fun MembersSheet(info: UserList, friends: List<FriendRef>?, actions: ListPageActions) {
    val on = info.members.mapTo(HashSet()) { it.username }
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
        Text(stringResource(CoreR.string.hyg_so_members), style = Type.rowTitle, color = LanternColors.text, modifier = Modifier.padding(horizontal = Gutter, vertical = 6.dp))
        Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
            info.members.forEach { member ->
                PersonLine(member.name, member.avatar, if (member.owner) stringResource(CoreR.string.hyg_so_owner) else "@" + member.username) {
                    if (info.canManage && !member.owner) {
                        RoundIcon(Icons.Rounded.Close, stringResource(CoreR.string.hyg_so_dismiss), { actions.collaborator(member.username, false) }, tint = LanternColors.accentDeep)
                    }
                }
            }
            if (info.canManage) {
                Text(stringResource(CoreR.string.hyg_so_add_from_friends), style = Type.label, color = LanternColors.textMuted, modifier = Modifier.padding(horizontal = Gutter).padding(top = 14.dp, bottom = 4.dp))
                val addable = friends?.filterNot { it.username in on }
                when {
                    addable == null -> Skeleton(Modifier.padding(horizontal = Gutter, vertical = 6.dp).fillMaxWidth().height(44.dp))
                    addable.isEmpty() -> Text(stringResource(CoreR.string.hyg_so_no_friends_to_add), style = Type.meta, color = LanternColors.textFaint, modifier = Modifier.padding(horizontal = Gutter, vertical = 6.dp))
                    else -> addable.forEach { friend ->
                        PersonLine(friend.name, friend.avatar, "@" + friend.username, onClick = { actions.collaborator(friend.username, true) }) {
                            Icon(Icons.Rounded.PersonAdd, stringResource(CoreR.string.hyg_so_add_friend), tint = LanternColors.accent, modifier = Modifier.padding(10.dp).size(22.dp))
                        }
                    }
                }
            } else {
                Text(stringResource(CoreR.string.hyg_so_only_owner_manages), style = Type.meta, color = LanternColors.textFaint, modifier = Modifier.padding(horizontal = Gutter, vertical = 10.dp))
            }
        }
    }
}

/** A person: avatar, name, a small line, and [trailing]. */
@Composable
internal fun PersonLine(name: String, avatar: String?, line: String?, onClick: (() -> Unit)? = null, trailing: @Composable () -> Unit = {}) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.combinedClickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = Gutter, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(name, avatar, 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = Type.body.copy(fontWeight = FontWeight.Medium), color = LanternColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            line?.let { Text(it, style = Type.meta.copy(fontSize = 12.5.sp), color = LanternColors.textFaint, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        trailing()
    }
}

/** The status bar's height, for panes drawn without their own top inset. */
@Composable
internal fun statusTop(): Dp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
