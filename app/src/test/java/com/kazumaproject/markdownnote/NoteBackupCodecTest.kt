package com.kazumaproject.markdownnote

import com.google.gson.GsonBuilder
import com.kazumaproject.markdownnote.database.v2.UnifiedNoteEntity
import com.kazumaproject.markdownnote.model.NoteStatus
import com.kazumaproject.markdownnote.model.StickyColor
import com.kazumaproject.markdownnote.other.NoteBackupCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteBackupCodecTest {

    private val gson = GsonBuilder().disableHtmlEscaping().create()

    @Test
    fun decodeLegacyV1BackupDefaultsNewFieldsSafely() {
        val v1Json = """
            [
              {
                "id": "old-1",
                "body": "# Legacy Note\nHello",
                "emojiUnicode": 128161,
                "createdAt": 1000,
                "updatedAt": 2000
              }
            ]
        """.trimIndent()

        val decoded = NoteBackupCodec.decodeBackupJson(v1Json, gson)
        assertEquals(1, decoded.size)
        val note = decoded[0]
        assertEquals("old-1", note.id)
        assertEquals("# Legacy Note\nHello", note.body)
        assertEquals(128161, note.emojiUnicode)
        assertEquals(NoteStatus.ACTIVE, note.noteStatus)
        assertEquals(StickyColor.NONE, note.stickyColorEnum)
        assertFalse(note.isBookmarked)
        assertFalse(note.isPinned)
    }

    @Test
    fun encodeAndDecodeV2RoundTrip() {
        val input = listOf(
            UnifiedNoteEntity(
                id = "n-1",
                body = "# Sticky\n- [ ] buy coffee",
                emojiUnicode = 0x1F4CC,
                status = NoteStatus.ACTIVE.id,
                isBookmarked = true,
                isPinned = true,
                stickyColor = StickyColor.CREAM.id,
                writingDirection = com.kazumaproject.markdownnote.model.WritingDirection.VERTICAL.id,
                createdAt = 100L,
                updatedAt = 200L
            )
        )
        val json = NoteBackupCodec.encodeBackupJson(input, gson)
        val decoded = NoteBackupCodec.decodeBackupJson(json, gson)
        assertEquals(1, decoded.size)
        val out = decoded[0]
        assertEquals("n-1", out.id)
        assertTrue(out.isBookmarked)
        assertTrue(out.isPinned)
        assertEquals(StickyColor.CREAM, out.stickyColorEnum)
        assertEquals(com.kazumaproject.markdownnote.model.WritingDirection.VERTICAL, out.writingDirectionEnum)
    }

    @Test
    fun decodeMalformedJsonReturnsEmptyList() {
        assertTrue(NoteBackupCodec.decodeBackupJson("{not valid json", gson).isEmpty())
        assertTrue(NoteBackupCodec.decodeBackupJson("", gson).isEmpty())
    }

    @Test
    fun skipNonStringBodiesInsteadOfImportingLiteralBooleansOrNumbers() {
        val json = """[{"id":"n-1","body":false},{"id":"n-2","body":1},{"id":"n-3","body":"ok"}]"""
        val decoded = NoteBackupCodec.decodeBackupJson(json, gson)
        assertEquals(listOf("ok"), decoded.map { it.body })
    }
}
