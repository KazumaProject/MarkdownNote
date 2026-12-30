package com.kazumaproject.markdownnote.ui.editor

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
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
    private var starts = intArrayOf(0)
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
        snapshot = body
        starts = IntArray(1 + body.count { it == '\n' })
        var index = 1
        body.forEachIndexed { offset, c -> if (c == '\n') starts[index++] = offset + 1 }
        val width = ceil(numbers.measureText(starts.size.toString().padStart(2, '0'))).toInt()
        val left = width + 2 * gap
        if (paddingLeft != left) setPadding(left, inset, inset, inset)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val lines = layout ?: return
        val first = lines.getLineForVertical(scrollY)
        val last = lines.getLineForVertical(scrollY + height - extendedPaddingTop - extendedPaddingBottom)
        // Only hard line breaks advance the source number. A wrapped continuation
        // at the top of the viewport must not repeat its original number.
        val start = starts.binarySearch(lines.getLineStart(first))
        var index = if (start >= 0) start else -start - 1
        val x = (scrollX + paddingLeft - gap).toFloat()
        val checkpoint = canvas.save()
        canvas.clipRect(scrollX, scrollY + extendedPaddingTop, scrollX + paddingLeft, scrollY + height - extendedPaddingBottom)
        while (index < starts.size) {
            val row = lines.getLineForOffset(starts[index])
            if (row > last) break
            canvas.drawText((index + 1).toString(), x, getLineBounds(row, null).toFloat(), numbers)
            index++
        }
        canvas.restoreToCount(checkpoint)
    }
}
