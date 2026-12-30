package com.kazumaproject.markdownnote.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items as gridItems
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kazumaproject.markdownnote.R
import com.kazumaproject.markdownnote.database.v2.UnifiedNoteEntity
import com.kazumaproject.markdownnote.model.HomeFilter
import com.kazumaproject.markdownnote.model.HomeLayoutMode
import com.kazumaproject.markdownnote.model.NoteStatus
import com.kazumaproject.markdownnote.model.StickyColor
import com.kazumaproject.markdownnote.model.WritingDirection
import com.kazumaproject.markdownnote.other.MarkdownUtils
import com.kazumaproject.markdownnote.ui.MainUiState
import com.kazumaproject.markdownnote.ui.theme.LocalStickyPalette
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    uiState: MainUiState,
    onSearchQueryChange: (String) -> Unit,
    onSelectFilter: (HomeFilter) -> Unit,
    onToggleLayout: () -> Unit,
    onCycleTheme: () -> Unit,
    onOpenNote: (String) -> Unit,
    onCreateNote: () -> Unit,
    onCreateQuickSticky: () -> Unit,
    onFloatNote: (String) -> Unit,
    onTogglePin: (String) -> Unit,
    onToggleBookmark: (String) -> Unit,
    onMoveToTrash: (String) -> Unit,
    onRestoreNote: (String) -> Unit,
    onDeletePermanently: (String) -> Unit,
    onImportTextFile: () -> Unit,
    onImportJsonBackup: () -> Unit,
    onSaveJsonBackup: () -> Unit,
    onLaunchQuickFloating: () -> Unit,
    onOpenSettings: () -> Unit,
    onUndoSnackbar: () -> Unit,
    onDismissSnackbar: () -> Unit
) {
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val isJapanese = LocalConfiguration.current.locales[0].language == "ja"
    var deleteConfirmNoteId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(uiState.snackbarEvent) {
        val event = uiState.snackbarEvent ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = event.message,
            actionLabel = if (event.undoNoteId != null) {
                if (isJapanese) "元に戻す" else "Undo"
            } else null,
            duration = SnackbarDuration.Short
        )
        if (result == SnackbarResult.ActionPerformed) {
            onUndoSnackbar()
        } else {
            onDismissSnackbar()
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = MaterialTheme.colorScheme.surface,
                drawerContentColor = MaterialTheme.colorScheme.onSurface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 20.dp)
                ) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (isJapanese) "絵文字・付箋・Markdown" else "Emoji · Sticky · Markdown",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(8.dp))
                NavigationDrawerItem(
                    label = { Text(stringResource(R.string.read_md)) },
                    icon = { Icon(Icons.Rounded.Description, contentDescription = null) },
                    selected = false,
                    onClick = {
                        scope.launch { drawerState.close() }
                        onImportTextFile()
                    },
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
                NavigationDrawerItem(
                    label = { Text(stringResource(R.string.start_backup)) },
                    icon = { Icon(Icons.Rounded.Save, contentDescription = null) },
                    selected = false,
                    onClick = {
                        scope.launch { drawerState.close() }
                        onSaveJsonBackup()
                    },
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
                NavigationDrawerItem(
                    label = { Text(stringResource(R.string.load_backup)) },
                    icon = { Icon(Icons.Rounded.FolderOpen, contentDescription = null) },
                    selected = false,
                    onClick = {
                        scope.launch { drawerState.close() }
                        onImportJsonBackup()
                    },
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
                NavigationDrawerItem(
                    label = { Text(stringResource(R.string.launch_floating_sticky)) },
                    icon = { Icon(Icons.Rounded.Layers, contentDescription = null) },
                    selected = false,
                    onClick = {
                        scope.launch { drawerState.close() }
                        onLaunchQuickFloating()
                    },
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 8.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                NavigationDrawerItem(
                    label = { Text(stringResource(R.string.main_menu_setting)) },
                    icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                    selected = false,
                    onClick = {
                        scope.launch { drawerState.close() }
                        onOpenSettings()
                    },
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            }
        }
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            floatingActionButton = {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.navigationBarsPadding()
                ) {
                    SmallFloatingActionButton(
                        onClick = onCreateQuickSticky,
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.StickyNote2,
                            contentDescription = stringResource(R.string.quick_sticky)
                        )
                    }
                    ExtendedFloatingActionButton(
                        onClick = onCreateNote,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        shape = RoundedCornerShape(18.dp),
                        icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                        text = {
                            Text(
                                text = stringResource(R.string.new_note),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    )
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(bottom = innerPadding.calculateBottomPadding())
            ) {
                // Top Search & Controls Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shadowElevation = 2.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                Icon(
                                    imageVector = Icons.Rounded.Menu,
                                    contentDescription = stringResource(R.string.main_menu_draft),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (uiState.searchQuery.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.query_hint),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                BasicTextField(
                                    value = uiState.searchQuery,
                                    onValueChange = onSearchQueryChange,
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            if (uiState.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchQueryChange("") }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shadowElevation = 2.dp
                    ) {
                        IconButton(
                            onClick = onToggleLayout,
                            modifier = Modifier.size(50.dp)
                        ) {
                            Icon(
                                imageVector = if (uiState.homeLayoutMode == HomeLayoutMode.GRID) {
                                    Icons.Rounded.ViewAgenda
                                } else {
                                    Icons.Rounded.GridView
                                },
                                contentDescription = stringResource(R.string.toggle_layout),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shadowElevation = 2.dp
                    ) {
                        IconButton(
                            onClick = onCycleTheme,
                            modifier = Modifier.size(50.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Palette,
                                contentDescription = stringResource(R.string.cycle_theme),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                // Horizontal Filter & Emoji Chips
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item {
                        HomeFilterChip(
                            label = "${stringResource(R.string.all_notes)} ${uiState.activeCount}",
                            selected = uiState.homeFilter == HomeFilter.All,
                            onClick = { onSelectFilter(HomeFilter.All) }
                        )
                    }
                    item {
                        HomeFilterChip(
                            label = "♥ ${stringResource(R.string.bookmarked_notes)}",
                            selected = uiState.homeFilter == HomeFilter.Bookmarked,
                            onClick = { onSelectFilter(HomeFilter.Bookmarked) }
                        )
                    }
                    item {
                        HomeFilterChip(
                            label = "📌 ${stringResource(R.string.pinned_notes)}",
                            selected = uiState.homeFilter == HomeFilter.Pinned,
                            onClick = { onSelectFilter(HomeFilter.Pinned) }
                        )
                    }
                    item {
                        val verticalLabel = if (uiState.verticalCount > 0) {
                            "${stringResource(R.string.writing_dir_vertical)} ${uiState.verticalCount}"
                        } else {
                            stringResource(R.string.writing_dir_vertical)
                        }
                        HomeFilterChip(
                            label = verticalLabel,
                            selected = uiState.homeFilter == HomeFilter.Vertical,
                            onClick = { onSelectFilter(HomeFilter.Vertical) }
                        )
                    }
                    item {
                        val draftLabel = if (uiState.draftCount > 0) {
                            "${stringResource(R.string.draft_notes)} ${uiState.draftCount}"
                        } else {
                            stringResource(R.string.draft_notes)
                        }
                        HomeFilterChip(
                            label = draftLabel,
                            selected = uiState.homeFilter == HomeFilter.Drafts,
                            onClick = { onSelectFilter(HomeFilter.Drafts) }
                        )
                    }
                    item {
                        HomeFilterChip(
                            label = stringResource(R.string.trash_notes),
                            selected = uiState.homeFilter == HomeFilter.Trash,
                            onClick = { onSelectFilter(HomeFilter.Trash) }
                        )
                    }
                    if (uiState.emojiCounts.isNotEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(22.dp)
                                    .background(MaterialTheme.colorScheme.outline)
                            )
                        }
                        items(uiState.emojiCounts, key = { "emoji_${it.unicode}" }) { item ->
                            val emoji = MarkdownUtils.safeEmojiString(item.unicode)
                            HomeFilterChip(
                                label = "$emoji ${item.count}",
                                selected = uiState.homeFilter == HomeFilter.EmojiCategory(item.unicode),
                                onClick = { onSelectFilter(HomeFilter.EmojiCategory(item.unicode)) }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Notes List or 2-Column Sticky Grid
                val notes = uiState.filteredNotes
                val showSections = uiState.homeFilter == HomeFilter.All && uiState.searchQuery.isBlank()
                val pinned = if (showSections) notes.filter { it.isPinned } else emptyList()
                val others = if (showSections) notes.filter { !it.isPinned } else notes

                if (notes.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(text = "📝", fontSize = 42.sp)
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = stringResource(R.string.empty_notes_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.empty_notes_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else if (uiState.homeLayoutMode == HomeLayoutMode.GRID) {
                    LazyVerticalStaggeredGrid(
                        columns = StaggeredGridCells.Fixed(2),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 14.dp,
                            end = 14.dp,
                            top = 2.dp,
                            bottom = 140.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalItemSpacing = 10.dp
                    ) {
                        if (pinned.isNotEmpty()) {
                            item(span = StaggeredGridItemSpan.FullLine) {
                                SectionLabel(stringResource(R.string.section_pinned))
                            }
                            gridItems(pinned, key = { it.id }) { note ->
                                NoteCard(
                                    note = note,
                                    isGrid = true,
                                    isJapanese = isJapanese,
                                    onClick = { onOpenNote(note.id) },
                                    onFloat = { onFloatNote(note.id) },
                                    onTogglePin = { onTogglePin(note.id) },
                                    onToggleBookmark = { onToggleBookmark(note.id) },
                                    onTrashOrDelete = {
                                        if (note.noteStatus == NoteStatus.TRASH) {
                                            deleteConfirmNoteId = note.id
                                        } else {
                                            onMoveToTrash(note.id)
                                        }
                                    },
                                    onRestore = { onRestoreNote(note.id) }
                                )
                            }
                        }
                        if (others.isNotEmpty()) {
                            if (pinned.isNotEmpty()) {
                                item(span = StaggeredGridItemSpan.FullLine) {
                                    SectionLabel(stringResource(R.string.section_recent))
                                }
                            }
                            gridItems(others, key = { it.id }) { note ->
                                NoteCard(
                                    note = note,
                                    isGrid = true,
                                    isJapanese = isJapanese,
                                    onClick = { onOpenNote(note.id) },
                                    onFloat = { onFloatNote(note.id) },
                                    onTogglePin = { onTogglePin(note.id) },
                                    onToggleBookmark = { onToggleBookmark(note.id) },
                                    onTrashOrDelete = {
                                        if (note.noteStatus == NoteStatus.TRASH) {
                                            deleteConfirmNoteId = note.id
                                        } else {
                                            onMoveToTrash(note.id)
                                        }
                                    },
                                    onRestore = { onRestoreNote(note.id) }
                                )
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 14.dp,
                            end = 14.dp,
                            top = 2.dp,
                            bottom = 140.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (pinned.isNotEmpty()) {
                            item { SectionLabel(stringResource(R.string.section_pinned)) }
                            items(pinned, key = { it.id }) { note ->
                                NoteCard(
                                    note = note,
                                    isGrid = false,
                                    isJapanese = isJapanese,
                                    onClick = { onOpenNote(note.id) },
                                    onFloat = { onFloatNote(note.id) },
                                    onTogglePin = { onTogglePin(note.id) },
                                    onToggleBookmark = { onToggleBookmark(note.id) },
                                    onTrashOrDelete = {
                                        if (note.noteStatus == NoteStatus.TRASH) {
                                            deleteConfirmNoteId = note.id
                                        } else {
                                            onMoveToTrash(note.id)
                                        }
                                    },
                                    onRestore = { onRestoreNote(note.id) }
                                )
                            }
                        }
                        if (others.isNotEmpty()) {
                            if (pinned.isNotEmpty()) {
                                item {
                                    Spacer(Modifier.height(4.dp))
                                    SectionLabel(stringResource(R.string.section_recent))
                                }
                            }
                            items(others, key = { it.id }) { note ->
                                NoteCard(
                                    note = note,
                                    isGrid = false,
                                    isJapanese = isJapanese,
                                    onClick = { onOpenNote(note.id) },
                                    onFloat = { onFloatNote(note.id) },
                                    onTogglePin = { onTogglePin(note.id) },
                                    onToggleBookmark = { onToggleBookmark(note.id) },
                                    onTrashOrDelete = {
                                        if (note.noteStatus == NoteStatus.TRASH) {
                                            deleteConfirmNoteId = note.id
                                        } else {
                                            onMoveToTrash(note.id)
                                        }
                                    },
                                    onRestore = { onRestoreNote(note.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val pendingDeleteId = deleteConfirmNoteId
    if (pendingDeleteId != null) {
        AlertDialog(
            onDismissRequest = { deleteConfirmNoteId = null },
            title = { Text(stringResource(R.string.delete_note_in_trash_title)) },
            text = { Text(stringResource(R.string.delete_note_in_trash_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteConfirmNoteId = null
                        onDeletePermanently(pendingDeleteId)
                    }
                ) {
                    Text(
                        text = if (isJapanese) "完全削除" else "Delete",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmNoteId = null }) {
                    Text(if (isJapanese) "キャンセル" else "Cancel")
                }
            }
        )
    }
}

@Composable
private fun HomeFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1
            )
        },
        shape = RoundedCornerShape(50),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
            containerColor = MaterialTheme.colorScheme.surface,
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = MaterialTheme.colorScheme.outlineVariant,
            selectedBorderColor = MaterialTheme.colorScheme.primary
        )
    )
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
    )
}

@Composable
private fun NoteCard(
    note: UnifiedNoteEntity,
    isGrid: Boolean,
    isJapanese: Boolean,
    onClick: () -> Unit,
    onFloat: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleBookmark: () -> Unit,
    onTrashOrDelete: () -> Unit,
    onRestore: () -> Unit
) {
    val palette = LocalStickyPalette.current
    val tokens = palette.get(note.stickyColorEnum)
    val title = remember(note.body) {
        MarkdownUtils.extractTitle(note.body, if (isJapanese) "無題のメモ" else "Untitled")
    }
    val excerpt = remember(note.body) { MarkdownUtils.extractExcerpt(note.body) }
    val taskStats = remember(note.body) { MarkdownUtils.countTasks(note.body) }
    val emoji = remember(note.emojiUnicode) { MarkdownUtils.safeEmojiString(note.emojiUnicode) }
    val timeLabel = remember(note.updatedAt, isJapanese) {
        MarkdownUtils.formatRelativeTime(note.updatedAt, isJapanese = isJapanese)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = tokens.container,
        border = BorderStroke(1.dp, tokens.border),
        shadowElevation = if (note.stickyColorEnum == StickyColor.NONE) 1.5.dp else 2.5.dp
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(tokens.content.copy(alpha = 0.08f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = emoji, fontSize = 20.sp)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            color = tokens.content,
                            maxLines = if (isGrid) 2 else 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (note.writingDirectionEnum == WritingDirection.VERTICAL) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(tokens.accent.copy(alpha = 0.16f))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.writing_dir_vertical_short),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.accent,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    if (excerpt.isNotEmpty()) {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = excerpt,
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.subContent,
                            maxLines = if (isGrid) 3 else 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = tokens.content.copy(alpha = 0.1f))
            Spacer(Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    if (taskStats.total > 0) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(tokens.accent.copy(alpha = 0.14f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "✓ ${taskStats.done}/${taskStats.total}",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.accent,
                                maxLines = 1
                            )
                        }
                    }
                    if (!isGrid || taskStats.total == 0) {
                        Text(
                            text = timeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.subContent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (note.noteStatus == NoteStatus.TRASH) {
                        IconButton(
                            onClick = onRestore,
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RestoreFromTrash,
                                contentDescription = stringResource(R.string.restore_note),
                                tint = tokens.accent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    } else {
                        IconButton(
                            onClick = onFloat,
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Layers,
                                contentDescription = stringResource(R.string.float_sticky),
                                tint = tokens.subContent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        IconButton(
                            onClick = onTogglePin,
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = "Pin",
                                tint = if (note.isPinned) tokens.accent else tokens.subContent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        if (!isGrid) {
                            IconButton(
                                onClick = onToggleBookmark,
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    imageVector = if (note.isBookmarked) {
                                        Icons.Rounded.Favorite
                                    } else {
                                        Icons.Rounded.FavoriteBorder
                                    },
                                    contentDescription = "Like",
                                    tint = if (note.isBookmarked) Color(0xFFEF4444) else tokens.subContent,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = onTrashOrDelete,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.delete_note),
                            tint = tokens.subContent,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}
