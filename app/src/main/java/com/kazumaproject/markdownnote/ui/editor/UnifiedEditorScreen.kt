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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.kazumaproject.emojipicker.other.Constants as EmojiConstants
import com.kazumaproject.markdownnote.R
import com.kazumaproject.markdownnote.database.v2.UnifiedNoteEntity
import com.kazumaproject.markdownnote.di.MarkwonProvider
import com.kazumaproject.markdownnote.model.EditorMode
import com.kazumaproject.markdownnote.model.StickyColor
import com.kazumaproject.markdownnote.model.VerticalFontStyle
import com.kazumaproject.markdownnote.model.VerticalPaperStyle
import com.kazumaproject.markdownnote.model.VerticalTextSize
import com.kazumaproject.markdownnote.model.WritingDirection
import com.kazumaproject.markdownnote.other.MarkdownUtils
import com.kazumaproject.markdownnote.other.MarkdownUtils.MarkdownFormatAction
import com.kazumaproject.markdownnote.other.VerticalStyleConfig
import com.kazumaproject.markdownnote.ui.components.MarkwonPreview
import com.kazumaproject.markdownnote.ui.components.VerticalMarkdownWebView
import com.kazumaproject.markdownnote.ui.components.rememberMarkdownPreview
import com.kazumaproject.markdownnote.ui.theme.LocalStickyPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun UnifiedEditorScreen(
    note: UnifiedNoteEntity,
    draftBody: String,
    editorMode: EditorMode,
    saveStatusText: String,
    markwonProvider: MarkwonProvider,
    verticalFontStyle: VerticalFontStyle = VerticalFontStyle.MINCHO,
    verticalPaperStyle: VerticalPaperStyle = VerticalPaperStyle.WASHI,
    verticalTextSize: VerticalTextSize = VerticalTextSize.MEDIUM,
    onBack: () -> Unit,
    onBodyChange: (String) -> Unit,
    onModeChange: (EditorMode) -> Unit,
    onToggleDirection: () -> Unit = {},
    onVerticalFontChange: (VerticalFontStyle) -> Unit = {},
    onVerticalPaperChange: (VerticalPaperStyle) -> Unit = {},
    onVerticalSizeChange: (VerticalTextSize) -> Unit = {},
    onEmojiChange: (Int) -> Unit,
    onStickyColorChange: (StickyColor) -> Unit,
    onTogglePin: () -> Unit,
    onToggleBookmark: () -> Unit,
    onToggleTaskOccurrence: (Int) -> Unit,
    onToggleTaskLine: (Int) -> Unit = {},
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

    val onEdit: (TextFieldValue) -> Unit = { updated ->
        val changed = updated.text != textFieldValue.text
        textFieldValue = updated
        if (changed) onBodyChange(updated.text)
    }

    val body = textFieldValue.text
    val isVertical = note.writingDirectionEnum == WritingDirection.VERTICAL
    val preview = if (isVertical || editorMode == EditorMode.EDIT) null else key(note.id, markwon) {
        rememberMarkdownPreview(markwon, body)
    }
    // A task index belongs to one revision of the source. Ignore taps on an old preview.
    val toggleTask = onToggleTaskOccurrence.takeIf { preview?.source == body }

    val verticalStyle = remember(verticalFontStyle, verticalPaperStyle, verticalTextSize, palette.isDark, tokens) {
        fun androidx.compose.ui.graphics.Color.toHex(): String =
            String.format(Locale.US, "#%06X", 0xFFFFFF and this.toArgb())
        VerticalStyleConfig(
            fontStyle = verticalFontStyle,
            paperStyle = verticalPaperStyle,
            textSizePx = verticalTextSize.px,
            isDark = palette.isDark,
            backgroundHex = tokens.container.toHex(),
            textHex = tokens.content.toHex(),
            subTextHex = tokens.subContent.toHex(),
            accentHex = tokens.accent.toHex(),
            borderHex = tokens.border.toHex()
        )
    }

    // A floating IME can show its compact input strip over the toolbar while
    // reporting zero bottom inset. Use the target so normal keyboard animations
    // that start at zero still rely on imePadding.
    val floatingIme = WindowInsets.isImeVisible &&
        WindowInsets.imeAnimationTarget.getBottom(LocalDensity.current) == 0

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
            .padding(bottom = if (floatingIme) 80.dp else 0.dp)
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

            // Direction toggle pill (横 / 縦)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isVertical) tokens.accent else tokens.content.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, if (isVertical) tokens.accent else tokens.border),
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onToggleDirection)
            ) {
                Text(
                    text = if (isVertical) {
                        stringResource(R.string.writing_dir_vertical_short)
                    } else {
                        stringResource(R.string.writing_dir_horizontal_short)
                    },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isVertical) {
                        if (palette.isDark) MaterialTheme.colorScheme.onPrimary else androidx.compose.ui.graphics.Color.White
                    } else {
                        tokens.content
                    },
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                )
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
            var stats by remember(note.id) { mutableStateOf(MarkdownUtils.TaskStats(0, 0)) }
            var charCount by remember(note.id) { mutableStateOf(0) }
            LaunchedEffect(note.id, body, isVertical) {
                withContext(Dispatchers.Default) {
                    val t = MarkdownUtils.countTasks(body)
                    val c = if (isVertical) MarkdownUtils.countJapaneseChars(body) else 0
                    stats = t
                    charCount = c
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isVertical) {
                    val sheets = String.format(Locale.US, "%.1f", MarkdownUtils.genkoSheetCount(charCount))
                    Text(
                        text = if (isJapanese) "${charCount}文字 · 原稿${sheets}枚" else "${charCount} chars · ${sheets}p",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.subContent
                    )
                }
                if (stats.total > 0) {
                    Text(
                        text = "✓ ${stats.done}/${stats.total}",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.accent
                    )
                }
            }
        }

        HorizontalDivider(color = tokens.content.copy(alpha = 0.1f))

        // Main Content Area
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            // Keep the same editor when splitting the screen, including its layout,
            // selection, scroll position and IME connection.
            val split = editorMode == EditorMode.SPLIT
            val sideBySide = split && maxWidth >= 600.dp
            val pane = Modifier
                .fillMaxWidth(if (sideBySide) 0.5f else 1f)
                .fillMaxHeight(if (split && !sideBySide) 0.5f else 1f)

            if (editorMode != EditorMode.PREVIEW) {
                val editorAlign = if (isVertical && split) Alignment.BottomEnd else Alignment.TopStart
                EditorTextArea(
                    value = textFieldValue,
                    onValueChange = onEdit,
                    textColor = tokens.content,
                    hintColor = tokens.subContent,
                    cursorColor = tokens.accent,
                    modifier = pane.align(editorAlign)
                )
            }
            if (editorMode != EditorMode.EDIT) {
                if (isVertical) {
                    // Hybrid vertical writing places live vertical preview at top/start and native editor below/end
                    val previewAlign = if (split) Alignment.TopStart else Alignment.Center
                    Box(modifier = pane.align(previewAlign)) {
                        key(note.id) {
                            VerticalMarkdownWebView(
                                markdown = body,
                                style = verticalStyle,
                                preserveScrollOnEdit = true,
                                onToggleTaskLine = onToggleTaskLine,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                } else {
                    val padding = when {
                        sideBySide -> PaddingValues(14.dp)
                        split -> PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                        else -> PaddingValues(horizontal = 18.dp, vertical = 14.dp)
                    }
                    Box(modifier = pane.align(Alignment.BottomEnd).padding(padding)) {
                        MarkwonPreview(
                            markwon = markwon,
                            preview = preview,
                            textColor = tokens.content,
                            linkColor = tokens.accent,
                            onToggleTask = toggleTask,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
            if (sideBySide) {
                Box(Modifier.align(Alignment.Center).width(1.dp).fillMaxHeight().background(tokens.border))
            } else if (split) {
                HorizontalDivider(modifier = Modifier.align(Alignment.Center), color = tokens.border)
            }
        }

        // Quick Markdown Formatting Toolbar (or Vertical Typography Reader Bar in Preview mode)
        if (editorMode != EditorMode.PREVIEW) {
            val actions = if (isVertical) {
                listOf(
                    MarkdownFormatAction.KAGI to "「」",
                    MarkdownFormatAction.NIJU_KAGI to "『』",
                    MarkdownFormatAction.ELLIPSIS to "……",
                    MarkdownFormatAction.DASH to "——",
                    MarkdownFormatAction.RUBY to if (isJapanese) "ルビ" else "Ruby",
                    MarkdownFormatAction.H1 to "H1",
                    MarkdownFormatAction.H2 to "H2",
                    MarkdownFormatAction.TASK to "☑",
                    MarkdownFormatAction.QUOTE to "引用",
                    MarkdownFormatAction.BOLD to "B"
                )
            } else {
                listOf(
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
            }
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
        } else if (isVertical) {
            // Vertical reader typography bar (scrollable so narrow screens never clip labels)
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(tokens.content.copy(alpha = 0.06f))
                    .padding(vertical = 7.dp),
                contentPadding = PaddingValues(horizontal = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        VerticalFontStyle.entries.forEach { font ->
                            val active = verticalFontStyle == font
                            CompactOptionChip(
                                label = if (isJapanese) font.labelJa else font.labelEn,
                                active = active,
                                activeColor = tokens.accent,
                                textColor = tokens.content,
                                onClick = { onVerticalFontChange(font) }
                            )
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        VerticalPaperStyle.entries.forEach { paper ->
                            val active = verticalPaperStyle == paper
                            CompactOptionChip(
                                label = if (isJapanese) paper.labelJa else paper.labelEn,
                                active = active,
                                activeColor = tokens.accent,
                                textColor = tokens.content,
                                onClick = { onVerticalPaperChange(paper) }
                            )
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        VerticalTextSize.entries.forEach { sz ->
                            val active = verticalTextSize == sz
                            CompactOptionChip(
                                label = if (isJapanese) sz.labelJa else sz.labelEn,
                                active = active,
                                activeColor = tokens.accent,
                                textColor = tokens.content,
                                onClick = { onVerticalSizeChange(sz) }
                            )
                        }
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
private fun CompactOptionChip(
    label: String,
    active: Boolean,
    activeColor: androidx.compose.ui.graphics.Color,
    textColor: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (active) activeColor.copy(alpha = 0.2f) else androidx.compose.ui.graphics.Color.Transparent,
        border = BorderStroke(1.dp, if (active) activeColor else textColor.copy(alpha = 0.16f)),
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            color = if (active) activeColor else textColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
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
    val placeholder = stringResource(R.string.markdown_hint)
    AndroidView(
        factory = { NumberedNoteEditor(it) },
        modifier = modifier,
        update = { editor ->
            if (editor.hint != placeholder) editor.hint = placeholder
            editor.onEdit = onValueChange
            editor.bind(value, textColor.toArgb(), hintColor.toArgb(), cursorColor.toArgb())
        },
        onRelease = { it.onEdit = null }
    )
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
