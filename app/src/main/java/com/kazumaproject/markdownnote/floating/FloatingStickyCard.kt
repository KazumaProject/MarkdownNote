package com.kazumaproject.markdownnote.floating

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kazumaproject.markdownnote.database.v2.UnifiedNoteEntity
import com.kazumaproject.markdownnote.model.FloatingWindowConfig
import com.kazumaproject.markdownnote.model.StickyColor
import com.kazumaproject.markdownnote.model.WritingDirection
import com.kazumaproject.markdownnote.other.MarkdownUtils
import com.kazumaproject.markdownnote.ui.theme.LocalStickyPalette

@Composable
fun FloatingStickyCard(
    note: UnifiedNoteEntity,
    config: FloatingWindowConfig,
    onDrag: (dx: Float, dy: Float) -> Unit,
    onResize: (dw: Float, dh: Float) -> Unit,
    onCycleOpacity: () -> Unit,
    onCycleColor: () -> Unit,
    onToggleDirection: () -> Unit = {},
    onToggleEditMode: () -> Unit,
    onToggleMinimize: () -> Unit,
    onClose: () -> Unit,
    onOpenInApp: () -> Unit,
    onToggleTaskLine: (lineIndex: Int) -> Unit,
    onBodyChange: (String) -> Unit
) {
    val palette = LocalStickyPalette.current
    val effectiveColor = if (note.stickyColorEnum == StickyColor.NONE) StickyColor.CREAM else note.stickyColorEnum
    val tokens = palette.get(effectiveColor)
    val emoji = remember(note.emojiUnicode) { MarkdownUtils.safeEmojiString(note.emojiUnicode) }
    val hostView = LocalView.current

    // Screen-absolute delta drag helper prevents coordinate feedback jitter when moving a WindowManager window
    val screenDragModifier: (Any) -> Modifier = { key ->
        Modifier.pointerInput(key) {
            val loc = IntArray(2)
            var lastRawX = 0f
            var lastRawY = 0f
            detectDragGestures(
                onDragStart = { startOffset ->
                    hostView.getLocationOnScreen(loc)
                    lastRawX = loc[0] + startOffset.x
                    lastRawY = loc[1] + startOffset.y
                },
                onDrag = { change, _ ->
                    change.consume()
                    hostView.getLocationOnScreen(loc)
                    val curRawX = loc[0] + change.position.x
                    val curRawY = loc[1] + change.position.y
                    val dx = curRawX - lastRawX
                    val dy = curRawY - lastRawY
                    lastRawX = curRawX
                    lastRawY = curRawY
                    onDrag(dx, dy)
                }
            )
        }
    }

    if (config.minimized) {
        Surface(
            modifier = Modifier
                .size(54.dp)
                .then(screenDragModifier(config.noteId))
                .clickable(onClick = onToggleMinimize),
            shape = CircleShape,
            color = tokens.container,
            border = BorderStroke(2.dp, tokens.accent),
            shadowElevation = 8.dp
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(text = emoji, fontSize = 24.sp)
            }
        }
        return
    }

    var localText by remember(note.id) { mutableStateOf(note.body) }
    LaunchedEffect(note.body, config.editMode) {
        if (!config.editMode && localText != note.body) {
            localText = note.body
        }
    }

    val isVertical = note.writingDirectionEnum == WritingDirection.VERTICAL
    val title = remember(note.body) { MarkdownUtils.extractTitle(note.body, "Sticky Note") }
    val blocks = remember(note.body, isVertical) {
        if (isVertical) emptyList() else MarkdownUtils.parseStickyPreviewBlocks(note.body, skipFirstLine = true, maxBlocks = 20)
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .alpha(config.opacity),
        shape = RoundedCornerShape(18.dp),
        color = tokens.container,
        border = BorderStroke(1.2.dp, tokens.border),
        shadowElevation = 10.dp
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Drag Handle Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(tokens.content.copy(alpha = 0.08f))
                    .then(screenDragModifier("hdr_${config.noteId}"))
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.DragIndicator,
                    contentDescription = "Drag",
                    tint = tokens.subContent,
                    modifier = Modifier.size(16.dp)
                )
                Text(text = emoji, fontSize = 15.sp)
                Spacer(Modifier.width(4.dp))
                Text(
                    text = title,
                    color = tokens.content,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Text(
                    text = if (isVertical) "縦" else "横",
                    color = if (isVertical) tokens.accent else tokens.subContent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onToggleDirection)
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                )

                if (config.widthDp >= 225) {
                    Text(
                        text = "${(config.opacity * 100).toInt()}%",
                        color = tokens.subContent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onCycleOpacity)
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .padding(horizontal = 3.dp)
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(tokens.accent)
                        .border(1.dp, tokens.content.copy(alpha = 0.3f), CircleShape)
                        .clickable(onClick = onCycleColor)
                )

                Icon(
                    imageVector = if (config.editMode) Icons.Rounded.Visibility else Icons.Rounded.Edit,
                    contentDescription = "Toggle edit mode",
                    tint = tokens.content,
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onToggleEditMode)
                        .padding(3.dp)
                )

                Icon(
                    imageVector = Icons.Rounded.Remove,
                    contentDescription = "Minimize",
                    tint = tokens.content,
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onToggleMinimize)
                        .padding(3.dp)
                )

                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close",
                    tint = tokens.content,
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onClose)
                        .padding(3.dp)
                )
            }

            HorizontalDivider(color = tokens.content.copy(alpha = 0.12f))

            // Body
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                if (config.editMode) {
                    BasicTextField(
                        value = localText,
                        onValueChange = {
                            localText = it
                            onBodyChange(it)
                        },
                        textStyle = TextStyle(
                            color = tokens.content,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            fontFamily = FontFamily.Monospace
                        ),
                        cursorBrush = SolidColor(tokens.accent),
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                    )
                } else if (isVertical) {
                    VerticalStickyCanvas(
                        body = note.body,
                        textColor = tokens.content,
                        subColor = tokens.subContent,
                        accentColor = tokens.accent,
                        onToggleTaskLine = onToggleTaskLine,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (blocks.isEmpty()) {
                            Text(
                                text = "Tap edit icon to write…",
                                color = tokens.subContent,
                                fontSize = 12.sp
                            )
                        } else {
                            blocks.forEach { block ->
                                when (block) {
                                    is MarkdownUtils.StickyPreviewBlock.TaskItem -> {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable { onToggleTaskLine(block.lineIndex) }
                                                .padding(vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (block.checked) {
                                                    Icons.Rounded.CheckBox
                                                } else {
                                                    Icons.Rounded.CheckBoxOutlineBlank
                                                },
                                                contentDescription = null,
                                                tint = if (block.checked) tokens.accent else tokens.subContent,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = block.text,
                                                color = if (block.checked) tokens.subContent else tokens.content,
                                                fontSize = 12.sp,
                                                textDecoration = if (block.checked) TextDecoration.LineThrough else TextDecoration.None
                                            )
                                        }
                                    }
                                    is MarkdownUtils.StickyPreviewBlock.Heading -> {
                                        Text(
                                            text = block.text,
                                            color = tokens.content,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    is MarkdownUtils.StickyPreviewBlock.Paragraph -> {
                                        Text(
                                            text = block.text,
                                            color = tokens.content.copy(alpha = 0.88f),
                                            fontSize = 12.sp,
                                            lineHeight = 17.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = tokens.content.copy(alpha = 0.12f))

            // Footer with Open in App + Resize Grip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onOpenInApp)
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = "Open in app",
                        tint = tokens.subContent,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "Open in app",
                        color = tokens.subContent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .pointerInput(config.noteId) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                onResize(dragAmount.x, dragAmount.y)
                            }
                        },
                    contentAlignment = Alignment.BottomEnd
                ) {
                    Text(text = "◢", fontSize = 11.sp, color = tokens.subContent)
                }
            }
        }
    }
}
