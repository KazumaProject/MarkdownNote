package com.kazumaproject.markdownnote.database.v2

import android.content.Context
import androidx.room.Room
import com.kazumaproject.markdownnote.database.note.NoteDatabase
import com.kazumaproject.markdownnote.database.note.NoteEntity
import com.kazumaproject.markdownnote.database.note_bookmark.NoteBookMarkDatabase
import com.kazumaproject.markdownnote.database.note_bookmark.NoteBookMarkEntity
import com.kazumaproject.markdownnote.database.note_draft.NoteDraftDatabase
import com.kazumaproject.markdownnote.database.note_draft.NoteDraftEntity
import com.kazumaproject.markdownnote.database.note_trash.NoteTrashDatabase
import com.kazumaproject.markdownnote.database.note_trash.NoteTrashEntity
import com.kazumaproject.markdownnote.model.NoteStatus
import com.kazumaproject.markdownnote.model.StickyColor
import com.kazumaproject.markdownnote.other.Constants.NOTE_BOOKMARK_DATABASE_NAME
import com.kazumaproject.markdownnote.other.Constants.NOTE_DATABASE_NAME
import com.kazumaproject.markdownnote.other.Constants.NOTE_DRAFT_DATABASE_NAME
import com.kazumaproject.markdownnote.other.Constants.NOTE_TRASH_DATABASE_NAME
import com.kazumaproject.markdownnote.preferences.AppPreferencesRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LegacyDatabaseMigrator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val unifiedNoteDao: UnifiedNoteDao,
    private val preferencesRepository: AppPreferencesRepository
) {
    private val migrationMutex = Mutex()

    suspend fun migrateIfNeeded() {
        migrationMutex.withLock {
            if (preferencesRepository.legacyMigratedV2.first()) return

            val legacyNotes = readLegacyIfExists(
                dbName = NOTE_DATABASE_NAME,
                klass = NoteDatabase::class.java
            ) { it.noteDao().getAllNotes().first() }

            val legacyDrafts = readLegacyIfExists(
                dbName = NOTE_DRAFT_DATABASE_NAME,
                klass = NoteDraftDatabase::class.java
            ) { it.noteDraftDao().getAllDraftNotes().first() }

            val legacyTrash = readLegacyIfExists(
                dbName = NOTE_TRASH_DATABASE_NAME,
                klass = NoteTrashDatabase::class.java
            ) { it.noteTrashDao().getAllTrashNotes().first() }

            val legacyBookmarks = readLegacyIfExists(
                dbName = NOTE_BOOKMARK_DATABASE_NAME,
                klass = NoteBookMarkDatabase::class.java
            ) { it.noteBookmarkDao().getAllBookmarkNotes().first() }

            val merged = mergeLegacyNotes(
                notes = legacyNotes,
                drafts = legacyDrafts,
                trash = legacyTrash,
                bookmarks = legacyBookmarks
            )

            if (merged.isNotEmpty()) {
                val existingIds = unifiedNoteDao.getAllNotesOnce().mapTo(HashSet()) { it.id }
                val toInsert = merged.filter { it.id !in existingIds }
                if (toInsert.isNotEmpty()) {
                    unifiedNoteDao.upsertNotes(toInsert)
                }
                Timber.i("Migrated ${toInsert.size} notes from legacy 4-DB schema")
            }

            preferencesRepository.setLegacyMigratedV2(true)
        }
    }

    private suspend fun <DB : androidx.room.RoomDatabase, T> readLegacyIfExists(
        dbName: String,
        klass: Class<DB>,
        reader: suspend (DB) -> List<T>
    ): List<T> {
        val dbFile = context.getDatabasePath(dbName)
        if (!dbFile.exists()) return emptyList()
        val db = Room.databaseBuilder(context, klass, dbName).build()
        return try {
            runCatching { reader(db) }
                .onFailure { Timber.w(it, "Failed reading legacy DB $dbName") }
                .getOrDefault(emptyList())
        } finally {
            runCatching { db.close() }
        }
    }

    companion object {
        /**
         * Pure merge helper preserved for unit tests and deterministic zero-loss migration.
         */
        fun mergeLegacyNotes(
            notes: List<NoteEntity>,
            drafts: List<NoteDraftEntity>,
            trash: List<NoteTrashEntity>,
            bookmarks: List<NoteBookMarkEntity>
        ): List<UnifiedNoteEntity> {
            val trashIds = trash.mapTo(HashSet()) { it.id }
            val bookmarkIds = bookmarks.mapTo(HashSet()) { it.id }
            val seenIds = LinkedHashMap<String, UnifiedNoteEntity>()

            for (note in notes) {
                val status = if (note.id in trashIds) NoteStatus.TRASH else NoteStatus.ACTIVE
                val isBookmarked = note.id in bookmarkIds && status != NoteStatus.TRASH
                seenIds[note.id] = UnifiedNoteEntity(
                    id = note.id,
                    body = note.body,
                    emojiUnicode = note.emojiUnicode,
                    status = status.id,
                    isBookmarked = isBookmarked,
                    isPinned = false,
                    stickyColor = StickyColor.NONE.id,
                    createdAt = note.createdAt,
                    updatedAt = note.updatedAt
                )
            }

            for (draft in drafts) {
                if (draft.id !in seenIds) {
                    seenIds[draft.id] = UnifiedNoteEntity(
                        id = draft.id,
                        body = draft.body,
                        emojiUnicode = draft.emojiUnicode,
                        status = NoteStatus.DRAFT.id,
                        isBookmarked = false,
                        isPinned = false,
                        stickyColor = StickyColor.NONE.id,
                        createdAt = draft.createdAt,
                        updatedAt = draft.updatedAt
                    )
                }
            }

            return seenIds.values.sortedByDescending { it.updatedAt }
        }
    }
}
