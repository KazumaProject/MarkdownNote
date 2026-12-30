package com.kazumaproject.markdownnote

import android.text.Spanned
import android.text.method.LinkMovementMethod
import android.text.style.ClickableSpan
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kazumaproject.markdownnote.di.AppModules
import com.kazumaproject.markdownnote.other.MarkdownUtils
import io.noties.markwon.core.spans.LinkSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TaskListToggleSpanTest {
    @Test
    fun nestedTaskAndInlineLinkHaveTheirOwnClickTargets() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val context = instrumentation.targetContext
            val textView = TextView(context).apply {
                movementMethod = LinkMovementMethod.getInstance()
            }
            val markdown = "- [ ] Parent\n  - [x] Child with [link](https://example.com)\n- [ ] Next"
            var updated = markdown
            val toggle: (Int) -> Unit = { updated = MarkdownUtils.toggleTaskAtOccurrence(markdown, it) }
            textView.setTag(R.id.markwon_task_toggle_callback, toggle)
            AppModules.provideMarkwonProvider(context).light.setMarkdown(textView, markdown)

            // LinkMovementMethod dispatches a tap to the first span at its offset.
            val text = textView.text as Spanned
            fun clickTarget(word: String): ClickableSpan {
                val offset = text.indexOf(word) + 1
                return text.getSpans(offset, offset, ClickableSpan::class.java).first()
            }

            clickTarget("Child").onClick(textView)
            assertEquals(markdown.replace("[x] Child", "[ ] Child"), updated)
            assertTrue(clickTarget("link") is LinkSpan)
            clickTarget("Parent").onClick(textView)
            assertEquals(markdown.replace("[ ] Parent", "[x] Parent"), updated)
        }
    }
}
