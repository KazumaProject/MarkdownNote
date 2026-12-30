package com.kazumaproject.markdownnote

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import android.view.View.MeasureSpec
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kazumaproject.markdownnote.ui.editor.NumberedNoteEditor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NumberedNoteEditorTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    private fun NumberedNoteEditor.show(value: TextFieldValue) =
        bind(value, Color.BLACK, Color.RED, Color.BLUE)

    @Test
    fun numbersFollowHardBreaksIncludingBlankAndTrailingLinesAfterRewrap() = instrumentation.runOnMainSync {
        val view = NumberedNoteEditor(instrumentation.targetContext)
        val first = "長い行".repeat(12)
        view.show(TextFieldValue("$first\r\n\n続き\n"))
        for (columns in listOf(10, 20)) {
            val width = view.paddingLeft + view.paddingRight + (view.textSize * columns).toInt()
            view.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
            view.layout(0, 0, width, view.measuredHeight)
            val lines = view.layout
            val second = lines.getLineForOffset(first.length + 2)
            assertTrue(second > 1)
            val bitmap = Bitmap.createBitmap(width, view.height, Bitmap.Config.ARGB_8888)
            try {
                view.draw(Canvas(bitmap))
                val numberedRows = (0 until lines.lineCount).filter { row ->
                    val baseline = view.getLineBounds(row, null)
                    (baseline - view.textSize.toInt() until baseline).any { y ->
                        (0 until view.paddingLeft).any { x -> Color.red(bitmap.getPixel(x, y)) > 0 }
                    }
                }
                assertEquals(listOf(0, second, second + 1, second + 2), numberedRows)
            } finally {
                bitmap.recycle()
            }
        }
    }

    @Test
    fun longParagraphAndAccessibilityEventsRecoverAfterReplacingText() = instrumentation.runOnMainSync {
        val view = NumberedNoteEditor(instrumentation.targetContext)
        val longLine = "文".repeat(100_000)
        view.show(TextFieldValue(longLine, TextRange(longLine.length)))
        assertEquals(View.LAYER_TYPE_SOFTWARE, view.layerType)

        val selection = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED)
        view.onInitializeAccessibilityEvent(selection)
        view.onPopulateAccessibilityEvent(selection)
        assertEquals(longLine.length, selection.fromIndex)
        assertEquals(longLine.length, selection.toIndex)
        assertTrue(selection.text.isEmpty())

        view.show(TextFieldValue("短い文"))
        assertEquals(View.LAYER_TYPE_NONE, view.layerType)
        val replacement = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED)
        replacement.beforeText = longLine
        view.onPopulateAccessibilityEvent(replacement)
        assertEquals(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED, replacement.eventType)
        assertEquals(AccessibilityEvent.CONTENT_CHANGE_TYPE_TEXT, replacement.contentChangeTypes)
        assertEquals(null, replacement.beforeText)

        val normal = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED)
        view.onPopulateAccessibilityEvent(normal)
        assertEquals(AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED, normal.eventType)
        assertEquals("短い文", normal.text.single().toString())
    }

    @Test
    fun inputAcrossDigitBoundaryPreservesSelectionAndComposition() = instrumentation.runOnMainSync {
        val view = NumberedNoteEditor(instrumentation.targetContext)
        val source = "行\n".repeat(98)
        view.show(TextFieldValue(source, TextRange(source.length)))
        val width = view.paddingLeft
        var latest = TextFieldValue()
        view.onEdit = { latest = it }
        val input = view.onCreateInputConnection(EditorInfo())!!
        input.commitText("\n", 1)
        assertTrue(view.paddingLeft > width)
        input.setComposingText("にほん", 1)
        val editable = view.text!!
        view.show(latest)
        assertSame(editable, view.text)
        assertEquals(source.length + 1, BaseInputConnection.getComposingSpanStart(editable))
        input.commitText("日本", 1)
        assertEquals("$source\n日本", latest.text)
        assertEquals(TextRange(latest.text.length), latest.selection)
        input.setSelection(latest.text.length, source.length + 1)
        assertEquals(TextRange(latest.text.length, source.length + 1), latest.selection)
    }
}
