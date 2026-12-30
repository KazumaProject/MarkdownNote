package com.kazumaproject.markdownnote

import android.content.Context
import android.content.ContextWrapper
import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kazumaproject.markdownnote.database.note.NoteDatabase
import com.kazumaproject.markdownnote.database.note.NoteEntity
import com.kazumaproject.markdownnote.database.note_trash.NoteTrashDatabase
import com.kazumaproject.markdownnote.database.note_trash.NoteTrashEntity
import com.kazumaproject.markdownnote.database.v2.LegacyDatabaseMigrator
import com.kazumaproject.markdownnote.database.v2.MarkdownNoteDatabase
import com.kazumaproject.markdownnote.model.NoteStatus
import com.kazumaproject.markdownnote.other.Constants.NOTE_DATABASE_NAME
import com.kazumaproject.markdownnote.other.Constants.NOTE_TRASH_DATABASE_NAME
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class LegacyDatabaseMigrationRetryTest {
    @Test
    fun unreadableTrashDatabaseDefersImportUntilRetry() = runBlocking(Dispatchers.IO) {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(app.cacheDir, "legacy-migration-${System.nanoTime()}").apply { mkdirs() }
        val context = object : ContextWrapper(app) {
            override fun getApplicationContext(): Context = this
            override fun getDatabasePath(name: String) = File(directory, File(name).name)
            override fun openOrCreateDatabase(
                name: String, mode: Int, factory: SQLiteDatabase.CursorFactory?, handler: DatabaseErrorHandler?
            ): SQLiteDatabase = app.openOrCreateDatabase(getDatabasePath(name).path, mode, factory, handler)
            override fun openOrCreateDatabase(
                name: String, mode: Int, factory: SQLiteDatabase.CursorFactory?
            ): SQLiteDatabase = app.openOrCreateDatabase(getDatabasePath(name).path, mode, factory)
            override fun deleteDatabase(name: String) = app.deleteDatabase(getDatabasePath(name).path)
        }
        val db = Room.inMemoryDatabaseBuilder(context, MarkdownNoteDatabase::class.java).build()
        val dao = db.unifiedNoteDao()
        try {
            val notes = Room.databaseBuilder(context, NoteDatabase::class.java, NOTE_DATABASE_NAME).build()
            try {
                notes.noteDao().insertNote(NoteEntity("Trashed", 128161, 10, 20, "t"))
            } finally {
                notes.close()
            }
            val trash = Room.databaseBuilder(context, NoteTrashDatabase::class.java, NOTE_TRASH_DATABASE_NAME).build()
            try {
                trash.noteTrashDao().insertTrashNote(NoteTrashEntity(10, 20, "t"))
                // Simulate a read failure without deleting the legacy data.
                trash.openHelper.writableDatabase.version = 2
            } finally {
                trash.close()
            }

            assertFalse(LegacyDatabaseMigrator.importLegacyDatabases(context, dao))
            assertTrue(dao.getAllNotesOnce().isEmpty())

            val file = context.getDatabasePath(NOTE_TRASH_DATABASE_NAME)
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use {
                it.version = 1
            }
            assertTrue(LegacyDatabaseMigrator.importLegacyDatabases(context, dao))
            assertEquals(NoteStatus.TRASH, dao.getNoteById("t")?.noteStatus)
        } finally {
            db.close()
            directory.deleteRecursively()
        }
    }
}
