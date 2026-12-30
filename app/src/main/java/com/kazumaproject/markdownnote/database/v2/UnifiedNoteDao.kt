package com.kazumaproject.markdownnote.database.v2

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface UnifiedNoteDao {
    @Query("SELECT * FROM notes ORDER BY isPinned DESC, updatedAt DESC")
    fun observeAllNotes(): Flow<List<UnifiedNoteEntity>>

    @Query("SELECT * FROM notes ORDER BY isPinned DESC, updatedAt DESC")
    suspend fun getAllNotesOnce(): List<UnifiedNoteEntity>

    @Query("SELECT * FROM notes WHERE id = :id LIMIT 1")
    suspend fun getNoteById(id: String): UnifiedNoteEntity?

    @Query("SELECT * FROM notes WHERE id = :id LIMIT 1")
    fun observeNoteById(id: String): Flow<UnifiedNoteEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNote(note: UnifiedNoteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNotes(notes: List<UnifiedNoteEntity>)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun deleteNoteById(id: String)

    @Query("DELETE FROM notes WHERE id = :id AND (body = '' OR body = :blankDraft)")
    suspend fun discardEmptyNote(id: String, blankDraft: String): Int

    @Query("UPDATE notes SET body = :body, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateBody(id: String, body: String, updatedAt: Long)

    @Query("UPDATE notes SET emojiUnicode = :emojiUnicode, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateEmoji(id: String, emojiUnicode: Int, updatedAt: Long)

    @Query("UPDATE notes SET stickyColor = :stickyColor, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateStickyColor(id: String, stickyColor: String, updatedAt: Long)

    @Query("UPDATE notes SET writingDirection = :direction, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateWritingDirection(id: String, direction: String, updatedAt: Long)

    @Query("UPDATE notes SET isPinned = :isPinned, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updatePinned(id: String, isPinned: Boolean, updatedAt: Long)

    @Query("UPDATE notes SET isBookmarked = :isBookmarked WHERE id = :id")
    suspend fun updateBookmarked(id: String, isBookmarked: Boolean)

    @Query("UPDATE notes SET status = :status, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateStatus(id: String, status: String, updatedAt: Long)

    @Query("SELECT COUNT(*) FROM notes")
    suspend fun countNotes(): Int
}
