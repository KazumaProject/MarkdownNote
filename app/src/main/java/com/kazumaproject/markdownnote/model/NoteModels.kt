package com.kazumaproject.markdownnote.model

enum class NoteStatus(val id: String) {
    ACTIVE("active"),
    DRAFT("draft"),
    TRASH("trash");

    companion object {
        fun fromId(id: String?): NoteStatus =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: ACTIVE
    }
}

enum class StickyColor(val id: String, val labelEn: String, val labelJa: String) {
    NONE("none", "Default", "標準"),
    CREAM("cream", "Cream", "クリーム"),
    MINT("mint", "Mint", "ミント"),
    SKY("sky", "Sky", "スカイ"),
    LAVENDER("lavender", "Lavender", "ラベンダー"),
    CORAL("coral", "Coral", "コーラル"),
    GRAPHITE("graphite", "Graphite", "グラファイト");

    fun nextStickyTint(): StickyColor {
        val tints = listOf(CREAM, MINT, SKY, LAVENDER, CORAL, GRAPHITE)
        val idx = tints.indexOf(this)
        return tints[(idx + 1) % tints.size]
    }

    companion object {
        fun fromId(id: String?): StickyColor =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: NONE
    }
}

enum class AppThemeMode(val id: String, val labelEn: String, val labelJa: String) {
    SYSTEM("system", "System", "システム連動"),
    LIGHT_SKY("light_sky", "Light Sky", "Light Sky"),
    DARK_SLATE("dark_slate", "Dark Slate", "Dark Slate"),
    DARK_AMBER("dark_amber", "Dark Amber", "Dark Amber");

    fun next(): AppThemeMode {
        val order = entries
        return order[(order.indexOf(this) + 1) % order.size]
    }

    companion object {
        fun fromId(id: String?): AppThemeMode =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: SYSTEM
    }
}

enum class HomeLayoutMode(val id: String) {
    LIST("list"),
    GRID("grid");

    fun toggle(): HomeLayoutMode = if (this == LIST) GRID else LIST

    companion object {
        fun fromId(id: String?): HomeLayoutMode =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: LIST
    }
}

enum class WritingDirection(val id: String) {
    HORIZONTAL("horizontal"),
    VERTICAL("vertical");

    fun toggle(): WritingDirection = if (this == HORIZONTAL) VERTICAL else HORIZONTAL

    companion object {
        fun fromId(id: String?): WritingDirection =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: HORIZONTAL
    }
}

enum class VerticalFontStyle(val id: String, val labelEn: String, val labelJa: String) {
    MINCHO("mincho", "Mincho", "明朝"),
    GOTHIC("gothic", "Gothic", "ゴシック");

    companion object {
        fun fromId(id: String?): VerticalFontStyle =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: MINCHO
    }
}

enum class VerticalPaperStyle(val id: String, val labelEn: String, val labelJa: String) {
    THEME("theme", "Theme", "標準"),
    WASHI("washi", "Washi", "和紙"),
    GENKO("genko", "Genko", "原稿");

    companion object {
        fun fromId(id: String?): VerticalPaperStyle =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: WASHI
    }
}

enum class VerticalTextSize(val id: String, val px: Int, val labelEn: String, val labelJa: String) {
    SMALL("sm", 15, "S", "小"),
    MEDIUM("md", 18, "M", "中"),
    LARGE("lg", 22, "L", "大");

    companion object {
        fun fromId(id: String?): VerticalTextSize =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: MEDIUM
    }
}

sealed interface HomeFilter {
    data object All : HomeFilter
    data object Bookmarked : HomeFilter
    data object Pinned : HomeFilter
    data object Vertical : HomeFilter
    data object Drafts : HomeFilter
    data object Trash : HomeFilter
    data class EmojiCategory(val unicode: Int) : HomeFilter
}

enum class EditorMode {
    EDIT,
    PREVIEW,
    SPLIT
}

data class FloatingWindowConfig(
    val noteId: String,
    val x: Int = 28,
    val y: Int = 180,
    val widthDp: Int = 248,
    val heightDp: Int = 236,
    val opacity: Float = 1.0f,
    val minimized: Boolean = false,
    val editMode: Boolean = false
) {
    fun nextOpacity(): Float = when {
        opacity >= 0.99f -> 0.85f
        opacity >= 0.80f -> 0.65f
        else -> 1.0f
    }
}
