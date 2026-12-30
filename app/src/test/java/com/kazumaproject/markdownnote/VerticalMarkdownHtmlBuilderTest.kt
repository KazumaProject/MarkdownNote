package com.kazumaproject.markdownnote

import com.kazumaproject.markdownnote.model.VerticalFontStyle
import com.kazumaproject.markdownnote.model.VerticalPaperStyle
import com.kazumaproject.markdownnote.other.VerticalMarkdownHtmlBuilder
import com.kazumaproject.markdownnote.other.VerticalStyleConfig
import com.kazumaproject.markdownnote.ui.components.BridgeMainDispatcher
import com.kazumaproject.markdownnote.ui.components.VerticalWebBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.ref.WeakReference

class VerticalMarkdownHtmlBuilderTest {

    private fun style(paper: VerticalPaperStyle = VerticalPaperStyle.WASHI, isDark: Boolean = false) =
        VerticalStyleConfig(
            fontStyle = VerticalFontStyle.MINCHO,
            paperStyle = paper,
            textSizePx = 18,
            isDark = isDark,
            backgroundHex = "#FFFFFF",
            textHex = "#1C242C",
            subTextHex = "#5B6B7A",
            accentHex = "#1A8FE3",
            borderHex = "#D5E2EF"
        )

    @Test
    fun escapesRawHtmlAndRejectsJavascriptLinks() {
        val md = "<script>alert(1)</script> [evil](javascript:alert(2)) [ok](https://example.com)"
        val html = VerticalMarkdownHtmlBuilder.buildFragment(md)
        assertFalse(html.contains("<script>"))
        assertTrue(html.contains("&lt;script&gt;alert(1)&lt;/script&gt;"))
        assertFalse(html.contains("javascript:"))
        assertTrue(html.contains("<a href=\"https://example.com\" class=\"v-link\">ok</a>"))
    }

    @Test
    fun rendersRubyAndTwoDigitTcyButSkipsCodeAndThreeDigits() {
        val md = "冬の｜散歩道《さんぽみち》で15分と120秒、漢字《かんじ》と`99`"
        val html = VerticalMarkdownHtmlBuilder.buildFragment(md)
        assertTrue(html.contains("<ruby>散歩道<rt>さんぽみち</rt></ruby>"))
        assertTrue(html.contains("<ruby>漢字<rt>かんじ</rt></ruby>"))
        assertTrue(html.contains("<span class=\"tcy\">15</span>分"))
        assertFalse(html.contains("<span class=\"tcy\">120</span>"))
        assertFalse(html.contains("<span class=\"tcy\">99</span>"))
        assertTrue(html.contains("<code class=\"inline-code\">99</code>"))
    }

    @Test
    fun mapsTaskDataLineSkippingCodeBlocksAndHandlesCrlf() {
        val md = "# Title\r\n```\r\n- [ ] fake\r\n```\r\n- [x] Real done\r\n- [ ] Real todo"
        val html = VerticalMarkdownHtmlBuilder.buildFragment(md)
        assertFalse(html.contains("data-line=\"2\""))
        assertTrue(html.contains("class=\"task-item done\" data-line=\"4\""))
        assertTrue(html.contains("class=\"task-item\" data-line=\"5\""))
    }

    @Test
    fun doesNotCorruptUrlsWithRubyBoldOrTcy() {
        val md = "[記事](https://example.com/12/a**b**c/漢字《かんじ》) と ***重要***"
        val html = VerticalMarkdownHtmlBuilder.buildFragment(md)
        assertTrue(html.contains("href=\"https://example.com/12/a**b**c/漢字《かんじ》\""))
        assertFalse(html.contains("href=\"https://example.com/<span"))
        assertFalse(html.contains("<ruby>漢字<rt>かんじ</rt></ruby>\""))
    }

    @Test
    fun skipsTildeFenceAndNonTaskLinksUsingCommonMarkParity() {
        val md = "~~~md\n- [ ] fake tilde\n~~~\n- [ ] real task\n- [x](https://example.com)"
        val html = VerticalMarkdownHtmlBuilder.buildFragment(md)
        assertFalse(html.contains("data-line=\"1\""))
        assertTrue(html.contains("data-line=\"3\""))
        assertFalse(html.contains("data-line=\"4\""))
    }

    @Test
    fun buildDocumentPlacesMaxContentAndGenkoGridOnVerticalRoot() {
        val doc = VerticalMarkdownHtmlBuilder.buildDocument("# 題名\n本文", style(VerticalPaperStyle.GENKO))
        assertTrue(doc.contains("width: max-content;"))
        val vRootSection = doc.substringAfter("#v-root {").substringBefore("}")
        assertTrue(vRootSection.contains("linear-gradient(to left"))
    }

    @Test
    fun rendersHorizontalRuleAndMarkdownTable() {
        val md = "# 表\n\n***\n\n| 項目 | 値 |\n| --- | --- |\n| 温度 | 24度 |"
        val html = VerticalMarkdownHtmlBuilder.buildFragment(md)
        assertTrue(html.contains("<hr class=\"v-rule\" />"))
        assertTrue(html.contains("<div class=\"table-wrap\"><table>"))
        assertTrue(html.contains("<th>項目</th>"))
        assertTrue(html.contains("<td>24度</td>"))
    }

    @Test
    fun quoteForJavaScriptEscapesQuotesBackslashesNewlinesAndLineSeparators() {
        val raw = "a\"b\\c\nd\re\u2028f\u2029g</script>\u0008\u000C"
        val quoted = VerticalMarkdownHtmlBuilder.quoteForJavaScript(raw)
        assertEquals("\"a\\\"b\\\\c\\nd\\re\\u2028f\\u2029g\\u003C/script>\\u0008\\u000c\"", quoted)
    }

    @Test
    fun rendersBoldItalicOrderedTasksAndFourBacktickFences() {
        val md = """
            ***強調斜体***
            1. [ ] 順序タスク
            ````markdown
            ```
            - [ ] nested fake
            ```
            ````
            - [x] Real task
        """.trimIndent()
        val html = VerticalMarkdownHtmlBuilder.buildFragment(md)
        assertTrue(html.contains("<strong><em>強調斜体</em></strong>"))
        assertTrue(html.contains("class=\"task-item\" data-line=\"1\""))
        assertFalse(html.contains("data-line=\"4\""))
        assertTrue(html.contains("class=\"task-item done\" data-line=\"7\""))
        assertTrue(html.contains("```"))
    }

    @Test
    fun buildDocumentGuardsInitialScrollTimerWhenUserInteracts() {
        val doc = VerticalMarkdownHtmlBuilder.buildDocument("# 題名\n本文", style(VerticalPaperStyle.WASHI))
        assertTrue(doc.contains("if (!userScrolled) scrollToStart()"))
        assertTrue(doc.contains("writing-mode: horizontal-tb;"))
    }

    @Test
    fun buildDocumentIncludesGenkoGridAndCspAndVerticalRl() {
        val doc = VerticalMarkdownHtmlBuilder.buildDocument("# 題名\n本文", style(VerticalPaperStyle.GENKO))
        assertTrue(doc.contains("writing-mode: vertical-rl"))
        assertTrue(doc.contains("linear-gradient(to left"))
        assertTrue(doc.contains("Content-Security-Policy"))
        assertTrue(doc.contains("window.__updateContent"))
    }

    @Test
    fun bridgeClearReleasesCallbackReferencesAndCancelsQueuedEvents() {
        val queue = mutableListOf<() -> Unit>()
        var dispatcherCleared = false
        val fakeDispatcher = object : BridgeMainDispatcher {
            override fun post(action: () -> Unit) {
                queue.add(action)
            }

            override fun clear() {
                dispatcherCleared = true
                queue.clear()
            }
        }
        val bridge = VerticalWebBridge(fakeDispatcher)
        var toggledLine: Int? = null
        var openedUrl: String? = null
        var holder: ((Int) -> Unit)? = { toggledLine = it }
        val ref = WeakReference(holder)
        bridge.onToggleTask = holder
        bridge.onOpenUrl = { openedUrl = it }
        holder = null

        bridge.onToggleTask(3)
        bridge.onOpenUrl("javascript:alert(1)")
        bridge.onOpenUrl("https://example.com")
        assertEquals(2, queue.size)

        bridge.clear()
        assertTrue(dispatcherCleared)
        assertTrue(queue.isEmpty())
        assertEquals(null, bridge.onToggleTask)
        assertEquals(null, bridge.onOpenUrl)
        assertEquals(null, toggledLine)
        assertEquals(null, openedUrl)

        // Subsequent calls after clear() must be ignored
        bridge.onToggleTask(5)
        bridge.onOpenUrl("https://example.com")
        assertTrue(queue.isEmpty())
        assertTrue(ref.get() == null || bridge.onToggleTask == null)
    }
}
