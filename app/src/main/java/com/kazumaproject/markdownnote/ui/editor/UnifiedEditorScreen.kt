package com.kazumaproject.markdownnote.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as emojiGridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kazumaproject.emojipicker.other.Constants as EmojiConstants
import com.kazumaproject.markdownnote.R
import com.kazumaproject.markdownnote.database.v2.UnifiedNoteEntity
import com.kazumaproject.markdownnote.di.MarkwonProvider
import com.kazumaproject.markdownnote.model.EditorMode
import com.kazumaproject.markdownnote.model.StickyColor
import com.kazumaproject.markdownnote.other.MarkdownUtils
import com.kazumaproject.markdownnote.other.MarkdownUtils.MarkdownFormatAction
import com.kazumaproject.markdownnote.ui.components.MarkwonPreview
import com.kazumaproject.markdownnote.ui.theme.LocalStickyPalette

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnifiedEditorScreen(
    note: UnifiedNoteEntity,
    draftBody: String,
    editorMode: EditorMode,
    saveStatusText: String,
    markwonProvider: MarkwonProvider,
    onBack: () -> Unit,
    onBodyChange: (String) -> Unit,
    onModeChange: (EditorMode) -> Unit,
    onEmojiChange: (Int) -> Unit,
    onStickyColorChange: (StickyColor) -> Unit,
    onTogglePin: () -> Unit,
    onToggleBookmark: () -> Unit,
    onToggleTaskOccurrence: (Int) -> Unit,
    onFloatNote: () -> Unit,
    onPinToWidget: () -> Unit,
    onExport: (ext: String, mime: String) -> Unit,
    onMoveToTrash: () -> Unit
) {
    BackHandler(onBack = onBack)

    val palette = LocalStickyPalette.current
    val tokens = palette.get(note.stickyColorEnum)
    val markwon = remember(markwonProvider, palette.isDark) {
        markwonProvider.forTheme(palette.isDark)
    }
    val isJapanese = LocalConfiguration.current.locales[0].language == "ja"

    var textFieldValue by remember(note.id) {
        mutableStateOf(TextFieldValue(text = draftBody, selection = TextRange(draftBody.length)))
    }
    LaunchedEffect(draftBody) {
        if (draftBody != textFieldValue.text) {
            val safeCursor = textFieldValue.selection.end.coerceIn(0, draftBody.length)
            textFieldValue = TextFieldValue(text = draftBody, selection = TextRange(safeCursor))
        }
    }

    var showEmojiSheet by remember { mutableStateOf(false) }
    var showColorBar by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.container)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Unified Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.back_button),
                    tint = tokens.content
                )
            }

            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(tokens.content.copy(alpha = 0.08f))
                    .border(1.dp, tokens.border, RoundedCornerShape(11.dp))
                    .clickable { showEmojiSheet = true },
                contentAlignment = Alignment.Center
            ) {
                Text(text = MarkdownUtils.safeEmojiString(note.emojiUnicode), fontSize = 19.sp)
            }

            Spacer(Modifier.weight(1f))

            // Segmented Edit | Preview | Split control
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(tokens.content.copy(alpha = 0.08f))
                    .border(1.dp, tokens.border, RoundedCornerShape(12.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                ModeSegment(
                    label = if (isJapanese) "編集" else "Edit",
                    selected = editorMode == EditorMode.EDIT,
                    selectedBg = tokens.accent,
                    selectedFg = if (palette.isDark) MaterialTheme.colorScheme.onPrimary else androidx.compose.ui.graphics.Color.White,
                    unselectedFg = tokens.subContent,
                    onClick = { onModeChange(EditorMode.EDIT) }
                )
                ModeSegment(
                    label = if (isJapanese) "表示" else "View",
                    selected = editorMode == EditorMode.PREVIEW,
                    selectedBg = tokens.accent,
                    selectedFg = if (palette.isDark) MaterialTheme.colorScheme.onPrimary else androidx.compose.ui.graphics.Color.White,
                    unselectedFg = tokens.subContent,
                    onClick = { onModeChange(EditorMode.PREVIEW) }
                )
                ModeSegment(
                    label = if (isJapanese) "分割" else "Split",
                    selected = editorMode == EditorMode.SPLIT,
                    selectedBg = tokens.accent,
                    selectedFg = if (palette.isDark) MaterialTheme.colorScheme.onPrimary else androidx.compose.ui.graphics.Color.White,
                    unselectedFg = tokens.subContent,
                    onClick = { onModeChange(EditorMode.SPLIT) }
                )
            }

            Spacer(Modifier.weight(1f))

            // Sticky Color Toggle Dot
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(tokens.accent)
                    .border(2.dp, tokens.content.copy(alpha = 0.25f), CircleShape)
                    .clickable { showColorBar = !showColorBar }
            )

            IconButton(onClick = onFloatNote) {
                Icon(
                    imageVector = Icons.Rounded.Layers,
                    contentDescription = stringResource(R.string.float_sticky),
                    tint = tokens.content,
                    modifier = Modifier.size(20.dp)
                )
            }

            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "More",
                        tint = tokens.content
                    )
                }
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(if (note.isPinned) "Unpin" else "Pin note") },
                        leadingIcon = { Icon(Icons.Rounded.PushPin, contentDescription = null) },
                        onClick = { showMenu = false; onTogglePin() }
                    )
                    DropdownMenuItem(
                        text = { Text(if (note.isBookmarked) "Remove like" else "Like note") },
                        leadingIcon = {
                            Icon(
                                if (note.isBookmarked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = null
                            )
                        },
                        onClick = { showMenu = false; onToggleBookmark() }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.pin_to_widget)) },
                        leadingIcon = { Icon(Icons.Rounded.Widgets, contentDescription = null) },
                        onClick = { showMenu = false; onPinToWidget() }
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("Export .md") },
                        leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                        onClick = { showMenu = false; onExport("md", "text/markdown") }
                    )
                    DropdownMenuItem(
                        text = { Text("Export .txt") },
                        leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                        onClick = { showMenu = false; onExport("txt", "text/plain") }
                    )
                    DropdownMenuItem(
                        text = { Text("Export .html") },
                        leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                        onClick = { showMenu = false; onExport("html", "text/html") }
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.delete_note),
                                color = MaterialTheme.colorScheme.error
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        },
                        onClick = { showMenu = false; onMoveToTrash() }
                    )
                }
            }
        }

        // Expandable Sticky Color Swatch Bar
        if (showColorBar) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(tokens.content.copy(alpha = 0.05f))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StickyColor.entries.forEach { colorOption ->
                    val swatchTokens = palette.get(colorOption)
                    val selected = note.stickyColorEnum == colorOption
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(swatchTokens.container)
                            .border(
                                width = if (selected) 2.5.dp else 1.2.dp,
                                color = if (selected) swatchTokens.accent else swatchTokens.border,
                                shape = CircleShape
                            )
                            .clickable {
                                onStickyColorChange(colorOption)
                                showColorBar = false
                            }
                    )
                }
            }
        }

        // Status Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(tokens.accent)
                )
                Text(
                    text = saveStatusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.subContent
                )
            }
            val stats = remember(textFieldValue.text) { MarkdownUtils.countTasks(textFieldValue.text) }
            if (stats.total > 0) {
                Text(
                    text = "✓ ${stats.done}/${stats.total}",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.accent
                )
            }
        }

        HorizontalDivider(color = tokens.content.copy(alpha = 0.1f))

        // Main Content Area
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val isWide = maxWidth >= 600.dp

            when (editorMode) {
                EditorMode.EDIT -> {
                    EditorTextArea(
                        value = textFieldValue,
                        onValueChange = {
                            textFieldValue = it
                            onBodyChange(it.text)
                        },
                        textColor = tokens.content,
                        hintColor = tokens.subContent,
                        cursorColor = tokens.accent,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                EditorMode.PREVIEW -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 14.dp)
                    ) {
                        MarkwonPreview(
                            markwon = markwon,
                            markdown = textFieldValue.text,
                            textColor = tokens.content,
                            linkColor = tokens.accent,
                            onToggleTask = onToggleTaskOccurrence,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                EditorMode.SPLIT -> {
                    if (isWide) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            EditorTextArea(
                                value = textFieldValue,
                                onValueChange = {
                                    textFieldValue = it
                                    onBodyChange(it.text)
                                },
                                textColor = tokens.content,
                                hintColor = tokens.subContent,
                                cursorColor = tokens.accent,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .fillMaxHeight()
                                    .background(tokens.border)
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .verticalScroll(rememberScrollState())
                                    .padding(14.dp)
                            ) {
                                MarkwonPreview(
                                    markwon = markwon,
                                    markdown = textFieldValue.text,
                                    textColor = tokens.content,
                                    linkColor = tokens.accent,
                                    onToggleTask = onToggleTaskOccurrence,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxSize()) {
                            EditorTextArea(
                                value = textFieldValue,
                                onValueChange = {
                                    textFieldValue = it
                                    onBodyChange(it.text)
                                },
                                textColor = tokens.content,
                                hintColor = tokens.subContent,
                                cursorColor = tokens.accent,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                            )
                            HorizontalDivider(color = tokens.border)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                MarkwonPreview(
                                    markwon = markwon,
                                    markdown = textFieldValue.text,
                                    textColor = tokens.content,
                                    linkColor = tokens.accent,
                                    onToggleTask = onToggleTaskOccurrence,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
        }

        // Quick Markdown Formatting Toolbar
        if (editorMode != EditorMode.PREVIEW) {
            val actions = listOf(
                MarkdownFormatAction.H1 to "H1",
                MarkdownFormatAction.H2 to "H2",
                MarkdownFormatAction.BOLD to "B",
                MarkdownFormatAction.ITALIC to "I",
                MarkdownFormatAction.TASK to "☑",
                MarkdownFormatAction.BULLET to "•",
                MarkdownFormatAction.CODE to "</>",
                MarkdownFormatAction.QUOTE to "“”",
                MarkdownFormatAction.TABLE to if (isJapanese) "表" else "Tbl",
                MarkdownFormatAction.MATH to "∑"
            )
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(tokens.content.copy(alpha = 0.06f))
                    .padding(vertical = 8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(actions) { (action, label) ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = tokens.container,
                        border = BorderStroke(1.dp, tokens.border),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                val result = MarkdownUtils.applyMarkdownFormat(
                                    text = textFieldValue.text,
                                    selStart = textFieldValue.selection.start,
                                    selEnd = textFieldValue.selection.end,
                                    action = action
                                )
                                textFieldValue = TextFieldValue(
                                    text = result.text,
                                    selection = TextRange(result.selectionStart, result.selectionEnd)
                                )
                                onBodyChange(result.text)
                            }
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.content,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        }
    }

    if (showEmojiSheet) {
        EmojiPickerBottomSheet(
            onDismiss = { showEmojiSheet = false },
            onSelect = { codepoint ->
                onEmojiChange(codepoint)
                showEmojiSheet = false
            }
        )
    }
}

@Composable
private fun ModeSegment(
    label: String,
    selected: Boolean,
    selectedBg: androidx.compose.ui.graphics.Color,
    selectedFg: androidx.compose.ui.graphics.Color,
    unselectedFg: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) selectedBg else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) selectedFg else unselectedFg
        )
    }
}

@Composable
private fun EditorTextArea(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    textColor: androidx.compose.ui.graphics.Color,
    hintColor: androidx.compose.ui.graphics.Color,
    cursorColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        if (value.text.isEmpty()) {
            Text(
                text = stringResource(R.string.markdown_hint),
                style = TextStyle(
                    color = hintColor.copy(alpha = 0.7f),
                    fontSize = 15.sp,
                    fontFamily = FontFamily.Monospace
                )
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            textStyle = TextStyle(
                color = textColor,
                fontSize = 15.sp,
                lineHeight = 23.sp,
                fontFamily = FontFamily.Monospace
            ),
            cursorBrush = SolidColor(cursorColor),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 420.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EmojiPickerBottomSheet(
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit
) {
    val categories = remember {
        listOf(
            "Popular" to listOf(
                0x1F4A1, 0x1F4CC, 0x1F680, 0x1F4DA, 0x1F4C5, 0x1F6D2, 0x2705, 0x1F9E0,
                0x1F3AF, 0x1F527, 0x2615, 0x2728, 0x1F41B, 0x1F3B5, 0x1F4DD, 0x1F525,
                0x1F4BB, 0x1F4CA, 0x1F308, 0x2B50, 0x2764, 0x1F3E0, 0x2708, 0x1F393
            ),
            "Smileys" to EmojiConstants.EMOJI_LIST_SMILEYS_PEOPLE.map { it.unicode }.take(120),
            "Nature" to EmojiConstants.EMOJI_LIST_ANIMALS_NATURE.map { it.unicode }.take(120),
            "Food" to EmojiConstants.EMOJI_LIST_FOOD_DRINK.map { it.unicode }.take(120)
        )
    }
    var selectedTab by remember { mutableStateOf(0) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 20.dp)
        ) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(categories.indices.toList()) { idx ->
                    FilterChip(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        label = { Text(categories[idx].first) }
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            LazyVerticalGrid(
                columns = GridCells.Fixed(8),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
            ) {
                emojiGridItems(categories[selectedTab].second) { codepoint ->
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelect(codepoint) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = MarkdownUtils.safeEmojiString(codepoint), fontSize = 24.sp)
                    }
                }
            }
        }
    }
}
