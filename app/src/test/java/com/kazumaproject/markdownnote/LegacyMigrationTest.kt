package com.kazumaproject.markdownnote

import com.kazumaproject.markdownnote.database.note.NoteEntity
import com.kazumaproject.markdownnote.database.note_bookmark.NoteBookMarkEntity
import com.kazumaproject.markdownnote.database.note_draft.NoteDraftEntity
import com.kazumaproject.markdownnote.database.note_trash.NoteTrashEntity
import com.kazumaproject.markdownnote.database.v2.LegacyDatabaseMigrator
import com.kazumaproject.markdownnote.model.NoteStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LegacyMigrationTest {

    @Test
    fun mergeLegacyNotesPreservesAllStatusesAndDeduplicates() {
        val notes = listOf(
            NoteEntity(body = "Active", emojiUnicode = 0x1F4A1, createdAt = 10, updatedAt = 30, id = "a"),
            NoteEntity(body = "Bookmarked", emojiUnicode = 0x1F680, createdAt = 10, updatedAt = 50, id = "b"),
            NoteEntity(body = "Trashed", emojiUnicode = 0x1F5D1, createdAt = 10, updatedAt = 20, id = "t")
        )
        val drafts = listOf(
            NoteDraftEntity(body = "Draft unique", emojiUnicode = 0x1F4DD, createdAt = 10, updatedAt = 40, id = "d"),
            NoteDraftEntity(body = "Active", emojiUnicode = 0x1F4A1, createdAt = 10, updatedAt = 15, id = "a")
        )
        val trash = listOf(NoteTrashEntity(createdAt = 10, updatedAt = 21, id = "t"))
        val bookmarks = listOf(
            NoteBookMarkEntity(createdAt = 10, updatedAt = 51, id = "b"),
            NoteBookMarkEntity(createdAt = 10, updatedAt = 22, id = "t")
        )

        val merged = LegacyDatabaseMigrator.mergeLegacyNotes(notes, drafts, trash, bookmarks)
        assertEquals(4, merged.size)

        val byId = merged.associateBy { it.id }
        assertEquals(NoteStatus.ACTIVE, byId.getValue("a").noteStatus)
        assertEquals("Active", byId.getValue("a").body)
        assertEquals(NoteStatus.ACTIVE, byId.getValue("b").noteStatus)
        assertTrue(byId.getValue("b").isBookmarked)
        assertEquals(NoteStatus.TRASH, byId.getValue("t").noteStatus)
        assertFalse(byId.getValue("t").isBookmarked)
        assertEquals(NoteStatus.DRAFT, byId.getValue("d").noteStatus)
    }

    @Test
    fun savedDraftWithSameIdAndDifferentBodyMigratesBothVersions() {
        val note = NoteEntity("Saved", 128161, 10, 30, "a")
        val draft = NoteDraftEntity("Original", 128161, 10, 10, "a")
        fun merge() = LegacyDatabaseMigrator.mergeLegacyNotes(
            listOf(note), listOf(draft), emptyList(), emptyList()
        )
        val merged = merge()
        assertEquals(listOf("Saved", "Original"), merged.map { it.body })
        assertEquals(listOf(NoteStatus.ACTIVE, NoteStatus.DRAFT), merged.map { it.noteStatus })
        assertEquals("a", merged.first().id)
        assertEquals(2, merged.distinctBy { it.id }.size)
        assertEquals(merged, merge())
    }
}
