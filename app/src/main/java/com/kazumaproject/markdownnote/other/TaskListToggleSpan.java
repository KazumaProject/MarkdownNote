package com.kazumaproject.markdownnote.other;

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

    public TaskListToggleSpan(@NonNull TaskListSpan span) {
        this.span = span;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void onClick(@NonNull View widget) {
        if (!(widget instanceof TextView)) {
            return;
        }
        final TextView textView = (TextView) widget;
        final CharSequence text = textView.getText();
        if (!(text instanceof Spanned)) {
            return;
        }
        final Spanned spanned = (Spanned) text;
        final TaskListToggleSpan[] allSpans = spanned.getSpans(0, spanned.length(), TaskListToggleSpan.class);
        Arrays.sort(allSpans, Comparator.comparingInt(spanned::getSpanStart));
        int occurrenceIndex = -1;
        for (int i = 0; i < allSpans.length; i++) {
            if (allSpans[i] == this) {
                occurrenceIndex = i;
                break;
            }
        }

        span.setDone(!span.isDone());
        widget.invalidate();

        if (occurrenceIndex >= 0) {
            final Object tag = textView.getTag(R.id.markwon_task_toggle_callback);
            if (tag instanceof Function1) {
                ((Function1<Integer, Unit>) tag).invoke(occurrenceIndex);
            }
        }
    }

    @Override
    public void updateDrawState(@NonNull TextPaint ds) {
        // no op, so task text is not styled like a hyperlink
    }
}
