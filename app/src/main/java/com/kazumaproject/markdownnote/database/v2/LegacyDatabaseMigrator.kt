package com.kazumaproject.markdownnote.database.v2

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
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
import kotlinx.coroutines.CancellationException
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

            if (importLegacyDatabases(context, unifiedNoteDao)) {
                preferencesRepository.setLegacyMigratedV2(true)
            }
        }
    }

    companion object {
        // Read all sources before writing. Missing databases are normal, failed reads must be retried.
        internal suspend fun importLegacyDatabases(context: Context, unifiedNoteDao: UnifiedNoteDao): Boolean {
            val legacyNotes = context.readLegacyIfExists(
                dbName = NOTE_DATABASE_NAME,
                klass = NoteDatabase::class.java
            ) { it.noteDao().getAllNotes().first() } ?: return false

            val legacyDrafts = context.readLegacyIfExists(
                dbName = NOTE_DRAFT_DATABASE_NAME,
                klass = NoteDraftDatabase::class.java
            ) { it.noteDraftDao().getAllDraftNotes().first() } ?: return false

            val legacyTrash = context.readLegacyIfExists(
                dbName = NOTE_TRASH_DATABASE_NAME,
                klass = NoteTrashDatabase::class.java
            ) { it.noteTrashDao().getAllTrashNotes().first() } ?: return false

            val legacyBookmarks = context.readLegacyIfExists(
                dbName = NOTE_BOOKMARK_DATABASE_NAME,
                klass = NoteBookMarkDatabase::class.java
            ) { it.noteBookmarkDao().getAllBookmarkNotes().first() } ?: return false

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

            return true
        }

        private suspend fun <DB : RoomDatabase, T> Context.readLegacyIfExists(
            dbName: String,
            klass: Class<DB>,
            reader: suspend (DB) -> List<T>
        ): List<T>? {
            if (!getDatabasePath(dbName).exists()) return emptyList()
            val db = Room.databaseBuilder(this, klass, dbName).build()
            return try {
                reader(db)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Timber.w(error, "Failed reading legacy DB $dbName, deferring migration")
                null
            } finally {
                db.close()
            }
        }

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

            // v1 saved edits to a draft as a note with the same ID, leaving the draft accessible.
            // Keep distinct versions under stable IDs so retrying the import cannot duplicate them.
            val draftIds = drafts.mapTo(HashSet()) { it.id }
            for (draft in drafts) {
                val saved = seenIds[draft.id]
                if (saved?.body == draft.body && saved.emojiUnicode == draft.emojiUnicode) continue
                var id = draft.id
                if (saved != null) {
                    do {
                        id = "draft:$id"
                    } while (id in seenIds || id in draftIds)
                }
                seenIds[id] = UnifiedNoteEntity(
                    id = id,
                    body = draft.body,
                    emojiUnicode = draft.emojiUnicode,
                    status = NoteStatus.DRAFT.id,
                    createdAt = draft.createdAt,
                    updatedAt = draft.updatedAt
                )
            }

            return seenIds.values.sortedByDescending { it.updatedAt }
        }
    }
}
