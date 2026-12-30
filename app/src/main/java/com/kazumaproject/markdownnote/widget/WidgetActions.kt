package com.kazumaproject.markdownnote.widget

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import com.kazumaproject.markdownnote.MainActivity
import com.kazumaproject.markdownnote.database.v2.MarkdownNoteDatabase
import com.kazumaproject.markdownnote.floating.FloatingStickyService
import com.kazumaproject.markdownnote.other.MarkdownUtils
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetDatabaseEntryPoint {
    fun markdownNoteDatabase(): MarkdownNoteDatabase
}

object WidgetActionKeys {
    val NoteId = ActionParameters.Key<String>("note_id")
    val LineIndex = ActionParameters.Key<Int>("line_index")
}

class ToggleWidgetTaskAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val noteId = parameters[WidgetActionKeys.NoteId] ?: return
        val lineIndex = parameters[WidgetActionKeys.LineIndex] ?: return
        val dao = EntryPointAccessors.fromApplication(
            context.applicationContext,
            WidgetDatabaseEntryPoint::class.java
        ).markdownNoteDatabase().unifiedNoteDao()

        val note = dao.getNoteById(noteId) ?: return
        val updatedBody = MarkdownUtils.toggleTaskAtLine(note.body, lineIndex)
        if (updatedBody != note.body) {
            dao.updateBody(noteId, updatedBody, System.currentTimeMillis())
            WidgetUpdater.refreshNow(context)
        }
    }
}

class CycleWidgetColorAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val noteId = parameters[WidgetActionKeys.NoteId] ?: return
        val dao = EntryPointAccessors.fromApplication(
            context.applicationContext,
            WidgetDatabaseEntryPoint::class.java
        ).markdownNoteDatabase().unifiedNoteDao()

        val note = dao.getNoteById(noteId) ?: return
        val next = note.stickyColorEnum.nextStickyTint()
        dao.updateStickyColor(noteId, next.id, System.currentTimeMillis())
        WidgetUpdater.refreshNow(context)
    }
}

class LaunchFloatingFromWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val noteId = parameters[WidgetActionKeys.NoteId] ?: return
        if (Settings.canDrawOverlays(context)) {
            FloatingStickyService.startWithNote(context, noteId)
        } else {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_LAUNCH_FLOATING_NOTE_ID, noteId)
            }
            context.startActivity(intent)
        }
    }
}
