package com.kazumaproject.markdownnote

import android.text.Spanned
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kazumaproject.markdownnote.di.AppModules
import com.kazumaproject.markdownnote.other.TaskListToggleSpan
import io.noties.markwon.core.spans.CodeBlockSpan
import io.noties.markwon.core.spans.HeadingSpan
import io.noties.markwon.core.spans.LinkSpan
import io.noties.markwon.core.spans.StrongEmphasisSpan
import io.noties.markwon.ext.tables.TableRowSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MarkdownRenderingTest {
    private val provider = AppModules.provideMarkwonProvider(
        InstrumentationRegistry.getInstrumentation().targetContext
    )

    private inline fun <reified T> Spanned.spans() = getSpans(0, length, T::class.java)

    @Test
    fun tableAfterLongParagraphKeepsFormattingAndLinksInBothThemes() {
        val source = "普通の文章\n".repeat(1000) + """

            ## 見出し

            **太字** [リンク](https://example.org) https://example.com

            品目 | 金額
            :--- | ---:
            A | 120
            B | 300

            - [ ] 未完了
            - [x] 完了
        """.trimIndent()
        for (markwon in listOf(provider.light, provider.dark)) {
            val text = markwon.toMarkdown(source)
            assertEquals(2, text.spans<HeadingSpan>().single().level)
            val bold = text.spans<StrongEmphasisSpan>().single()
            assertEquals("太字", text.toString().substring(text.getSpanStart(bold), text.getSpanEnd(bold)))
            assertEquals(setOf("https://example.org", "https://example.com"), text.spans<LinkSpan>().map { it.link }.toSet())
            assertEquals(3, text.spans<TableRowSpan>().size)
            assertEquals(2, text.spans<TaskListToggleSpan>().size)
        }
    }

    @Test
    fun tableInsideQuoteIsRenderedButPipesInCodeAndProseAreLiteral() {
        val source = """
            > | A | B |
            > | - | - |
            > | 1 | 2 |

            ordinary | text
            still | prose

            ```markdown
            | literal | table |
            | --- | --- |
            ```
        """.trimIndent()
        val text = provider.light.toMarkdown(source)
        assertEquals(2, text.spans<TableRowSpan>().size)
        assertEquals(1, text.spans<CodeBlockSpan>().size)
        assertTrue("ordinary | text" in text)
        assertTrue("| literal | table |" in text)
    }
}
