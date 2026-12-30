package com.kazumaproject.markdownnote.other

import com.kazumaproject.markdownnote.model.VerticalFontStyle
import com.kazumaproject.markdownnote.model.VerticalPaperStyle

data class VerticalStyleConfig(
    val fontStyle: VerticalFontStyle = VerticalFontStyle.MINCHO,
    val paperStyle: VerticalPaperStyle = VerticalPaperStyle.WASHI,
    val textSizePx: Int = 18,
    val isDark: Boolean = false,
    val backgroundHex: String,
    val textHex: String,
    val subTextHex: String,
    val accentHex: String,
    val borderHex: String
)

/**
 * Pure Kotlin XSS-safe offline HTML generator for true Japanese `writing-mode: vertical-rl`
 * Markdown rendering inside an isolated WebView.
 */
object VerticalMarkdownHtmlBuilder {

    private val HEADING_REGEX = Regex("^(#{1,6})\\s+(.*)$")
    private val BLOCKQUOTE_REGEX = Regex("^>\\s?(.*)$")
    private val TASK_REGEX = Regex("^\\s*(?:[-*+]|\\d+\\.)\\s+\\[([ xX])\\](?:\\s+(.*))?$")
    private val FENCE_OPEN_REGEX = Regex("^(`{3,}|~{3,})")
    private val BULLET_REGEX = Regex("^\\s*[-*+]\\s+(.*)$")
    private val ORDERED_REGEX = Regex("^\\s*(\\d+)\\.\\s+(.*)$")
    private val HR_REGEX = Regex("^\\s*(?:---+|\\*\\*\\*+|___+)\\s*$")
    private val TABLE_SEP_REGEX = Regex("^\\|?\\s*:?-{2,}:?(\\s*\\|\\s*:?-{2,}:?)+\\s*\\|?$")

    private val INLINE_CODE_SPLIT_REGEX = Regex("(`[^`]+`)")
    private val RUBY_EXPLICIT_REGEX = Regex("[｜|]([^《》\\r\\n]+)《([^《》\\r\\n]+)》")
    private val RUBY_KANJI_REGEX = Regex("([\\p{IsHan}々ヶヵ〆]+)《([^《》\\r\\n]+)》")
    private val LINK_REGEX = Regex("\\[([^\\]]+)]\\(([^)\\s]+)\\)")
    private val BOLD_ITALIC_REGEX = Regex("\\*\\*\\*(.+?)\\*\\*\\*")
    private val BOLD_REGEX = Regex("\\*\\*(.+?)\\*\\*")
    private val STRIKE_REGEX = Regex("~~(.+?)~~")
    private val ITALIC_REGEX = Regex("(?<!\\*)\\*(?!\\*)(.+?)(?<!\\*)\\*(?!\\*)")
    private val TCY_TWO_DIGIT_REGEX = Regex("(?<![0-9A-Za-z&#;])(\\d{2})(?![0-9A-Za-z;])")

    fun escapeHtml(raw: String): String {
        val sb = StringBuilder(raw.length + 16)
        for (ch in raw) {
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&#39;")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /**
     * Safely quotes a string literal for `WebView.evaluateJavascript`, including U+2028/U+2029.
     */
    fun quoteForJavaScript(value: String): String {
        val sb = StringBuilder(value.length + 16)
        sb.append('"')
        for (ch in value) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                '\u2028' -> sb.append("\\u2028")
                '\u2029' -> sb.append("\\u2029")
                '<' -> sb.append("\\u003C")
                in '\u0000'..'\u001F' -> sb.append(String.format(java.util.Locale.US, "\\u%04x", ch.code))
                else -> sb.append(ch)
            }
        }
        sb.append('"')
        return sb.toString()
    }

    fun buildFragment(markdown: String): String {
        if (markdown.isBlank()) {
            return "<p class=\"empty\">（ここに縦書き本文が表示されます）</p>"
        }
        val normalized = markdown.replace("\r\n", "\n").replace('\r', '\n')
        val lines = normalized.split('\n')
        val taskLineStates = MarkdownUtils.taskLineStates(normalized)
        val out = StringBuilder(markdown.length * 2)
        var i = 0

        while (i < lines.size) {
            val raw = lines[i]
            val trimmed = raw.trim()

            if (trimmed.isEmpty()) {
                i++
                continue
            }

            // Fenced code block (CommonMark-matching fence char & length; rendered horizontally)
            val fenceMatch = FENCE_OPEN_REGEX.find(trimmed)
            if (fenceMatch != null) {
                val fenceMarker = fenceMatch.groupValues[1]
                val fenceChar = fenceMarker[0]
                val fenceLen = fenceMarker.length
                val closeRegex = Regex("^$fenceChar{$fenceLen,}\\s*$")
                val codeLines = mutableListOf<String>()
                i++
                while (i < lines.size && !closeRegex.matches(lines[i].trim())) {
                    codeLines.add(lines[i])
                    i++
                }
                if (i < lines.size) i++
                out.append("<pre class=\"code-block\"><code>")
                out.append(escapeHtml(codeLines.joinToString("\n")))
                out.append("</code></pre>\n")
                continue
            }

            // Horizontal divider -> vertical divider bar
            if (HR_REGEX.matches(trimmed)) {
                out.append("<hr class=\"v-rule\" />\n")
                i++
                continue
            }

            // Markdown table (rendered horizontally inside vertical stream)
            if (trimmed.startsWith('|') && i + 1 < lines.size && TABLE_SEP_REGEX.matches(lines[i + 1].trim())) {
                val headers = parseTableCells(raw)
                i += 2
                out.append("<div class=\"table-wrap\"><table><thead><tr>")
                for (h in headers) {
                    out.append("<th>").append(renderInline(h, enableTcy = false)).append("</th>")
                }
                out.append("</tr></thead><tbody>")
                while (i < lines.size && lines[i].trim().startsWith('|')) {
                    val cells = parseTableCells(lines[i])
                    out.append("<tr>")
                    for (c in cells) {
                        out.append("<td>").append(renderInline(c, enableTcy = false)).append("</td>")
                    }
                    out.append("</tr>")
                    i++
                }
                out.append("</tbody></table></div>\n")
                continue
            }

            // Headings
            val headingMatch = HEADING_REGEX.matchEntire(trimmed)
            if (headingMatch != null) {
                val level = headingMatch.groupValues[1].length.coerceIn(1, 3)
                val text = headingMatch.groupValues[2]
                out.append("<h$level>").append(renderInline(text)).append("</h$level>\n")
                i++
                continue
            }

            // Blockquote
            val quoteMatch = BLOCKQUOTE_REGEX.matchEntire(trimmed)
            if (quoteMatch != null) {
                val quoteLines = mutableListOf<String>()
                while (i < lines.size) {
                    val q = BLOCKQUOTE_REGEX.matchEntire(lines[i].trim()) ?: break
                    quoteLines.add(q.groupValues[1])
                    i++
                }
                out.append("<blockquote>")
                quoteLines.forEachIndexed { idx, qLine ->
                    if (idx > 0) out.append("<br/>")
                    out.append(renderInline(qLine))
                }
                out.append("</blockquote>\n")
                continue
            }

            // Interactive task list (exact 0-based line index synced with CommonMark taskMarkers)
            val taskMatch = TASK_REGEX.matchEntire(raw)
            val parsedChecked = taskLineStates[i]
            if (taskMatch != null && parsedChecked != null) {
                val label = taskMatch.groupValues[2]
                out.append("<div class=\"task-item")
                if (parsedChecked) out.append(" done")
                out.append("\" data-line=\"").append(i).append("\" role=\"checkbox\" aria-checked=\"")
                out.append(parsedChecked).append("\">")
                out.append("<span class=\"task-box\">")
                if (parsedChecked) out.append("&#10003;")
                out.append("</span><span class=\"task-label\">")
                out.append(renderInline(label))
                out.append("</span></div>\n")
                i++
                continue
            }

            // Unordered bullet list
            val bulletMatch = BULLET_REGEX.matchEntire(raw)
            if (bulletMatch != null) {
                out.append("<p class=\"bullet\"><span class=\"bullet-dot\">・</span>")
                out.append(renderInline(bulletMatch.groupValues[1]))
                out.append("</p>\n")
                i++
                continue
            }

            // Ordered list
            val orderedMatch = ORDERED_REGEX.matchEntire(raw)
            if (orderedMatch != null) {
                val num = orderedMatch.groupValues[1]
                val numHtml = if (num.length <= 2) "<span class=\"tcy\">${escapeHtml(num)}</span>" else escapeHtml(num)
                out.append("<p class=\"bullet\"><span class=\"ord-num\">").append(numHtml).append(".</span>")
                out.append(renderInline(orderedMatch.groupValues[2]))
                out.append("</p>\n")
                i++
                continue
            }

            // Regular paragraph
            out.append("<p>").append(renderInline(raw)).append("</p>\n")
            i++
        }

        return out.toString()
    }

    private fun parseTableCells(row: String): List<String> =
        row.trim().trim('|').split('|').map { it.trim() }

    internal fun renderInline(raw: String, enableTcy: Boolean = true): String {
        val parts = INLINE_CODE_SPLIT_REGEX.split(raw)
        val matches = INLINE_CODE_SPLIT_REGEX.findAll(raw).toList()
        val sb = StringBuilder(raw.length + 16)
        for (idx in parts.indices) {
            if (parts[idx].isNotEmpty()) {
                sb.append(renderInlineNonCode(parts[idx], enableTcy))
            }
            if (idx < matches.size) {
                val codeContent = matches[idx].value.removeSurrounding("`")
                sb.append("<code class=\"inline-code\">").append(escapeHtml(codeContent)).append("</code>")
            }
        }
        return sb.toString()
    }

    private fun replaceOutsideHtmlTags(html: String, transform: (String) -> String): String {
        val result = StringBuilder(html.length + 16)
        var inTag = false
        val textBuf = StringBuilder()
        fun flushText() {
            if (textBuf.isNotEmpty()) {
                result.append(transform(textBuf.toString()))
                textBuf.setLength(0)
            }
        }
        for (ch in html) {
            if (ch == '<') {
                flushText()
                inTag = true
                result.append(ch)
            } else if (ch == '>') {
                inTag = false
                result.append(ch)
            } else if (inTag) {
                result.append(ch)
            } else {
                textBuf.append(ch)
            }
        }
        flushText()
        return result.toString()
    }

    private fun renderInlineNonCode(raw: String, enableTcy: Boolean): String {
        var s = escapeHtml(raw)

        // Safe links: only http:// and https:// are rendered as anchors
        s = LINK_REGEX.replace(s) { match ->
            val label = match.groupValues[1]
            val url = match.groupValues[2]
            if (url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)) {
                "<a href=\"$url\" class=\"v-link\">$label</a>"
            } else {
                label
            }
        }

        // Apply ruby, emphasis, and Tate-chu-yoko only to text nodes outside HTML tags/attributes
        s = replaceOutsideHtmlTags(s) { text ->
            var t = RUBY_EXPLICIT_REGEX.replace(text) { m ->
                "<ruby>${m.groupValues[1]}<rt>${m.groupValues[2]}</rt></ruby>"
            }
            t = RUBY_KANJI_REGEX.replace(t) { m ->
                "<ruby>${m.groupValues[1]}<rt>${m.groupValues[2]}</rt></ruby>"
            }
            t = BOLD_ITALIC_REGEX.replace(t, "<strong><em>$1</em></strong>")
            t = BOLD_REGEX.replace(t, "<strong>$1</strong>")
            t = STRIKE_REGEX.replace(t, "<del>$1</del>")
            t = ITALIC_REGEX.replace(t, "<em>$1</em>")
            if (enableTcy) {
                t = replaceOutsideHtmlTags(t) { inner ->
                    TCY_TWO_DIGIT_REGEX.replace(inner, "<span class=\"tcy\">$1</span>")
                }
            }
            t
        }
        return s
    }

    fun buildDocument(markdown: String, style: VerticalStyleConfig): String {
        val fragment = buildFragment(markdown)
        val fontFamily = when (style.fontStyle) {
            VerticalFontStyle.MINCHO -> "\"Noto Serif CJK JP\", \"Hiragino Mincho ProN\", \"Yu Mincho\", Georgia, serif"
            VerticalFontStyle.GOTHIC -> "\"Noto Sans CJK JP\", \"Hiragino Kaku Gothic ProN\", \"Yu Gothic\", sans-serif"
        }

        val (bgHex, fgHex, subHex, accentHex, lineHex) = when (style.paperStyle) {
            VerticalPaperStyle.THEME -> PaperColors(
                bg = style.backgroundHex,
                fg = style.textHex,
                sub = style.subTextHex,
                accent = style.accentHex,
                line = style.borderHex
            )
            VerticalPaperStyle.WASHI, VerticalPaperStyle.GENKO -> if (style.isDark) {
                PaperColors(
                    bg = "#201A14",
                    fg = "#F0E6D7",
                    sub = "#B6A18C",
                    accent = "#E5924C",
                    line = "rgba(235, 200, 155, 0.16)"
                )
            } else {
                PaperColors(
                    bg = "#FBF6EB",
                    fg = "#2B241C",
                    sub = "#6D5E4D",
                    accent = "#9E3E2E",
                    line = "rgba(120, 96, 68, 0.18)"
                )
            }
        }

        val colStep = (style.textSizePx * 1.95).toInt()
        val rowStep = (style.textSizePx * 1.50).toInt()
        val genkoCss = if (style.paperStyle == VerticalPaperStyle.GENKO) {
            """
            background-image:
              linear-gradient(to left, $lineHex 1px, transparent 1px),
              linear-gradient(to bottom, $lineHex 1px, transparent 1px);
            background-size: ${colStep}px ${rowStep}px;
            background-position: right 18px top 18px;
            """.trimIndent()
        } else ""

        return """
            <!DOCTYPE html>
            <html lang="ja">
            <head>
              <meta charset="UTF-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0, user-scalable=no" />
              <meta http-equiv="Content-Security-Policy" content="default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline';" />
              <style>
                * { box-sizing: border-box; -webkit-tap-highlight-color: transparent; }
                html, body {
                  margin: 0;
                  padding: 0;
                  height: 100%;
                  width: 100%;
                  background: $bgHex;
                  color: $fgHex;
                  font-family: $fontFamily;
                  font-size: ${style.textSizePx}px;
                  overflow-y: hidden;
                  overflow-x: auto;
                  -webkit-overflow-scrolling: touch;
                }
                #v-root {
                  display: inline-block;
                  writing-mode: vertical-rl;
                  -webkit-writing-mode: vertical-rl;
                  text-orientation: mixed;
                  font-feature-settings: "vpal" 1, "vert" 1;
                  height: 100%;
                  width: max-content;
                  min-width: 100%;
                  padding: 20px 18px 20px 28px;
                  line-height: 1.95;
                  letter-spacing: 0.04em;
                  $genkoCss
                }
                h1 {
                  font-size: 1.28em;
                  font-weight: 700;
                  border-right: 3px solid $accentHex;
                  padding-right: 0.42em;
                  margin: 0 0 0.4em 0.9em;
                  letter-spacing: 0.07em;
                }
                h2 {
                  font-size: 1.08em;
                  font-weight: 700;
                  height: fit-content;
                  max-height: 100%;
                  border-right: 2px solid $subHex;
                  padding-right: 0.35em;
                  margin: 0 0 0.3em 0.7em;
                }
                h3 {
                  font-size: 1.0em;
                  font-weight: 700;
                  margin: 0 0 0.25em 0.5em;
                  color: $accentHex;
                }
                p { margin: 0 0 0 0.55em; }
                p.empty { color: $subHex; }
                p.bullet { margin-left: 0.35em; }
                .bullet-dot, .ord-num { color: $accentHex; font-weight: 700; margin-bottom: 0.12em; }
                blockquote {
                  border-top: 3px solid $accentHex;
                  background: rgba(128, 128, 128, 0.09);
                  border-radius: 6px;
                  padding: 0.55em 0.5em;
                  margin: 0.25em 0 0.25em 0.8em;
                  color: $fgHex;
                  opacity: 0.92;
                }
                ruby rt { font-size: 0.54em; opacity: 0.86; letter-spacing: 0; }
                .tcy { text-combine-upright: all; -webkit-text-combine: horizontal; }
                del { text-decoration: line-through; opacity: 0.58; }
                .v-link { color: $accentHex; text-decoration: underline; }
                .v-rule {
                  border: none;
                  border-right: 1px solid $lineHex;
                  height: 70%;
                  margin: auto 0.8em;
                }
                .task-item {
                  display: flex;
                  align-items: center;
                  gap: 0.42em;
                  margin-left: 0.38em;
                  padding: 0.22em 0.12em;
                  border-radius: 6px;
                  cursor: pointer;
                }
                .task-box {
                  writing-mode: horizontal-tb;
                  text-orientation: initial;
                  width: 1.05em;
                  height: 1.05em;
                  border: 1.6px solid $subHex;
                  border-radius: 4px;
                  display: inline-flex;
                  align-items: center;
                  justify-content: center;
                  font-size: 0.72em;
                  line-height: 1;
                  flex-shrink: 0;
                  color: #ffffff;
                }
                .task-item.done .task-box {
                  background: $accentHex;
                  border-color: $accentHex;
                }
                .task-item.done .task-label {
                  text-decoration: line-through;
                  opacity: 0.55;
                }
                .inline-code {
                  font-family: ui-monospace, monospace;
                  font-size: 0.84em;
                  background: rgba(128, 128, 128, 0.16);
                  padding: 0.08em 0.22em;
                  border-radius: 4px;
                }
                .code-block, .table-wrap {
                  writing-mode: horizontal-tb;
                  text-orientation: initial;
                  display: inline-block;
                  vertical-align: top;
                  max-height: 100%;
                  overflow: auto;
                  margin: 0.25em 0.75em;
                  border-radius: 10px;
                }
                .code-block {
                  font-family: ui-monospace, monospace;
                  font-size: 0.75em;
                  line-height: 1.48;
                  padding: 0.65em 0.8em;
                  background: ${if (style.isDark) "rgba(0,0,0,0.45)" else "rgba(15,23,42,0.88)"};
                  color: #E6EDF5;
                  white-space: pre;
                }
                .table-wrap table {
                  border-collapse: collapse;
                  font-size: 0.78em;
                }
                .table-wrap th, .table-wrap td {
                  border: 1px solid $lineHex;
                  padding: 0.35em 0.55em;
                }
                .table-wrap th {
                  background: rgba(128, 128, 128, 0.14);
                  font-weight: 700;
                }
              </style>
            </head>
            <body>
              <div id="v-root">$fragment</div>
              <script>
                (function() {
                  var lastDocDistFromRight = 0;
                  var lastBodyDistFromRight = 0;
                  function recordRightOffset() {
                    var doc = document.documentElement;
                    var body = document.body;
                    lastDocDistFromRight = Math.max(0, maxScrollX(doc) - doc.scrollLeft);
                    lastBodyDistFromRight = Math.max(0, maxScrollX(body) - body.scrollLeft);
                  }
                  function restoreRightOffset(docDist, bodyDist) {
                    var doc = document.documentElement;
                    var body = document.body;
                    doc.scrollLeft = Math.max(0, maxScrollX(doc) - docDist);
                    body.scrollLeft = Math.max(0, maxScrollX(body) - bodyDist);
                    recordRightOffset();
                  }
                  function maxScrollX(el) {
                    return Math.max(0, el.scrollWidth - el.clientWidth);
                  }
                  function scrollToStart() {
                    var doc = document.documentElement;
                    var body = document.body;
                    var docMax = maxScrollX(doc);
                    var bodyMax = maxScrollX(body);
                    doc.scrollLeft = docMax;
                    body.scrollLeft = bodyMax;
                    lastDocDistFromRight = 0;
                    lastBodyDistFromRight = 0;
                  }
                  window.__updateContent = function(html, preserveOffset) {
                    var root = document.getElementById('v-root');
                    if (!root) return;
                    var doc = document.documentElement;
                    var body = document.body;
                    var prevDocDistFromRight = Math.max(0, maxScrollX(doc) - doc.scrollLeft);
                    var prevBodyDistFromRight = Math.max(0, maxScrollX(body) - body.scrollLeft);
                    root.innerHTML = html;
                    if (preserveOffset) {
                      restoreRightOffset(prevDocDistFromRight, prevBodyDistFromRight);
                    } else {
                      scrollToStart();
                    }
                  };
                  window.addEventListener('scroll', recordRightOffset, { passive: true });
                  window.addEventListener('resize', function() {
                    restoreRightOffset(lastDocDistFromRight, lastBodyDistFromRight);
                  });
                  document.addEventListener('click', function(e) {
                    var task = e.target.closest ? e.target.closest('.task-item') : null;
                    if (task && window.VerticalBridge && window.VerticalBridge.onToggleTask) {
                      var line = parseInt(task.getAttribute('data-line'), 10);
                      if (!isNaN(line)) {
                        window.VerticalBridge.onToggleTask(line);
                      }
                      e.preventDefault();
                      return;
                    }
                    var link = e.target.closest ? e.target.closest('a.v-link') : null;
                    if (link && window.VerticalBridge && window.VerticalBridge.onOpenUrl) {
                      var href = link.getAttribute('href') || '';
                      if (href.indexOf('http://') === 0 || href.indexOf('https://') === 0) {
                        window.VerticalBridge.onOpenUrl(href);
                      }
                      e.preventDefault();
                    }
                  });
                  var userScrolled = false;
                  window.addEventListener('touchstart', function() { userScrolled = true; }, { passive: true });
                  window.addEventListener('wheel', function() { userScrolled = true; }, { passive: true });
                  window.addEventListener('load', scrollToStart);
                  setTimeout(function() { if (!userScrolled) scrollToStart(); }, 30);
                })();
              </script>
            </body>
            </html>
        """.trimIndent()
    }

    private data class PaperColors(
        val bg: String,
        val fg: String,
        val sub: String,
        val accent: String,
        val line: String
    )
}
