package com.kazumaproject.markdownnote.floating

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kazumaproject.markdownnote.other.VerticalTextLayouter
import com.kazumaproject.markdownnote.other.VerticalTextLayouter.GlyphOrientation
import com.kazumaproject.markdownnote.other.VerticalTextLayouter.VerticalToken

/**
 * Lightweight native Compose vertical-rl renderer for Tanzaku Floating Sticky Notes
 * (zero WebView overhead inside WindowManager overlays).
 */
@Composable
fun VerticalStickyCanvas(
    body: String,
    textColor: Color,
    subColor: Color,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onToggleTaskLine: (Int) -> Unit
) {
    val blocks = remember(body) {
        VerticalTextLayouter.parseVerticalBlocks(body = body, skipFirstLine = false, maxBlocks = 14)
    }
    if (blocks.isEmpty()) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(text = "縦メモ", color = subColor, fontSize = 12.sp)
        }
        return
    }

    val scrollState = rememberScrollState()
    var lastBlockCount by remember { mutableStateOf(0) }
    LaunchedEffect(blocks.size) {
        if (lastBlockCount == 0 || blocks.size > lastBlockCount) {
            val max = snapshotFlow { scrollState.maxValue }.first { it != Int.MAX_VALUE }
            if (max > 0) scrollState.scrollTo(max)
        }
        lastBlockCount = blocks.size
    }

    val density = LocalDensity.current
    val glyphPx = with(density) { 14.dp.toPx() }
    val stepY = glyphPx * 1.16f
    val colWidthDp = 24.dp

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val minContentWidth = maxWidth
        val usableHeightPx = with(density) { (maxHeight - 20.dp).coerceAtLeast(60.dp).toPx() }
        val maxTokensPerCol = (usableHeightPx / stepY).toInt().coerceAtLeast(4)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .horizontalScroll(scrollState)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(min = minContentWidth)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End)
            ) {
                // Vertical Japanese reads from right column to left column
                blocks.asReversed().forEach { block ->
                    val isTask = block.taskLineIndex != null
                    val cap = if (isTask) (maxTokensPerCol - 1).coerceAtLeast(3) else maxTokensPerCol
                    val columns = VerticalTextLayouter.wrapTokensIntoColumns(block.tokens, cap)
                    val colModifier = Modifier
                        .fillMaxHeight()
                        .then(
                            if (isTask) {
                                Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { block.taskLineIndex?.let(onToggleTaskLine) }
                            } else Modifier
                        )

                    Row(
                        modifier = colModifier,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        columns.asReversed().forEachIndexed { revIdx, colTokens ->
                            val isFirstColumnOfTask = isTask && revIdx == columns.lastIndex
                            Column(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .width(colWidthDp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                if (isFirstColumnOfTask) {
                                    Icon(
                                        imageVector = if (block.taskChecked) {
                                            Icons.Rounded.CheckBox
                                        } else {
                                            Icons.Rounded.CheckBoxOutlineBlank
                                        },
                                        contentDescription = null,
                                        tint = if (block.taskChecked) accentColor else subColor,
                                        modifier = Modifier
                                            .padding(bottom = 3.dp)
                                            .size(14.dp)
                                    )
                                }
                                VerticalColumnCanvas(
                                    tokens = colTokens,
                                    glyphPx = glyphPx,
                                    color = when {
                                        block.taskChecked -> subColor
                                        block.isHeading -> accentColor
                                        else -> textColor
                                    },
                                    isBold = block.isHeading,
                                    strikethrough = block.taskChecked,
                                    modifier = Modifier
                                        .width(colWidthDp)
                                        .height(with(density) { (colTokens.size * glyphPx * 1.18f + 10f).toDp() })
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VerticalColumnCanvas(
    tokens: List<VerticalToken>,
    glyphPx: Float,
    color: Color,
    isBold: Boolean,
    strikethrough: Boolean,
    modifier: Modifier = Modifier
) {
    val colorArgb = color.toArgb()
    val paint = remember(colorArgb, glyphPx, isBold) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = colorArgb
            textSize = glyphPx
            textAlign = Paint.Align.CENTER
            typeface = if (isBold) {
                Typeface.create(Typeface.SERIF, Typeface.BOLD)
            } else {
                Typeface.SERIF
            }
        }
    }
    val strikePaint = remember(colorArgb, strikethrough) {
        if (strikethrough) {
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = colorArgb
                strokeWidth = 2f
            }
        } else null
    }
    Canvas(modifier = modifier) {

        val centerX = size.width / 2f
        val stepY = glyphPx * 1.16f
        val metrics = paint.fontMetrics
        val baselineOffset = -(metrics.ascent + metrics.descent) / 2f

        drawIntoCanvas { canvas ->
            val nc = canvas.nativeCanvas
            var curY = glyphPx * 0.6f
            for (token in tokens) {
                when (token) {
                    is VerticalToken.CombinedDigits -> {
                        val origSize = paint.textSize
                        paint.textSize = origSize * 0.72f
                        nc.drawText(token.digits, centerX, curY + baselineOffset * 0.8f, paint)
                        paint.textSize = origSize
                    }
                    is VerticalToken.Single -> {
                        when (token.orientation) {
                            GlyphOrientation.UPRIGHT -> {
                                nc.drawText(token.ch, centerX, curY + baselineOffset, paint)
                            }
                            GlyphOrientation.ROTATE_90 -> {
                                nc.save()
                                nc.translate(centerX, curY)
                                nc.rotate(90f)
                                nc.drawText(token.ch, 0f, baselineOffset, paint)
                                nc.restore()
                            }
                            GlyphOrientation.TOP_RIGHT_PUNCT -> {
                                nc.drawText(
                                    token.ch,
                                    centerX + glyphPx * 0.36f,
                                    curY - glyphPx * 0.28f + baselineOffset,
                                    paint
                                )
                            }
                            GlyphOrientation.SMALL_KANA -> {
                                nc.drawText(
                                    token.ch,
                                    centerX + glyphPx * 0.12f,
                                    curY - glyphPx * 0.08f + baselineOffset,
                                    paint
                                )
                            }
                        }
                    }
                }
                curY += stepY
            }
            if (strikePaint != null && tokens.isNotEmpty()) {
                nc.drawLine(centerX, glyphPx * 0.2f, centerX, curY - stepY * 0.4f, strikePaint)
            }
        }
    }
}
