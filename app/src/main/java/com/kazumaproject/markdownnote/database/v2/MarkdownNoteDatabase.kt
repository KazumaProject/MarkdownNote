package com.kazumaproject.markdownnote.database.v2

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [UnifiedNoteEntity::class],
    version = 1,
    exportSchema = false
)
abstract class MarkdownNoteDatabase : RoomDatabase() {
    abstract fun unifiedNoteDao(): UnifiedNoteDao

    companion object {
        const val DATABASE_NAME = "markdown_note_v2.db"
    }
}
