package com.kazumaproject.markdownnote.ui.editor

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.accessibility.AccessibilityEvent
import androidx.appcompat.widget.AppCompatEditText
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.core.widget.doAfterTextChanged
import kotlin.math.ceil
import kotlin.math.roundToInt

/** A bounded editor. Android's text layout handles scrolling, wrapping and IME caret tracking. */
internal class NumberedNoteEditor(context: Context) : AppCompatEditText(context) {
    private val density = resources.displayMetrics.density
    private val gap = (10 * density).roundToInt()
    private val inset = (14 * density).roundToInt()
    private val numbers = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.MONOSPACE
        textAlign = Paint.Align.RIGHT
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 12f, resources.displayMetrics)
    }
    private var starts = IntArray(16)
    private var lineCountInSource = 1
    private var hasLongParagraph = false
    private var snapshot = ""
    private var binding = false
    var onEdit: ((TextFieldValue) -> Unit)? = null

    init {
        // The ViewModel owns the draft. Saving another copy in the view hierarchy can
        // overflow the activity's saved state for large notes.
        isSaveEnabled = false
        // EmojiCompat forces a full DynamicLayout reflow on each edit. Use platform glyphs.
        isEmojiCompatEnabled = false
        background = null
        gravity = Gravity.TOP or Gravity.START
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        setHorizontallyScrolling(false)
        typeface = Typeface.MONOSPACE
        textSize = 15f
        setLineSpacing(0f, 1.25f)
        isVerticalScrollBarEnabled = true
        updateLines("")
        doAfterTextChanged { editable ->
            if (!binding && editable != null) {
                val body = editable.toString()
                if (body != snapshot) {
                    updateLines(body)
                    onEdit?.invoke(TextFieldValue(body, selection()))
                }
            }
        }
    }

    private fun selection() = TextRange(selectionStart.coerceAtLeast(0), selectionEnd.coerceAtLeast(0))

    override fun onSelectionChanged(selStart: Int, selEnd: Int) {
        super.onSelectionChanged(selStart, selEnd)
        if (!binding && selStart >= 0 && selEnd >= 0 && onEdit != null && length() == snapshot.length) {
            onEdit?.invoke(TextFieldValue(snapshot, TextRange(selStart, selEnd)))
        }
    }

    fun bind(value: TextFieldValue, foreground: Int, muted: Int, accent: Int) {
        if (currentTextColor != foreground) setTextColor(foreground)
        if (numbers.color != muted) {
            numbers.color = muted
            setHintTextColor(muted)
            invalidate()
        }
        if (Build.VERSION.SDK_INT >= 29) textCursorDrawable?.setTint(accent)

        // Never replace the Editable for an echo of local typing: it carries IME
        // composing spans, the selection and Android's incremental layout.
        binding = true
        try {
            if (snapshot != value.text) {
                updateLines(value.text)
                setText(value.text)
            }
            if (selection() != value.selection) {
                setSelection(value.selection.start, value.selection.end)
            }
        } finally {
            binding = false
        }
    }

    private fun updateLines(body: String) {
        // Appending to a note doesn't change any existing line start.
        val appended = body.startsWith(snapshot)
        var offset = if (appended) snapshot.length else 0
        if (!appended) {
            lineCountInSource = 1
            hasLongParagraph = false
        }
        snapshot = body
        while (true) {
            val newline = body.indexOf('\n', offset)
            val end = if (newline < 0) body.length else newline
            if (end - starts[lineCountInSource - 1] >= LONG_PARAGRAPH) hasLongParagraph = true
            if (newline < 0) break
            if (lineCountInSource == starts.size) starts = starts.copyOf(starts.size * 2)
            offset = newline + 1
            starts[lineCountInSource++] = offset
        }
        // Hardware text blocks end at paragraph boundaries. For huge unbroken
        // paragraphs, draw just the visible rows instead of recording the entire block.
        val layer = if (hasLongParagraph) LAYER_TYPE_SOFTWARE else LAYER_TYPE_NONE
        if (layerType != layer) setLayerType(layer, null)

        val width = ceil(numbers.measureText(lineCountInSource.toString().padStart(2, '0'))).toInt()
        val left = width + 2 * gap
        if (paddingLeft != left) setPadding(left, inset, inset, inset)
        invalidate()
    }

    override fun onPopulateAccessibilityEvent(event: AccessibilityEvent) {
        // A full before/after pair on every keystroke can overflow Binder. Ask
        // services to refresh this node and keep selection offsets absolute.
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED &&
            (length() > LARGE_NOTE || (event.beforeText?.length ?: 0) > LARGE_NOTE)
        ) {
            event.eventType = AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
            event.contentChangeTypes = AccessibilityEvent.CONTENT_CHANGE_TYPE_TEXT
            event.beforeText = null
            return
        }
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED && length() > LARGE_NOTE) {
            return
        }
        super.onPopulateAccessibilityEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val lines = layout ?: return
        val first = lines.getLineForVertical(scrollY)
        val last = lines.getLineForVertical(scrollY + height - extendedPaddingTop - extendedPaddingBottom)
        // Only hard line breaks advance the source number. A wrapped continuation
        // at the top of the viewport must not repeat its original number.
        val start = starts.binarySearch(lines.getLineStart(first), toIndex = lineCountInSource)
        var index = if (start >= 0) start else -start - 1
        val x = (scrollX + paddingLeft - gap).toFloat()
        val checkpoint = canvas.save()
        canvas.clipRect(scrollX, scrollY + extendedPaddingTop, scrollX + paddingLeft, scrollY + height - extendedPaddingBottom)
        while (index < lineCountInSource) {
            val row = lines.getLineForOffset(starts[index])
            if (row > last) break
            canvas.drawText((index + 1).toString(), x, getLineBounds(row, null).toFloat(), numbers)
            index++
        }
        canvas.restoreToCount(checkpoint)
    }

    private companion object {
        const val LONG_PARAGRAPH = 32 * 1024
        const val LARGE_NOTE = 64 * 1024
    }
}
