package com.kazumaproject.markdownnote.database.v2

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [UnifiedNoteEntity::class],
    version = 2,
    exportSchema = false
)
abstract class MarkdownNoteDatabase : RoomDatabase() {
    abstract fun unifiedNoteDao(): UnifiedNoteDao

    companion object {
        const val DATABASE_NAME = "markdown_note_v2.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE notes ADD COLUMN writingDirection TEXT NOT NULL DEFAULT 'horizontal'"
                )
            }
        }
    }
}
