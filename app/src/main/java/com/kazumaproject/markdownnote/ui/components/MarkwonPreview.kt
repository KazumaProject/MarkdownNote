package com.kazumaproject.markdownnote.ui.components

import android.text.method.LinkMovementMethod
import android.util.TypedValue
import android.widget.TextView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import com.kazumaproject.markdownnote.R
import io.noties.markwon.Markwon

@Composable
fun MarkwonPreview(
    markwon: Markwon,
    markdown: String,
    textColor: Color,
    linkColor: Color,
    modifier: Modifier = Modifier,
    textSizeSp: Float = 15.5f,
    onToggleTask: ((occurrenceIndex: Int) -> Unit)? = null
) {
    val latestOnToggle = rememberUpdatedState(onToggleTask)
    val textArgb = textColor.toArgb()
    val linkArgb = linkColor.toArgb()

    AndroidView(
        modifier = modifier,
        factory = { context ->
            TextView(context).apply {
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

            val callback: ((Int) -> Unit)? = if (latestOnToggle.value != null) {
                { idx -> latestOnToggle.value?.invoke(idx) }
            } else {
                null
            }
            textView.setTag(R.id.markwon_task_toggle_callback, callback)

            val renderKey = Triple(markdown, textArgb, markwon)
            if (textView.tag != renderKey) {
                textView.tag = renderKey
                markwon.setMarkdown(textView, markdown.ifBlank { "*Empty note*" })
            }
        },
        onRelease = { textView ->
            // Prevent retaining Compose/ViewModel lambdas after view disposal
            textView.setTag(R.id.markwon_task_toggle_callback, null)
            textView.tag = null
        }
    )
}
