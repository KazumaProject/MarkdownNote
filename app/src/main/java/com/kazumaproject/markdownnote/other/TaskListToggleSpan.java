package com.kazumaproject.markdownnote.other;

import android.text.Spannable;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.style.ClickableSpan;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;

import com.kazumaproject.markdownnote.R;

import java.util.Arrays;
import java.util.Comparator;

import io.noties.markwon.ext.tasklist.TaskListSpan;
import kotlin.Unit;
import kotlin.jvm.functions.Function1;

public class TaskListToggleSpan extends ClickableSpan {
    private final TaskListSpan span;
    private int occurrenceIndex = -1;

    public TaskListToggleSpan(@NonNull TaskListSpan span) {
        this.span = span;
    }

    public static void bind(@NonNull Spanned text) {
        final TaskListToggleSpan[] tasks = text.getSpans(0, text.length(), TaskListToggleSpan.class);
        if (tasks.length == 0) return;

        Arrays.sort(tasks, Comparator.comparingInt(text::getSpanStart));
        for (int i = 0; i < tasks.length; i++) {
            final TaskListToggleSpan task = tasks[i];
            task.occurrenceIndex = i;

            if (!(text instanceof Spannable)) continue;
            final Spannable editable = (Spannable) text;
            final int start = text.getSpanStart(task);
            int end = text.getSpanEnd(task);

            // Markwon extends a parent's click target through its children.
            if (i + 1 < tasks.length) {
                final int next = text.getSpanStart(tasks[i + 1]);
                if (next > start + 1 && next < end) {
                    end = next - 1; // newline before the child
                    editable.setSpan(task, start, end, text.getSpanFlags(task));
                }
            }

            // LinkMovementMethod invokes only the first clickable span at the tap.
            for (ClickableSpan link : text.getSpans(start, end, ClickableSpan.class)) {
                if (!(link instanceof TaskListToggleSpan)) {
                    editable.setSpan(link, text.getSpanStart(link), text.getSpanEnd(link),
                            text.getSpanFlags(link) | Spanned.SPAN_PRIORITY);
                }
            }
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public void onClick(@NonNull View widget) {
        if (!(widget instanceof TextView) || occurrenceIndex < 0) return;
        final Object tag = widget.getTag(R.id.markwon_task_toggle_callback);
        if (tag instanceof Function1) {
            span.setDone(!span.isDone());
            widget.invalidate();
            ((Function1<Integer, Unit>) tag).invoke(occurrenceIndex);
        }
    }

    @Override
    public void updateDrawState(@NonNull TextPaint ds) {
        // no op, so task text is not styled like a hyperlink
    }
}
