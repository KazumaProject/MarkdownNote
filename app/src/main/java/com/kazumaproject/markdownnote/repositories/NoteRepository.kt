package com.kazumaproject.markdownnote.repositories

import android.content.Context
import com.kazumaproject.markdownnote.database.v2.LegacyDatabaseMigrator
import com.kazumaproject.markdownnote.database.v2.UnifiedNoteDao
import com.kazumaproject.markdownnote.database.v2.UnifiedNoteEntity
import com.kazumaproject.markdownnote.model.NoteStatus
import com.kazumaproject.markdownnote.model.StickyColor
import com.kazumaproject.markdownnote.model.WritingDirection
import com.kazumaproject.markdownnote.other.MarkdownUtils
import com.kazumaproject.markdownnote.widget.WidgetUpdater
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NoteRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val unifiedNoteDao: UnifiedNoteDao,
    private val legacyDatabaseMigrator: LegacyDatabaseMigrator
) {
    fun observeAllNotes(): Flow<List<UnifiedNoteEntity>> = unifiedNoteDao.observeAllNotes()

    fun observeNoteById(id: String): Flow<UnifiedNoteEntity?> = unifiedNoteDao.observeNoteById(id)

    suspend fun getAllNotesOnce(): List<UnifiedNoteEntity> = unifiedNoteDao.getAllNotesOnce()

    suspend fun getNoteById(id: String): UnifiedNoteEntity? = unifiedNoteDao.getNoteById(id)

    suspend fun ensureLegacyMigrated() {
        legacyDatabaseMigrator.migrateIfNeeded()
    }

    suspend fun createNote(
        body: String = "",
        emojiUnicode: Int = MarkdownUtils.DEFAULT_EMOJI_CODEPOINT,
        stickyColor: StickyColor = StickyColor.NONE,
        isPinned: Boolean = stickyColor != StickyColor.NONE,
        status: NoteStatus = NoteStatus.ACTIVE,
        writingDirection: WritingDirection = WritingDirection.HORIZONTAL
    ): UnifiedNoteEntity {
        val now = System.currentTimeMillis()
        val note = UnifiedNoteEntity(
            id = UUID.randomUUID().toString(),
            body = body,
            emojiUnicode = emojiUnicode,
            status = status.id,
            isBookmarked = false,
            isPinned = isPinned,
            stickyColor = stickyColor.id,
            writingDirection = writingDirection.id,
            createdAt = now,
            updatedAt = now
        )
        unifiedNoteDao.upsertNote(note)
        notifyWidgets()
        return note
    }

    suspend fun upsertNote(note: UnifiedNoteEntity) {
        unifiedNoteDao.upsertNote(note)
        notifyWidgets()
    }

    suspend fun upsertNotes(notes: List<UnifiedNoteEntity>) {
        if (notes.isEmpty()) return
        unifiedNoteDao.upsertNotes(notes)
        notifyWidgets()
    }

    suspend fun updateBody(id: String, body: String) {
        unifiedNoteDao.updateBody(id, body, System.currentTimeMillis())
        notifyWidgets()
    }

    suspend fun updateEmoji(id: String, emojiUnicode: Int) {
        unifiedNoteDao.updateEmoji(id, emojiUnicode, System.currentTimeMillis())
        notifyWidgets()
    }

    suspend fun updateStickyColor(id: String, stickyColor: StickyColor) {
        unifiedNoteDao.updateStickyColor(id, stickyColor.id, System.currentTimeMillis())
        notifyWidgets()
    }

    suspend fun updatePinned(id: String, isPinned: Boolean) {
        unifiedNoteDao.updatePinned(id, isPinned, System.currentTimeMillis())
        notifyWidgets()
    }

    suspend fun updateBookmarked(id: String, isBookmarked: Boolean) {
        unifiedNoteDao.updateBookmarked(id, isBookmarked)
        notifyWidgets()
    }

    suspend fun updateStatus(id: String, status: NoteStatus) {
        unifiedNoteDao.updateStatus(id, status.id, System.currentTimeMillis())
        notifyWidgets()
    }

    suspend fun deleteNotePermanently(id: String) {
        unifiedNoteDao.deleteNoteById(id)
        notifyWidgets()
    }

    suspend fun discardEmptyNote(id: String, blankDraft: String) {
        require(blankDraft.isBlank())
        if (unifiedNoteDao.discardEmptyNote(id, blankDraft) != 0) notifyWidgets()
    }

    suspend fun toggleTaskAtLine(id: String, lineIndex: Int) {
        val current = unifiedNoteDao.getNoteById(id) ?: return
        val updated = MarkdownUtils.toggleTaskAtLine(current.body, lineIndex)
        if (updated != current.body) {
            unifiedNoteDao.updateBody(id, updated, System.currentTimeMillis())
            notifyWidgets()
        }
    }

    suspend fun toggleTaskAtOccurrence(id: String, occurrenceIndex: Int) {
        val current = unifiedNoteDao.getNoteById(id) ?: return
        val updated = MarkdownUtils.toggleTaskAtOccurrence(current.body, occurrenceIndex)
        if (updated != current.body) {
            unifiedNoteDao.updateBody(id, updated, System.currentTimeMillis())
            notifyWidgets()
        }
    }

    suspend fun cycleStickyColor(id: String) {
        val current = unifiedNoteDao.getNoteById(id) ?: return
        val next = current.stickyColorEnum.nextStickyTint()
        unifiedNoteDao.updateStickyColor(id, next.id, System.currentTimeMillis())
        notifyWidgets()
    }

    suspend fun updateWritingDirection(id: String, direction: WritingDirection) {
        unifiedNoteDao.updateWritingDirection(id, direction.id, System.currentTimeMillis())
        notifyWidgets()
    }

    suspend fun toggleWritingDirection(id: String): WritingDirection? {
        val current = unifiedNoteDao.getNoteById(id) ?: return null
        val next = current.writingDirectionEnum.toggle()
        unifiedNoteDao.updateWritingDirection(id, next.id, System.currentTimeMillis())
        notifyWidgets()
        return next
    }

    private fun notifyWidgets() {
        runCatching { WidgetUpdater.scheduleRefresh(context) }
    }
}
