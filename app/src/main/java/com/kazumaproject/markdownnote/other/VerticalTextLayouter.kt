package com.kazumaproject.markdownnote.other

/**
 * Pure Kotlin vertical Japanese text layout engine for lightweight native rendering
 * (Tanzaku Floating Sticky Note Canvas & Glance Home Screen Widget Bitmaps).
 */
object VerticalTextLayouter {

    enum class GlyphOrientation {
        UPRIGHT,
        ROTATE_90,
        TOP_RIGHT_PUNCT,
        SMALL_KANA
    }

    sealed class VerticalToken {
        data class Single(val ch: String, val orientation: GlyphOrientation) : VerticalToken()
        data class CombinedDigits(val digits: String) : VerticalToken()
    }

    data class VerticalBlock(
        val tokens: List<VerticalToken>,
        val isHeading: Boolean = false,
        val taskLineIndex: Int? = null,
        val taskChecked: Boolean = false
    )

    private const val ROTATE_90_CHARS =
        "ー〜～…‥—―－‐「」『』（）【】《》〈〉〔〕［］｛｝[](){}-=_:：;；/／"
    private const val TOP_RIGHT_PUNCT_CHARS = "、。，．"
    private const val SMALL_KANA_CHARS = "ぁぃぅぇぉっゃゅょゎァィゥェォッャュョヮヵヶ"

    fun classifyChar(ch: Char): GlyphOrientation = when {
        ch in TOP_RIGHT_PUNCT_CHARS -> GlyphOrientation.TOP_RIGHT_PUNCT
        ch in ROTATE_90_CHARS -> GlyphOrientation.ROTATE_90
        ch in SMALL_KANA_CHARS -> GlyphOrientation.SMALL_KANA
        else -> GlyphOrientation.UPRIGHT
    }

    fun tokenize(text: String): List<VerticalToken> {
        val clean = MarkdownUtils.stripRubyToBase(text)
        val out = ArrayList<VerticalToken>(clean.length)
        var i = 0
        while (i < clean.length) {
            val ch = clean[i]
            // Combine standalone 2-digit ASCII numbers into Tate-chu-yoko
            if (ch in '0'..'9') {
                var j = i
                while (j < clean.length && clean[j] in '0'..'9') j++
                val len = j - i
                if (len == 2) {
                    out.add(VerticalToken.CombinedDigits(clean.substring(i, j)))
                    i = j
                    continue
                } else {
                    for (k in i until j) {
                        out.add(VerticalToken.Single(clean[k].toString(), GlyphOrientation.UPRIGHT))
                    }
                    i = j
                    continue
                }
            }

            if (Character.isHighSurrogate(ch) && i + 1 < clean.length && Character.isLowSurrogate(clean[i + 1])) {
                out.add(VerticalToken.Single(clean.substring(i, i + 2), GlyphOrientation.UPRIGHT))
                i += 2
                continue
            }

            out.add(VerticalToken.Single(ch.toString(), classifyChar(ch)))
            i++
        }
        return out
    }

    fun parseVerticalBlocks(
        body: String,
        skipFirstLine: Boolean = false,
        maxBlocks: Int = 16
    ): List<VerticalBlock> {
        val rawBlocks = MarkdownUtils.parseStickyPreviewBlocks(
            body = body,
            skipFirstLine = skipFirstLine,
            maxBlocks = maxBlocks
        )
        return rawBlocks.mapNotNull { block ->
            when (block) {
                is MarkdownUtils.StickyPreviewBlock.Heading -> {
                    val tokens = tokenize(block.text)
                    if (tokens.isEmpty()) null else VerticalBlock(tokens = tokens, isHeading = true)
                }
                is MarkdownUtils.StickyPreviewBlock.TaskItem -> {
                    VerticalBlock(
                        tokens = tokenize(block.text),
                        taskLineIndex = block.lineIndex,
                        taskChecked = block.checked
                    )
                }
                is MarkdownUtils.StickyPreviewBlock.Paragraph -> {
                    val tokens = tokenize(block.text)
                    if (tokens.isEmpty()) null else VerticalBlock(tokens = tokens)
                }
            }
        }
    }

    /**
     * Wraps a list of tokens into vertical columns from right to left given max glyphs per column.
     */
    fun wrapTokensIntoColumns(
        tokens: List<VerticalToken>,
        maxTokensPerColumn: Int
    ): List<List<VerticalToken>> {
        val cap = maxTokensPerColumn.coerceAtLeast(1)
        if (tokens.isEmpty()) return emptyList()
        val columns = mutableListOf<List<VerticalToken>>()
        var start = 0
        while (start < tokens.size) {
            val end = (start + cap).coerceAtMost(tokens.size)
            columns.add(tokens.subList(start, end))
            start = end
        }
        return columns
    }
}
