package com.kazumaproject.markdownnote.database.v2

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.kazumaproject.markdownnote.model.NoteStatus
import com.kazumaproject.markdownnote.model.StickyColor
import com.kazumaproject.markdownnote.model.WritingDirection
import java.util.UUID

@Entity(tableName = "notes")
data class UnifiedNoteEntity(
    @PrimaryKey(autoGenerate = false)
    val id: String = UUID.randomUUID().toString(),
    val body: String,
    val emojiUnicode: Int,
    val status: String = NoteStatus.ACTIVE.id,
    val isBookmarked: Boolean = false,
    val isPinned: Boolean = false,
    val stickyColor: String = StickyColor.NONE.id,
    val writingDirection: String = WritingDirection.HORIZONTAL.id,
    val createdAt: Long,
    val updatedAt: Long
) {
    val noteStatus: NoteStatus
        get() = NoteStatus.fromId(status)

    val stickyColorEnum: StickyColor
        get() = StickyColor.fromId(stickyColor)

    val writingDirectionEnum: WritingDirection
        get() = WritingDirection.fromId(writingDirection)
}
