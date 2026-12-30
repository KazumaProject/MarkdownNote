package com.kazumaproject.markdownnote.other

import org.commonmark.node.ListItem
import org.commonmark.node.Paragraph
import org.commonmark.node.Text
import org.commonmark.parser.Parser
import org.commonmark.parser.block.BlockStart
import java.io.LineNumberReader
import java.io.StringReader

object MarkdownUtils {

    data class TaskStats(val done: Int, val total: Int)

    enum class MarkdownFormatAction {
        H1, H2, BOLD, ITALIC, TASK, BULLET, CODE, QUOTE, TABLE, MATH,
        KAGI, NIJU_KAGI, ELLIPSIS, DASH, RUBY
    }

    data class TextEditResult(
        val text: String,
        val selectionStart: Int,
        val selectionEnd: Int
    )

    sealed class StickyPreviewBlock {
        data class Heading(val text: String) : StickyPreviewBlock()
        data class TaskItem(val lineIndex: Int, val checked: Boolean, val text: String) : StickyPreviewBlock()
        data class Paragraph(val text: String) : StickyPreviewBlock()
    }

    // CommonMark decodes entities and escapes before Markwon inspects the text.
    private const val ENTITY = """&[#A-Za-z0-9]+;"""
    private val TASK_SOURCE_MARKER = Regex("""(?:\\?\[|$ENTITY)([xX\s]|$ENTITY)(?:\\?\]|$ENTITY)""")
    private val TASK_TEXT_MARKER = Regex("""\[[xX\s]\]\s+""")
    private val LINE_BREAK = Regex("\\r\\n?|\\n")
    private val TASK_LINE_REGEX = Regex("^(\\s*[-*+]\\s+\\[)([ xX])(\\])(.*)$")
    private val HEADING_PREFIX_REGEX = Regex("^#{1,6}\\s+")
    private val QUOTE_PREFIX_REGEX = Regex("^>\\s*")
    private val BULLET_PREFIX_REGEX = Regex("^\\s*[-*+]\\s+")
    private val BOLD_REGEX = Regex("\\*\\*(.+?)\\*\\*")
    private val ITALIC_REGEX = Regex("(?<!\\*)\\*(?!\\*)(.+?)(?<!\\*)\\*(?!\\*)")
    private val STRIKE_REGEX = Regex("~~(.+?)~~")
    private val INLINE_CODE_REGEX = Regex("`([^`]+)`")
    private val LINK_REGEX = Regex("\\[([^]]+)]\\([^)]+\\)")
    private val RUBY_EXPLICIT_REGEX = Regex("[｜|]([^《》\\r\\n]+)《([^《》\\r\\n]+)》")
    private val RUBY_KANJI_REGEX = Regex("([\\p{IsHan}々ヶヵ〆]+)《([^《》\\r\\n]+)》")
    private val TABLE_SEP_REGEX = Regex("^\\|?\\s*:?-{2,}:?(\\s*\\|\\s*:?-{2,}:?)+\\s*\\|?$")

    const val DEFAULT_EMOJI_CODEPOINT: Int = 0x1F4A1 // 💡

    fun safeEmojiString(unicode: Int): String {
        return if (Character.isValidCodePoint(unicode) && unicode > 0) {
            runCatching { String(Character.toChars(unicode)) }.getOrDefault("\uD83D\uDCA1")
        } else {
            "\uD83D\uDCA1"
        }
    }

    fun stripMarkdownLine(line: String): String {
        var s = line.trim()
        s = HEADING_PREFIX_REGEX.replace(s, "")
        s = QUOTE_PREFIX_REGEX.replace(s, "")
        val taskMatch = TASK_LINE_REGEX.matchEntire(s)
        if (taskMatch != null) {
            s = taskMatch.groupValues[4].trim()
        } else {
            s = BULLET_PREFIX_REGEX.replace(s, "")
        }
        s = LINK_REGEX.replace(s, "$1")
        s = RUBY_EXPLICIT_REGEX.replace(s, "$1")
        s = RUBY_KANJI_REGEX.replace(s, "$1")
        s = BOLD_REGEX.replace(s, "$1")
        s = STRIKE_REGEX.replace(s, "$1")
        s = ITALIC_REGEX.replace(s, "$1")
        s = INLINE_CODE_REGEX.replace(s, "$1")
        return s.trim()
    }

    /**
     * Counts readable characters for Japanese manuscript (Genkō yōshi) estimation,
     * excluding Markdown syntax, ruby readings, fenced code markers, and whitespace.
     */
    fun countJapaneseChars(body: String): Int {
        var total = 0
        var inCodeBlock = false
        for (raw in body.lineSequence()) {
            val trimmed = raw.trim()
            if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
                inCodeBlock = !inCodeBlock
                continue
            }
            if (trimmed.isEmpty() || TABLE_SEP_REGEX.matches(trimmed)) continue
            val clean = if (inCodeBlock) trimmed else stripMarkdownLine(trimmed)
            for (ch in clean) {
                if (!ch.isWhitespace()) total++
            }
        }
        return total
    }

    fun genkoSheetCount(charCount: Int): Double =
        if (charCount <= 0) 0.0 else charCount / 400.0

    fun stripRubyToBase(text: String): String =
        RUBY_KANJI_REGEX.replace(RUBY_EXPLICIT_REGEX.replace(text, "$1"), "$1")

    fun extractTitle(body: String, fallback: String = "Untitled"): String {
        val firstNonBlank = body.lineSequence().firstOrNull { it.isNotBlank() } ?: return fallback
        return stripMarkdownLine(firstNonBlank).ifBlank { fallback }
    }

    fun extractExcerpt(body: String, maxChars: Int = 140): String {
        val snippet = StringBuilder()
        for (raw in body.lineSequence().dropWhile { it.isBlank() }.drop(1)) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("```") || line.startsWith("$$") ||
                TABLE_SEP_REGEX.matches(line)
            ) continue
            val text = stripMarkdownLine(line)
            if (text.isEmpty()) continue
            if (snippet.isNotEmpty()) snippet.append(" · ")
            snippet.append(text)
            if (snippet.length > maxChars) return snippet.take(maxChars).toString() + "…"
        }
        return snippet.toString()
    }

    private data class TaskMarker(
        val line: Int,
        val mark: IntRange,
        val labelStart: Int,
        val checked: Boolean
    ) {
        fun toggle(body: String): String {
            val start = if (line == 0) 0 else LINE_BREAK.findAll(body).elementAt(line - 1).range.last + 1
            return body.replaceRange(start + mark.first, start + mark.last + 1, if (checked) " " else "x")
        }
    }

    // Markwon 4.6.2 turns a list item into a task only when its first paragraph
    // starts with a checkbox and whitespace. CommonMark 0.13 has no source spans,
    // so capture each item's position while its opening line is being parsed.
    private fun taskMarkers(body: String): List<TaskMarker> {
        if (!TASK_SOURCE_MARKER.containsMatchIn(body)) return emptyList()
        val lines = LineNumberReader(StringReader(body))
        val candidates = mutableListOf<Triple<ListItem, Int, MatchResult>>()
        Parser.builder().customBlockParserFactory { state, matched ->
            val item = matched.matchedBlockParser.block as? ListItem
            if (item != null && item.firstChild == null) {
                TASK_SOURCE_MARKER.matchAt(state.line, state.nextNonSpaceIndex)?.let { marker ->
                    candidates += Triple(item, lines.lineNumber - 1, marker)
                }
            }
            BlockStart.none()
        }.build().parseReader(lines)

        return candidates.mapNotNull { (item, line, source) ->
            val paragraph = item.firstChild as? Paragraph
            val text = (paragraph?.firstChild as? Text)?.literal ?: return@mapNotNull null
            if (!TASK_TEXT_MARKER.matchesAt(text, 0)) return@mapNotNull null
            TaskMarker(line, source.groups[1]!!.range, source.range.last + 1, text[1] in "xX")
        }
    }

    internal fun taskLineStates(body: String): Map<Int, Boolean> =
        taskMarkers(body).associate { it.line to it.checked }

    fun countTasks(body: String): TaskStats {
        val tasks = taskMarkers(body)
        return TaskStats(done = tasks.count { it.checked }, total = tasks.size)
    }

    fun toggleTaskAtLine(body: String, lineIndex: Int): String =
        taskMarkers(body).firstOrNull { it.line == lineIndex }?.toggle(body) ?: body

    fun toggleTaskAtOccurrence(body: String, occurrenceIndex: Int): String =
        taskMarkers(body).getOrNull(occurrenceIndex)?.toggle(body) ?: body

    fun parseStickyPreviewBlocks(
        body: String,
        skipFirstLine: Boolean = true,
        maxBlocks: Int = 7
    ): List<StickyPreviewBlock> {
        val lines = body.lines()
        val startIndex = if (skipFirstLine) {
            val firstNonBlank = lines.indexOfFirst { it.isNotBlank() }
            if (firstNonBlank >= 0) firstNonBlank + 1 else 0
        } else 0

        val blocks = ArrayList<StickyPreviewBlock>(maxBlocks)
        val tasks = taskMarkers(body).associateBy { it.line }
        var inCodeBlock = false

        for (i in 0 until lines.size) {
            val raw = lines[i]
            val trimmed = raw.trim()
            if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
                inCodeBlock = !inCodeBlock
                continue
            }
            if (i < startIndex) continue
            if (blocks.size >= maxBlocks) break
            if (trimmed.isEmpty() || TABLE_SEP_REGEX.matches(trimmed)) continue

            val task = tasks[i]
            if (task != null) {
                val cleanText = stripMarkdownLine(raw.substring(task.labelStart))
                blocks.add(StickyPreviewBlock.TaskItem(i, task.checked, cleanText.ifBlank { "Task" }))
                continue
            }

            if (inCodeBlock) {
                blocks.add(StickyPreviewBlock.Paragraph(trimmed))
                continue
            }

            if (HEADING_PREFIX_REGEX.containsMatchIn(trimmed)) {
                val heading = stripMarkdownLine(trimmed)
                if (heading.isNotBlank()) {
                    blocks.add(StickyPreviewBlock.Heading(heading))
                }
                continue
            }

            val clean = stripMarkdownLine(trimmed)
            if (clean.isNotBlank()) {
                blocks.add(StickyPreviewBlock.Paragraph(clean))
            }
        }
        return blocks
    }

    fun applyMarkdownFormat(
        text: String,
        selStart: Int,
        selEnd: Int,
        action: MarkdownFormatAction
    ): TextEditResult {
        val safeStart = minOf(selStart, selEnd).coerceIn(0, text.length)
        val safeEnd = maxOf(selStart, selEnd).coerceIn(0, text.length)
        val selected = text.substring(safeStart, safeEnd)
        val needsNewline = safeStart > 0 && text[safeStart - 1] != '\n'
        val prefixNl = if (needsNewline) "\n" else ""

        val (insertion, newCursorOffset) = when (action) {
            MarkdownFormatAction.H1 -> {
                val content = selected.ifEmpty { "" }
                val s = "${prefixNl}# $content"
                s to s.length
            }
            MarkdownFormatAction.H2 -> {
                val content = selected.ifEmpty { "" }
                val s = "${prefixNl}## $content"
                s to s.length
            }
            MarkdownFormatAction.BOLD -> {
                val content = selected.ifEmpty { "bold" }
                val s = "**$content**"
                s to if (selected.isEmpty()) 2 + content.length else s.length
            }
            MarkdownFormatAction.ITALIC -> {
                val content = selected.ifEmpty { "italic" }
                val s = "*$content*"
                s to if (selected.isEmpty()) 1 + content.length else s.length
            }
            MarkdownFormatAction.TASK -> {
                val s = "${prefixNl}- [ ] $selected"
                s to s.length
            }
            MarkdownFormatAction.BULLET -> {
                val s = "${prefixNl}- $selected"
                s to s.length
            }
            MarkdownFormatAction.CODE -> {
                val body = selected.ifEmpty { "" }
                val s = "${prefixNl}```\n$body\n```"
                s to (prefixNl.length + 4 + body.length)
            }
            MarkdownFormatAction.QUOTE -> {
                val s = "${prefixNl}> $selected"
                s to s.length
            }
            MarkdownFormatAction.TABLE -> {
                val s = "${prefixNl}| Col 1 | Col 2 |\n| --- | --- |\n| A | B |"
                s to s.length
            }
            MarkdownFormatAction.MATH -> {
                val expr = selected.ifEmpty { "E = mc^2" }
                val s = "${prefixNl}$$$expr$$"
                s to (prefixNl.length + 2 + expr.length)
            }
            MarkdownFormatAction.KAGI -> {
                val s = "「$selected」"
                s to if (selected.isEmpty()) 1 else s.length
            }
            MarkdownFormatAction.NIJU_KAGI -> {
                val s = "『$selected』"
                s to if (selected.isEmpty()) 1 else s.length
            }
            MarkdownFormatAction.ELLIPSIS -> {
                val s = "……"
                s to s.length
            }
            MarkdownFormatAction.DASH -> {
                val s = "——"
                s to s.length
            }
            MarkdownFormatAction.RUBY -> {
                val base = selected.ifEmpty { "漢字" }
                val s = "｜${base}《かんじ》"
                // Select reading placeholder inside 《...》 position for quick overwrite
                s to s.length - 1
            }
        }

        val updated = text.replaceRange(safeStart, safeEnd, insertion)
        val cursor = (safeStart + newCursorOffset).coerceIn(0, updated.length)
        return TextEditResult(updated, cursor, cursor)
    }

    fun formatRelativeTime(timestampMs: Long, nowMs: Long = System.currentTimeMillis(), isJapanese: Boolean = false): String {
        val diff = (nowMs - timestampMs).coerceAtLeast(0L)
        val minutes = diff / 60_000L
        val hours = minutes / 60L
        val days = hours / 24L
        return if (isJapanese) {
            when {
                minutes < 1 -> "たった今"
                minutes < 60 -> "${minutes}分前"
                hours < 24 -> "${hours}時間前"
                days < 30 -> "${days}日前"
                else -> "${days / 30}か月前"
            }
        } else {
            when {
                minutes < 1 -> "Just now"
                minutes < 60 -> "${minutes}m ago"
                hours < 24 -> "${hours}h ago"
                days < 30 -> "${days}d ago"
                else -> "${days / 30}mo ago"
            }
        }
    }
}
