package com.kazumaproject.markdownnote.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import com.kazumaproject.markdownnote.other.VerticalTextLayouter
import com.kazumaproject.markdownnote.other.VerticalTextLayouter.GlyphOrientation
import com.kazumaproject.markdownnote.other.VerticalTextLayouter.VerticalToken

/**
 * Renders crisp vertical Japanese text into a bounded Bitmap for Jetpack Glance Widgets
 * (since Android RemoteViews/Glance does not support CSS `writing-mode: vertical-rl`).
 */
object VerticalStickyBitmapRenderer {

    private const val WIDTH_PX = 420
    private const val HEIGHT_PX = 420

    fun render(
        body: String,
        textColor: Int,
        subColor: Int,
        accentColor: Int,
        maxColumns: Int = 8
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(WIDTH_PX, HEIGHT_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val blocks = VerticalTextLayouter.parseVerticalBlocks(
            body = body,
            skipFirstLine = true,
            maxBlocks = 10
        ).ifEmpty {
            if (body.isNotBlank()) {
                VerticalTextLayouter.parseVerticalBlocks(
                    body = body,
                    skipFirstLine = false,
                    maxBlocks = 10
                )
            } else {
                emptyList()
            }
        }

        val glyphSize = 30f
        val stepY = glyphSize * 1.18f
        val colSpacing = 44f
        val topMargin = 26f
        val rightMargin = WIDTH_PX - 28f
        val maxTokensPerCol = ((HEIGHT_PX - topMargin * 2) / stepY).toInt().coerceAtLeast(6)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = glyphSize
            textAlign = Paint.Align.CENTER
            typeface = Typeface.SERIF
        }
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = 2.5f
        }
        val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = 2.8f
        }
        val checkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3.2f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = Color.WHITE
        }
        val metrics = paint.fontMetrics
        val baselineOffset = -(metrics.ascent + metrics.descent) / 2f

        var curX = rightMargin
        var drawnCols = 0

        if (blocks.isEmpty()) {
            paint.color = subColor
            val emptyCols = VerticalTextLayouter.tokenize("タップして編集")
            var y = topMargin + glyphSize * 0.5f
            for (tok in emptyCols) {
                if (tok is VerticalToken.Single) {
                    canvas.drawText(tok.ch, curX, y + baselineOffset, paint)
                }
                y += stepY
            }
            return bitmap
        }

        outer@ for (block in blocks) {
            val isTask = block.taskLineIndex != null
            val cap = if (isTask) (maxTokensPerCol - 1).coerceAtLeast(4) else maxTokensPerCol
            val cols = VerticalTextLayouter.wrapTokensIntoColumns(block.tokens, cap)
            for ((colIdx, tokens) in cols.withIndex()) {
                if (drawnCols >= maxColumns || curX < 24f) break@outer

                val color = when {
                    block.taskChecked -> subColor
                    block.isHeading -> accentColor
                    else -> textColor
                }
                paint.color = color
                paint.typeface = if (block.isHeading) {
                    Typeface.create(Typeface.SERIF, Typeface.BOLD)
                } else {
                    Typeface.SERIF
                }

                var curY = topMargin + glyphSize * 0.5f
                if (isTask && colIdx == 0) {
                    val half = 11f
                    val rect = RectF(curX - half, curY - half, curX + half, curY + half)
                    if (block.taskChecked) {
                        boxPaint.style = Paint.Style.FILL
                        boxPaint.color = accentColor
                        canvas.drawRoundRect(rect, 5f, 5f, boxPaint)
                        val checkPath = Path().apply {
                            moveTo(curX - 6f, curY)
                            lineTo(curX - 1.5f, curY + 5f)
                            lineTo(curX + 6.5f, curY - 4.5f)
                        }
                        canvas.drawPath(checkPath, checkPaint)
                    } else {
                        boxPaint.style = Paint.Style.STROKE
                        boxPaint.color = subColor
                        canvas.drawRoundRect(rect, 5f, 5f, boxPaint)
                    }
                    curY += stepY
                }

                val strikeStartY = curY - glyphSize * 0.3f
                for (token in tokens) {
                    if (curY > HEIGHT_PX - topMargin) break
                    when (token) {
                        is VerticalToken.CombinedDigits -> {
                            val orig = paint.textSize
                            paint.textSize = orig * 0.72f
                            canvas.drawText(token.digits, curX, curY + baselineOffset * 0.8f, paint)
                            paint.textSize = orig
                        }
                        is VerticalToken.Single -> {
                            when (token.orientation) {
                                GlyphOrientation.UPRIGHT ->
                                    canvas.drawText(token.ch, curX, curY + baselineOffset, paint)
                                GlyphOrientation.ROTATE_90 -> {
                                    canvas.save()
                                    canvas.translate(curX, curY)
                                    canvas.rotate(90f)
                                    canvas.drawText(token.ch, 0f, baselineOffset, paint)
                                    canvas.restore()
                                }
                                GlyphOrientation.TOP_RIGHT_PUNCT ->
                                    canvas.drawText(
                                        token.ch,
                                        curX + glyphSize * 0.34f,
                                        curY - glyphSize * 0.25f + baselineOffset,
                                        paint
                                    )
                                GlyphOrientation.SMALL_KANA ->
                                    canvas.drawText(
                                        token.ch,
                                        curX + glyphSize * 0.12f,
                                        curY - glyphSize * 0.08f + baselineOffset,
                                        paint
                                    )
                            }
                        }
                    }
                    curY += stepY
                }

                if (block.taskChecked && tokens.isNotEmpty()) {
                    linePaint.color = subColor
                    canvas.drawLine(curX, strikeStartY, curX, curY - stepY * 0.45f, linePaint)
                }

                curX -= colSpacing
                drawnCols++
            }
            curX -= 10f
        }

        return bitmap
    }
}
