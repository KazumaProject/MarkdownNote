package com.kazumaproject.markdownnote.ui.components

import android.text.Spanned
import android.text.method.LinkMovementMethod
import android.util.TypedValue
import android.widget.TextView
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import com.kazumaproject.markdownnote.R
import io.noties.markwon.Markwon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

// The theme's Markwon instance and its parser plugins are shared between editors.
private val renderDispatcher = Dispatchers.Default.limitedParallelism(1)

internal class RenderedMarkdown(val source: String, val content: Spanned)

@Composable
internal fun rememberMarkdownPreview(markwon: Markwon, markdown: String): RenderedMarkdown? {
    var preview by remember(markwon) { mutableStateOf<RenderedMarkdown?>(null) }
    LaunchedEffect(markwon, markdown) {
        if (preview != null) delay(150) // coalesce typing in split mode
        preview = withContext(renderDispatcher) {
            RenderedMarkdown(markdown, markwon.toMarkdown(markdown.ifBlank { "*Empty note*" }))
        }
    }
    return preview
}

@Composable
internal fun MarkwonPreview(
    markwon: Markwon,
    preview: RenderedMarkdown?,
    textColor: Color,
    linkColor: Color,
    modifier: Modifier = Modifier,
    textSizeSp: Float = 15.5f,
    onToggleTask: ((occurrenceIndex: Int) -> Unit)? = null
) {
    if (preview == null) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = linkColor)
        return
    }
    val textArgb = textColor.toArgb()
    val linkArgb = linkColor.toArgb()

    AndroidView(
        modifier = modifier,
        factory = { context ->
            TextView(context).apply {
                isVerticalScrollBarEnabled = true
                movementMethod = LinkMovementMethod.getInstance()
                setTextIsSelectable(false)
                setLineSpacing(0f, 1.32f)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp)
                setTextColor(textArgb)
                setLinkTextColor(linkArgb)
            }
        },
        update = { textView ->
            textView.setTextColor(textArgb)
            textView.setLinkTextColor(linkArgb)
            textView.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp)

            textView.setTag(R.id.markwon_task_toggle_callback, onToggleTask)
            if (textView.tag !== preview) {
                textView.tag = preview
                markwon.setParsedMarkdown(textView, preview.content)
            }
        },
        onRelease = { textView ->
            // Prevent retaining Compose/ViewModel lambdas after view disposal
            textView.setTag(R.id.markwon_task_toggle_callback, null)
            textView.tag = null
        }
    )
}
