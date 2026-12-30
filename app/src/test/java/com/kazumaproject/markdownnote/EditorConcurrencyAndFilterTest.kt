package com.kazumaproject.markdownnote

import com.kazumaproject.markdownnote.database.v2.UnifiedNoteEntity
import com.kazumaproject.markdownnote.model.HomeFilter
import com.kazumaproject.markdownnote.model.NoteStatus
import com.kazumaproject.markdownnote.ui.NoteEditorStateReducer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorConcurrencyAndFilterTest {

    private fun note(
        id: String,
        body: String,
        status: NoteStatus = NoteStatus.ACTIVE,
        emoji: Int = 0x1F4A1,
        isPinned: Boolean = false,
        isBookmarked: Boolean = false
    ) = UnifiedNoteEntity(
        id = id,
        body = body,
        emojiUnicode = emoji,
        status = status.id,
        isBookmarked = isBookmarked,
        isPinned = isPinned,
        createdAt = 100L,
        updatedAt = 200L
    )

    @Test
    fun activeAndDraftCountsMatchFilteredListsExactly() {
        val notes = listOf(
            note("a1", "Active 1", status = NoteStatus.ACTIVE, emoji = 0x1F680, isPinned = true),
            note("a2", "Active 2", status = NoteStatus.ACTIVE, emoji = 0x1F4A1, isBookmarked = true),
            note("d1", "Draft 1", status = NoteStatus.DRAFT, emoji = 0x1F4DD),
            note("t1", "Trash 1", status = NoteStatus.TRASH, emoji = 0x1F5D1)
        )

        val allList = NoteEditorStateReducer.filterNotes(notes, HomeFilter.All, "")
        val draftList = NoteEditorStateReducer.filterNotes(notes, HomeFilter.Drafts, "")
        val trashList = NoteEditorStateReducer.filterNotes(notes, HomeFilter.Trash, "")
        val pinnedList = NoteEditorStateReducer.filterNotes(notes, HomeFilter.Pinned, "")
        val likedList = NoteEditorStateReducer.filterNotes(notes, HomeFilter.Bookmarked, "")
        val emojiList = NoteEditorStateReducer.filterNotes(notes, HomeFilter.EmojiCategory(0x1F680), "")

        assertEquals(2, NoteEditorStateReducer.countActiveNotes(notes))
        assertEquals(allList.size, NoteEditorStateReducer.countActiveNotes(notes))
        assertEquals(1, NoteEditorStateReducer.countDraftNotes(notes))
        assertEquals(draftList.size, NoteEditorStateReducer.countDraftNotes(notes))
        assertEquals(listOf("t1"), trashList.map { it.id })
        assertEquals(listOf("a1"), pinnedList.map { it.id })
        assertEquals(listOf("a2"), likedList.map { it.id })
        assertEquals(listOf("a1"), emojiList.map { it.id })
    }

    @Test
    fun cleanEditorAdoptsExternalUpdatesFromFloatingOrWidget() {
        val effective = NoteEditorStateReducer.resolveEffectiveDraftBody(
            isDirty = false,
            localDraftBody = "- [ ] Milk",
            latestDbBody = "- [x] Milk"
        )
        assertEquals("- [x] Milk", effective)
    }

    @Test
    fun dirtyEditorPreservesUnsavedTypingWhenTogglingTask() {
        val result = NoteEditorStateReducer.applyTaskToggle(
            isDirty = true,
            localDraftBody = "# Todo\n- [ ] Task A\n- [ ] Task B (typed locally)",
            latestDbBody = "# Todo\n- [ ] Task A\n- [ ] Task B",
            occurrenceIndex = 0
        )
        assertTrue(result.contains("- [x] Task A"))
        assertTrue(result.contains("- [ ] Task B (typed locally)"))
    }

    @Test
    fun verticalFilterAndCountAndLineToggleWorkTogether() {
        val vNote = note("v1", "# 縦\n- [ ] 項目", status = NoteStatus.ACTIVE).copy(writingDirection = "vertical")
        val vTrash = note("vt", "# 消\n- [ ] 項目", status = NoteStatus.TRASH).copy(writingDirection = "vertical")
        val hNote = note("h1", "# 横", status = NoteStatus.ACTIVE)
        val all = listOf(vNote, vTrash, hNote)

        assertEquals(1, NoteEditorStateReducer.countVerticalNotes(all))
        assertEquals(listOf("v1"), NoteEditorStateReducer.filterNotes(all, HomeFilter.Vertical, "").map { it.id })

        val toggled = NoteEditorStateReducer.applyTaskToggleByLine(
            isDirty = true,
            localDraftBody = "# 縦\n- [ ] 項目\n追記中",
            latestDbBody = "# 縦\n- [ ] 項目",
            lineIndex = 1
        )
        assertEquals("# 縦\n- [x] 項目\n追記中", toggled)
    }
}
