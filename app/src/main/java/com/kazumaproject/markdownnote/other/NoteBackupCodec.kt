package com.kazumaproject.markdownnote.other

import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.kazumaproject.markdownnote.database.v2.UnifiedNoteEntity
import com.kazumaproject.markdownnote.model.NoteStatus
import com.kazumaproject.markdownnote.model.StickyColor
import com.kazumaproject.markdownnote.model.WritingDirection
import java.util.UUID

object NoteBackupCodec {

    private const val DEFAULT_EMOJI_UNICODE = 0x1F4A1 // 💡

    fun encodeBackupJson(notes: List<UnifiedNoteEntity>, gson: Gson): String {
        val array = JsonArray()
        for (note in notes) {
            val obj = JsonObject().apply {
                addProperty("id", note.id)
                addProperty("body", note.body)
                addProperty("emojiUnicode", note.emojiUnicode)
                addProperty("createdAt", note.createdAt)
                addProperty("updatedAt", note.updatedAt)
                addProperty("status", note.status)
                addProperty("isBookmarked", note.isBookmarked)
                addProperty("isPinned", note.isPinned)
                addProperty("stickyColor", note.stickyColor)
                addProperty("writingDirection", note.writingDirection)
            }
            array.add(obj)
        }
        return gson.toJson(array)
    }

    /**
     * Parses both legacy v1 JSON arrays and v2 JSON arrays / object wrappers safely.
     */
    fun decodeBackupJson(rawJson: String, gson: Gson): List<UnifiedNoteEntity> {
        if (rawJson.isBlank()) return emptyList()
        val root = runCatching { JsonParser.parseString(rawJson) }.getOrNull() ?: return emptyList()

        val array: JsonArray = when {
            root.isJsonArray -> root.asJsonArray
            root.isJsonObject && root.asJsonObject.get("notes")?.isJsonArray == true ->
                root.asJsonObject.getAsJsonArray("notes")
            else -> return emptyList()
        }

        val result = ArrayList<UnifiedNoteEntity>(array.size())
        val fallbackNow = System.currentTimeMillis()
        for (element in array) {
            if (!element.isJsonObject) continue
            val obj = element.asJsonObject
            val body = obj.get("body")?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }
                ?.asString ?: continue
            val id = obj.safeString("id")?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
            val emojiUnicode = obj.safeInt("emojiUnicode") ?: DEFAULT_EMOJI_UNICODE
            val createdAt = obj.safeLong("createdAt") ?: fallbackNow
            val updatedAt = obj.safeLong("updatedAt") ?: createdAt
            val status = NoteStatus.fromId(obj.safeString("status")).id
            val isBookmarked = obj.safeBoolean("isBookmarked") ?: false
            val isPinned = obj.safeBoolean("isPinned") ?: false
            val stickyColor = StickyColor.fromId(obj.safeString("stickyColor")).id
            val writingDirection = WritingDirection.fromId(obj.safeString("writingDirection")).id

            result.add(
                UnifiedNoteEntity(
                    id = id,
                    body = body,
                    emojiUnicode = emojiUnicode,
                    status = status,
                    isBookmarked = isBookmarked,
                    isPinned = isPinned,
                    stickyColor = stickyColor,
                    writingDirection = writingDirection,
                    createdAt = createdAt,
                    updatedAt = updatedAt
                )
            )
        }
        return result
    }

    private fun JsonObject.safeElement(key: String): JsonElement? {
        val el = get(key) ?: return null
        return if (el.isJsonNull) null else el
    }

    private fun JsonObject.safeString(key: String): String? =
        runCatching { safeElement(key)?.takeIf { it.isJsonPrimitive }?.asString }.getOrNull()

    private fun JsonObject.safeInt(key: String): Int? =
        runCatching { safeElement(key)?.takeIf { it.isJsonPrimitive }?.asInt }.getOrNull()

    private fun JsonObject.safeLong(key: String): Long? =
        runCatching { safeElement(key)?.takeIf { it.isJsonPrimitive }?.asLong }.getOrNull()

    private fun JsonObject.safeBoolean(key: String): Boolean? =
        runCatching { safeElement(key)?.takeIf { it.isJsonPrimitive }?.asBoolean }.getOrNull()
}
