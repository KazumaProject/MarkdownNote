package com.kazumaproject.markdownnote.other

object MarkdownUtils {

    data class TaskStats(val done: Int, val total: Int)

    enum class MarkdownFormatAction {
        H1, H2, BOLD, ITALIC, TASK, BULLET, CODE, QUOTE, TABLE, MATH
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

    private val TASK_LINE_REGEX = Regex("^(\\s*[-*+]\\s+\\[)([ xX])(\\])(.*)$")
    private val HEADING_PREFIX_REGEX = Regex("^#{1,6}\\s+")
    private val QUOTE_PREFIX_REGEX = Regex("^>\\s*")
    private val BULLET_PREFIX_REGEX = Regex("^\\s*[-*+]\\s+")
    private val BOLD_REGEX = Regex("\\*\\*(.+?)\\*\\*")
    private val ITALIC_REGEX = Regex("(?<!\\*)\\*(?!\\*)(.+?)(?<!\\*)\\*(?!\\*)")
    private val STRIKE_REGEX = Regex("~~(.+?)~~")
    private val INLINE_CODE_REGEX = Regex("`([^`]+)`")
    private val LINK_REGEX = Regex("\\[([^]]+)]\\([^)]+\\)")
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
        s = BOLD_REGEX.replace(s, "$1")
        s = STRIKE_REGEX.replace(s, "$1")
        s = ITALIC_REGEX.replace(s, "$1")
        s = INLINE_CODE_REGEX.replace(s, "$1")
        return s.trim()
    }

    fun extractTitle(body: String, fallback: String = "Untitled"): String {
        val firstNonBlank = body.lineSequence().firstOrNull { it.isNotBlank() } ?: return fallback
        return stripMarkdownLine(firstNonBlank).ifBlank { fallback }
    }

    fun extractExcerpt(body: String, maxChars: Int = 140): String {
        val lines = body.lines()
        val firstIdx = lines.indexOfFirst { it.isNotBlank() }
        if (firstIdx < 0 || firstIdx + 1 >= lines.size) return ""
        val snippet = lines.drop(firstIdx + 1)
            .map { it.trim() }
            .filter {
                it.isNotEmpty() &&
                    !it.startsWith("```") &&
                    !it.startsWith("$$") &&
                    !TABLE_SEP_REGEX.matches(it)
            }
            .map { stripMarkdownLine(it) }
            .filter { it.isNotEmpty() }
            .joinToString(" · ")
        return if (snippet.length > maxChars) snippet.take(maxChars) + "…" else snippet
    }

    fun countTasks(body: String): TaskStats {
        var total = 0
        var done = 0
        var inCodeBlock = false
        for (line in body.lineSequence()) {
            val trimmed = line.trim()
            if (trimmed.startsWith("```")) {
                inCodeBlock = !inCodeBlock
                continue
            }
            if (inCodeBlock) continue
            val m = TASK_LINE_REGEX.matchEntire(line) ?: continue
            total++
            if (m.groupValues[2].equals("x", ignoreCase = true)) {
                done++
            }
        }
        return TaskStats(done = done, total = total)
    }

    fun toggleTaskAtLine(body: String, lineIndex: Int): String {
        val lines = body.lines().toMutableList()
        if (lineIndex !in lines.indices) return body
        val line = lines[lineIndex]
        val match = TASK_LINE_REGEX.matchEntire(line) ?: return body
        val nextMark = if (match.groupValues[2].equals("x", ignoreCase = true)) " " else "x"
        lines[lineIndex] = match.groupValues[1] + nextMark + match.groupValues[3] + match.groupValues[4]
        return lines.joinToString("\n")
    }

    /**
     * Toggles the N-th (0-based) task list line outside fenced code blocks.
     */
    fun toggleTaskAtOccurrence(body: String, occurrenceIndex: Int): String {
        if (occurrenceIndex < 0) return body
        val lines = body.lines()
        var current = 0
        var inCodeBlock = false
        for ((index, line) in lines.withIndex()) {
            if (line.trim().startsWith("```")) {
                inCodeBlock = !inCodeBlock
                continue
            }
            if (inCodeBlock) continue
            if (TASK_LINE_REGEX.matches(line)) {
                if (current == occurrenceIndex) {
                    return toggleTaskAtLine(body, index)
                }
                current++
            }
        }
        return body
    }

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
        var inCodeBlock = false

        for (i in 0 until lines.size) {
            val raw = lines[i]
            val trimmed = raw.trim()
            if (trimmed.startsWith("```")) {
                inCodeBlock = !inCodeBlock
                continue
            }
            if (i < startIndex) continue
            if (blocks.size >= maxBlocks) break
            if (trimmed.isEmpty() || TABLE_SEP_REGEX.matches(trimmed)) continue

            if (inCodeBlock) {
                blocks.add(StickyPreviewBlock.Paragraph(trimmed))
                continue
            }

            val taskMatch = TASK_LINE_REGEX.matchEntire(raw)
            if (taskMatch != null) {
                val checked = taskMatch.groupValues[2].equals("x", ignoreCase = true)
                val cleanText = stripMarkdownLine(taskMatch.groupValues[4])
                blocks.add(StickyPreviewBlock.TaskItem(i, checked, cleanText.ifBlank { "Task" }))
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
        val safeStart = selStart.coerceIn(0, text.length)
        val safeEnd = selEnd.coerceIn(safeStart, text.length)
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
