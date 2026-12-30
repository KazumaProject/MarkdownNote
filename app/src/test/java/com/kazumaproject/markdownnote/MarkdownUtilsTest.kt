package com.kazumaproject.markdownnote

import com.kazumaproject.markdownnote.other.MarkdownUtils
import com.kazumaproject.markdownnote.other.MarkdownUtils.MarkdownFormatAction
import com.kazumaproject.markdownnote.other.MarkdownUtils.StickyPreviewBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownUtilsTest {

    @Test
    fun extractTitleAndExcerptStripMarkdown() {
        val md = """
            # **Project Plan**
            Quick *summary* with `code`
            - [ ] First task
            - [x] Second task
        """.trimIndent()

        assertEquals("Project Plan", MarkdownUtils.extractTitle(md))
        assertEquals("Quick summary with code · First task · Second task", MarkdownUtils.extractExcerpt(md))
    }

    @Test
    fun excerptSkipsTitleAndAddsEllipsisOnlyIfMoreTextFollows() {
        val body = "\n# Title\r\n\r\n**One**\n```\n|---|---|\nTwo"
        assertEquals("One · Two", MarkdownUtils.extractExcerpt(body, 9))
        assertEquals("One · Two…", MarkdownUtils.extractExcerpt("$body\nThree", 9))
        assertEquals("One …", MarkdownUtils.extractExcerpt(body, 4))
    }

    @Test
    fun countTasksIgnoresCodeBlocks() {
        val md = """
            # Tasks
            - [x] Done
            - [ ] Todo
            ```markdown
            - [x] Ignored inside code block
            ```
            - [X] Also done
        """.trimIndent()

        val stats = MarkdownUtils.countTasks(md)
        assertEquals(2, stats.done)
        assertEquals(3, stats.total)
    }

    @Test
    fun toggleTaskAtLineFlipsCheckedState() {
        val md = "# List\n- [ ] Milk\n- [x] Coffee"
        val toggled1 = MarkdownUtils.toggleTaskAtLine(md, 1)
        assertEquals("# List\n- [x] Milk\n- [x] Coffee", toggled1)
        val toggled2 = MarkdownUtils.toggleTaskAtLine(toggled1, 2)
        assertEquals("# List\n- [x] Milk\n- [ ] Coffee", toggled2)
    }

    @Test
    fun toggleTaskAtOccurrenceSkipsCodeBlocks() {
        val md = "```\n- [ ] skip\n```\n- [ ] real0\n- [x] real1"
        val updated = MarkdownUtils.toggleTaskAtOccurrence(md, 1)
        assertTrue(updated.contains("- [ ] skip"))
        assertTrue(updated.contains("- [ ] real0"))
        assertTrue(updated.contains("- [ ] real1"))
    }

    @Test
    fun taskToggleSkipsLiteralExamplesAndKeepsLineEndings() {
        val md = "# List\r\n~~~md\r\n- [ ] Example\r\n~~~\r\n- [ ] Actual\r\n"
        val expected = md.replace("[ ] Actual", "[x] Actual")
        assertEquals(expected, MarkdownUtils.toggleTaskAtOccurrence(md, 0))
        assertEquals(expected, MarkdownUtils.toggleTaskAtLine(md, 4))
        assertEquals(md, MarkdownUtils.toggleTaskAtLine(md, 2))
        assertEquals(MarkdownUtils.TaskStats(0, 1), MarkdownUtils.countTasks(md))
        val tasks = MarkdownUtils.parseStickyPreviewBlocks(md).filterIsInstance<StickyPreviewBlock.TaskItem>()
        assertEquals(listOf(StickyPreviewBlock.TaskItem(4, false, "Actual")), tasks)
    }

    @Test
    fun taskOccurrencesMatchRenderedListItems() {
        val md = "# Tasks\n- [ ]missing-space\n- [ ] First\n\n> 1. [x] Second\n\n- [ ] Third"
        assertEquals(md.replace("[ ] First", "[x] First"), MarkdownUtils.toggleTaskAtOccurrence(md, 0))
        assertEquals(md.replace("[x] Second", "[ ] Second"), MarkdownUtils.toggleTaskAtOccurrence(md, 1))
        assertEquals(md.replace("[ ] Third", "[x] Third"), MarkdownUtils.toggleTaskAtOccurrence(md, 2))
        assertEquals(MarkdownUtils.TaskStats(1, 3), MarkdownUtils.countTasks(md))
    }

    @Test
    fun taskToggleDoesNotOverwriteLinks() {
        val md = "- [x](https://example.com)\n- \\[ ] escaped\n- [ ] After"
        assertEquals(md.replace("[ ] escaped", "[x] escaped"), MarkdownUtils.toggleTaskAtOccurrence(md, 0))
        assertEquals(md.replace("[ ] After", "[x] After"), MarkdownUtils.toggleTaskAtOccurrence(md, 1))
        assertEquals(md, MarkdownUtils.toggleTaskAtLine(md, 0))
    }

    @Test
    fun entityEncodedCheckboxKeepsItsPositionInTheTaskList() {
        val md = "- &#91; &#93; encoded\n- [ ] next"
        assertEquals(md.replace("&#91; &#93;", "&#91;x&#93;"), MarkdownUtils.toggleTaskAtOccurrence(md, 0))
        assertEquals(md.replace("[ ] next", "[x] next"), MarkdownUtils.toggleTaskAtOccurrence(md, 1))
    }

    @Test
    fun formattingWrapsBackwardsSelection() {
        val result = MarkdownUtils.applyMarkdownFormat("hello world", 11, 6, MarkdownFormatAction.BOLD)
        assertEquals("hello **world**", result.text)
        assertEquals(result.text.length, result.selectionStart)
    }

    @Test
    fun parseStickyPreviewBlocksMapsLineIndices() {
        val md = "# Groceries\n## Dairy\n- [ ] Milk\n- [x] Butter\nNote line"
        val blocks = MarkdownUtils.parseStickyPreviewBlocks(md, skipFirstLine = true, maxBlocks = 10)
        assertEquals(4, blocks.size)
        assertTrue(blocks[0] is StickyPreviewBlock.Heading)
        val task0 = blocks[1] as StickyPreviewBlock.TaskItem
        assertEquals(2, task0.lineIndex)
        assertFalse(task0.checked)
        val task1 = blocks[2] as StickyPreviewBlock.TaskItem
        assertEquals(3, task1.lineIndex)
        assertTrue(task1.checked)
        assertTrue(blocks[3] is StickyPreviewBlock.Paragraph)
    }

    @Test
    fun applyMarkdownFormatWrapsSelection() {
        val result = MarkdownUtils.applyMarkdownFormat(
            text = "hello world",
            selStart = 6,
            selEnd = 11,
            action = MarkdownFormatAction.BOLD
        )
        assertEquals("hello **world**", result.text)
        assertEquals(result.text.length, result.selectionStart)
    }

    @Test
    fun applyMarkdownFormatInsertsTaskOnNewline() {
        val result = MarkdownUtils.applyMarkdownFormat(
            text = "# Title",
            selStart = 7,
            selEnd = 7,
            action = MarkdownFormatAction.TASK
        )
        assertEquals("# Title\n- [ ] ", result.text)
    }

    @Test
    fun safeEmojiStringFallsBackOnInvalidCodepoint() {
        assertEquals("\uD83D\uDCA1", MarkdownUtils.safeEmojiString(-1))
        assertEquals("\uD83D\uDCA1", MarkdownUtils.safeEmojiString(0x999999))
        assertEquals("\uD83D\uDE80", MarkdownUtils.safeEmojiString(0x1F680))
    }

    @Test
    fun stripsRubyAndCountsJapaneseCharactersForGenko() {
        val md = "# 冬の｜散歩道《さんぽみち》\n\n朝の｜空気《くうき》を吸う。"
        assertEquals("冬の散歩道", MarkdownUtils.extractTitle(md))
        assertEquals(13, MarkdownUtils.countJapaneseChars(md))
        assertEquals(0.5, MarkdownUtils.genkoSheetCount(200), 0.001)
    }

    @Test
    fun appliesVerticalJapaneseFormatActions() {
        val kagi = MarkdownUtils.applyMarkdownFormat("言葉", 0, 2, MarkdownFormatAction.KAGI)
        assertEquals("「言葉」", kagi.text)

        val ruby = MarkdownUtils.applyMarkdownFormat("漢字", 0, 2, MarkdownFormatAction.RUBY)
        assertEquals("｜漢字《かんじ》", ruby.text)
    }
}
