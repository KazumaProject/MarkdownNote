package com.kazumaproject.markdownnote

import com.kazumaproject.markdownnote.other.VerticalTextLayouter
import com.kazumaproject.markdownnote.other.VerticalTextLayouter.GlyphOrientation
import com.kazumaproject.markdownnote.other.VerticalTextLayouter.VerticalToken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VerticalTextLayouterTest {

    @Test
    fun classifiesJapanesePunctuationBracketsAndSmallKana() {
        assertEquals(GlyphOrientation.ROTATE_90, VerticalTextLayouter.classifyChar('ー'))
        assertEquals(GlyphOrientation.ROTATE_90, VerticalTextLayouter.classifyChar('「'))
        assertEquals(GlyphOrientation.ROTATE_90, VerticalTextLayouter.classifyChar('」'))
        assertEquals(GlyphOrientation.TOP_RIGHT_PUNCT, VerticalTextLayouter.classifyChar('、'))
        assertEquals(GlyphOrientation.TOP_RIGHT_PUNCT, VerticalTextLayouter.classifyChar('。'))
        assertEquals(GlyphOrientation.SMALL_KANA, VerticalTextLayouter.classifyChar('っ'))
        assertEquals(GlyphOrientation.SMALL_KANA, VerticalTextLayouter.classifyChar('ゃ'))
        assertEquals(GlyphOrientation.UPRIGHT, VerticalTextLayouter.classifyChar('漢'))
    }

    @Test
    fun tokenizeStripsRubyAndCombinesTwoDigitNumbersOnly() {
        val tokens = VerticalTextLayouter.tokenize("｜散歩《さんぽ》15分と2026年")
        assertEquals(VerticalToken.Single("散", GlyphOrientation.UPRIGHT), tokens[0])
        assertEquals(VerticalToken.Single("歩", GlyphOrientation.UPRIGHT), tokens[1])
        assertEquals(VerticalToken.CombinedDigits("15"), tokens[2])
        assertTrue(tokens.any { it == VerticalToken.Single("2", GlyphOrientation.UPRIGHT) })
    }

    @Test
    fun parseVerticalBlocksPreservesTaskLineIndexAndWrapsColumns() {
        val md = "# 題\n- [ ] 項目一\n- [x] 項目二"
        val blocks = VerticalTextLayouter.parseVerticalBlocks(md, skipFirstLine = false)
        assertEquals(3, blocks.size)
        assertTrue(blocks[0].isHeading)
        assertEquals(1, blocks[1].taskLineIndex)
        assertEquals(false, blocks[1].taskChecked)
        assertEquals(2, blocks[2].taskLineIndex)
        assertEquals(true, blocks[2].taskChecked)

        val cols = VerticalTextLayouter.wrapTokensIntoColumns(
            VerticalTextLayouter.tokenize("あいうえおかき"),
            maxTokensPerColumn = 3
        )
        assertEquals(3, cols.size)
        assertEquals(3, cols[0].size)
        assertEquals(1, cols[2].size)
    }
}
