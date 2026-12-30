package com.kazumaproject.markdownnote.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.Gson
import com.kazumaproject.markdownnote.database.v2.UnifiedNoteEntity
import com.kazumaproject.markdownnote.model.AppThemeMode
import com.kazumaproject.markdownnote.model.EditorMode
import com.kazumaproject.markdownnote.model.HomeFilter
import com.kazumaproject.markdownnote.model.HomeLayoutMode
import com.kazumaproject.markdownnote.model.NoteStatus
import com.kazumaproject.markdownnote.model.StickyColor
import com.kazumaproject.markdownnote.model.VerticalFontStyle
import com.kazumaproject.markdownnote.model.VerticalPaperStyle
import com.kazumaproject.markdownnote.model.VerticalTextSize
import com.kazumaproject.markdownnote.model.WritingDirection
import com.kazumaproject.markdownnote.other.MarkdownUtils
import com.kazumaproject.markdownnote.other.NoteBackupCodec
import com.kazumaproject.markdownnote.preferences.AppPreferencesRepository
import com.kazumaproject.markdownnote.repositories.NoteRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SnackbarEvent(
    val id: Long = System.currentTimeMillis(),
    val message: String,
    val undoNoteId: String? = null,
    val previousStatus: NoteStatus? = null,
    val wasBookmarked: Boolean = false
)

data class EmojiCount(
    val unicode: Int,
    val count: Int
)

enum class AppScreen {
    HOME,
    EDITOR,
    SETTINGS
}

data class MainUiState(
    val notes: List<UnifiedNoteEntity> = emptyList(),
    val filteredNotes: List<UnifiedNoteEntity> = emptyList(),
    val emojiCounts: List<EmojiCount> = emptyList(),
    val activeCount: Int = 0,
    val draftCount: Int = 0,
    val verticalCount: Int = 0,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val homeLayoutMode: HomeLayoutMode = HomeLayoutMode.LIST,
    val verticalFontStyle: VerticalFontStyle = VerticalFontStyle.MINCHO,
    val verticalPaperStyle: VerticalPaperStyle = VerticalPaperStyle.WASHI,
    val verticalTextSize: VerticalTextSize = VerticalTextSize.MEDIUM,
    val homeFilter: HomeFilter = HomeFilter.All,
    val searchQuery: String = "",
    val currentScreen: AppScreen = AppScreen.HOME,
    val activeNoteId: String? = null,
    val activeNoteDraftBody: String = "",
    val editorMode: EditorMode = EditorMode.EDIT,
    val saveStatusText: String = "Saved",
    val snackbarEvent: SnackbarEvent? = null,
    val isReady: Boolean = false
) {
    val activeNote: UnifiedNoteEntity?
        get() = activeNoteId?.let { id -> notes.firstOrNull { it.id == id } }
}

private data class VerticalPreferencesState(
    val fontStyle: VerticalFontStyle = VerticalFontStyle.MINCHO,
    val paperStyle: VerticalPaperStyle = VerticalPaperStyle.WASHI,
    val textSize: VerticalTextSize = VerticalTextSize.MEDIUM
)

private data class NavAndEditorState(
    val currentScreen: AppScreen = AppScreen.HOME,
    val activeNoteId: String? = null,
    val activeNoteDraftBody: String = "",
    val isDirty: Boolean = false,
    val editorMode: EditorMode = EditorMode.EDIT,
    val saveStatusText: String = "Saved"
)

private data class FilterState(
    val filter: HomeFilter = HomeFilter.All,
    val searchQuery: String = ""
)

object NoteEditorStateReducer {
    fun filterNotes(
        notes: List<UnifiedNoteEntity>,
        filter: HomeFilter,
        query: String
    ): List<UnifiedNoteEntity> {
        val trimmed = query.trim().lowercase()
        return notes.filter { note ->
            val statusMatches = when (filter) {
                HomeFilter.All -> note.noteStatus == NoteStatus.ACTIVE
                HomeFilter.Bookmarked -> note.noteStatus != NoteStatus.TRASH && note.isBookmarked
                HomeFilter.Pinned -> note.noteStatus != NoteStatus.TRASH && note.isPinned
                HomeFilter.Vertical -> note.noteStatus != NoteStatus.TRASH && note.writingDirectionEnum == WritingDirection.VERTICAL
                HomeFilter.Drafts -> note.noteStatus == NoteStatus.DRAFT
                HomeFilter.Trash -> note.noteStatus == NoteStatus.TRASH
                is HomeFilter.EmojiCategory -> note.noteStatus != NoteStatus.TRASH && note.emojiUnicode == filter.unicode
            }
            if (!statusMatches) return@filter false
            if (trimmed.isEmpty()) return@filter true
            val emojiStr = MarkdownUtils.safeEmojiString(note.emojiUnicode)
            note.body.lowercase().contains(trimmed) || emojiStr.contains(trimmed)
        }
    }

    fun countActiveNotes(notes: List<UnifiedNoteEntity>): Int =
        notes.count { it.noteStatus == NoteStatus.ACTIVE }

    fun countDraftNotes(notes: List<UnifiedNoteEntity>): Int =
        notes.count { it.noteStatus == NoteStatus.DRAFT }

    fun countVerticalNotes(notes: List<UnifiedNoteEntity>): Int =
        notes.count { it.noteStatus != NoteStatus.TRASH && it.writingDirectionEnum == WritingDirection.VERTICAL }

    /**
     * When the editor has no unsaved local edits (`isDirty == false`), adopt the latest
     * database body so live edits from Floating Sticky Notes or Widgets appear immediately.
     */
    fun resolveEffectiveDraftBody(
        isDirty: Boolean,
        localDraftBody: String,
        latestDbBody: String?
    ): String = if (!isDirty && latestDbBody != null) latestDbBody else localDraftBody

    /**
     * Toggles the N-th task checkbox on the latest effective body so unsaved typing is preserved
     * and never overwritten by a stale debounce timer.
     */
    fun applyTaskToggle(
        isDirty: Boolean,
        localDraftBody: String,
        latestDbBody: String?,
        occurrenceIndex: Int
    ): String {
        val base = resolveEffectiveDraftBody(isDirty, localDraftBody, latestDbBody)
        return MarkdownUtils.toggleTaskAtOccurrence(base, occurrenceIndex)
    }

    fun applyTaskToggleByLine(
        isDirty: Boolean,
        localDraftBody: String,
        latestDbBody: String?,
        lineIndex: Int
    ): String {
        val base = resolveEffectiveDraftBody(isDirty, localDraftBody, latestDbBody)
        return MarkdownUtils.toggleTaskAtLine(base, lineIndex)
    }
}

@HiltViewModel
class MainViewModel @Inject constructor(
    private val noteRepository: NoteRepository,
    private val preferencesRepository: AppPreferencesRepository,
    private val gson: Gson
) : ViewModel() {

    private val filterState = MutableStateFlow(FilterState())
    private val navEditorState = MutableStateFlow(NavAndEditorState())
    private val snackbarState = MutableStateFlow<SnackbarEvent?>(null)
    private val readyState = MutableStateFlow(false)

    private var saveJob: Job? = null
    private var createdEmptyNoteId: String? = null

    private val verticalPrefsFlow = combine(
        preferencesRepository.verticalFontStyle,
        preferencesRepository.verticalPaperStyle,
        preferencesRepository.verticalTextSize
    ) { font, paper, size ->
        VerticalPreferencesState(font, paper, size)
    }

    val uiState: StateFlow<MainUiState> = combine(
        noteRepository.observeAllNotes(),
        combine(preferencesRepository.themeMode, preferencesRepository.homeLayoutMode, verticalPrefsFlow) { t, l, v ->
            Triple(t, l, v)
        },
        filterState,
        combine(navEditorState, snackbarState, readyState) { nav, snack, ready -> Triple(nav, snack, ready) }
    ) { notes, (theme, layout, vPrefs), filter, (nav, snack, ready) ->
        val filtered = NoteEditorStateReducer.filterNotes(notes, filter.filter, filter.searchQuery)
        val nonTrash = notes.filter { it.noteStatus != NoteStatus.TRASH }
        val emojiCounts = nonTrash
            .groupingBy { it.emojiUnicode }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .map { EmojiCount(it.key, it.value) }
        val activeNote = nav.activeNoteId?.let { id -> notes.firstOrNull { it.id == id } }
        val effectiveDraftBody = NoteEditorStateReducer.resolveEffectiveDraftBody(
            isDirty = nav.isDirty,
            localDraftBody = nav.activeNoteDraftBody,
            latestDbBody = activeNote?.body
        )

        MainUiState(
            notes = notes,
            filteredNotes = filtered,
            emojiCounts = emojiCounts,
            activeCount = NoteEditorStateReducer.countActiveNotes(notes),
            draftCount = NoteEditorStateReducer.countDraftNotes(notes),
            verticalCount = NoteEditorStateReducer.countVerticalNotes(notes),
            themeMode = theme,
            homeLayoutMode = layout,
            verticalFontStyle = vPrefs.fontStyle,
            verticalPaperStyle = vPrefs.paperStyle,
            verticalTextSize = vPrefs.textSize,
            homeFilter = filter.filter,
            searchQuery = filter.searchQuery,
            currentScreen = nav.currentScreen,
            activeNoteId = nav.activeNoteId,
            activeNoteDraftBody = effectiveDraftBody,
            editorMode = nav.editorMode,
            saveStatusText = nav.saveStatusText,
            snackbarEvent = snack,
            isReady = ready
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MainUiState()
    )

    init {
        viewModelScope.launch(Dispatchers.IO) {
            noteRepository.ensureLegacyMigrated()
            readyState.value = true
        }
    }

    fun setFilter(filter: HomeFilter) {
        filterState.value = filterState.value.copy(filter = filter)
    }

    fun setSearchQuery(query: String) {
        filterState.value = filterState.value.copy(searchQuery = query)
    }

    fun toggleHomeLayout() {
        val next = uiState.value.homeLayoutMode.toggle()
        viewModelScope.launch { preferencesRepository.setHomeLayoutMode(next) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
    }

    fun cycleThemeMode() {
        setThemeMode(uiState.value.themeMode.next())
    }

    fun openSettings() {
        flushPendingSave()
        navEditorState.value = navEditorState.value.copy(currentScreen = AppScreen.SETTINGS)
    }

    fun navigateHome() {
        flushPendingSaveAndDiscardEmpty()
        navEditorState.value = navEditorState.value.copy(
            currentScreen = AppScreen.HOME,
            activeNoteId = null,
            isDirty = false
        )
    }

    suspend fun closeIfDeleted(noteId: String) {
        // A just-created note can reach navigation before Room updates the list.
        if (noteRepository.getNoteById(noteId) == null && navEditorState.value.activeNoteId == noteId) {
            navigateHome()
        }
    }

    fun openNote(noteId: String, initialMode: EditorMode = EditorMode.PREVIEW) {
        flushPendingSave()
        viewModelScope.launch {
            val note = noteRepository.getNoteById(noteId) ?: return@launch
            createdEmptyNoteId = null
            navEditorState.value = NavAndEditorState(
                currentScreen = AppScreen.EDITOR,
                activeNoteId = note.id,
                activeNoteDraftBody = note.body,
                isDirty = false,
                editorMode = initialMode,
                saveStatusText = "Saved"
            )
        }
    }

    fun createAndOpenNote(
        isQuickSticky: Boolean = false,
        initialBody: String? = null
    ) {
        flushPendingSave()
        viewModelScope.launch {
            val isVerticalDefault = !isQuickSticky && initialBody == null && filterState.value.filter == HomeFilter.Vertical
            val palette = listOf(
                StickyColor.CREAM,
                StickyColor.MINT,
                StickyColor.SKY,
                StickyColor.LAVENDER,
                StickyColor.CORAL
            )
            val color = if (isQuickSticky) {
                palette[uiState.value.notes.size % palette.size]
            } else {
                StickyColor.NONE
            }
            val emoji = when {
                isQuickSticky -> 0x1F4CC // 📌
                isVerticalDefault -> 0x1F342 // 🍂
                else -> 0x1F4A1 // 💡
            }
            val body = initialBody ?: if (isQuickSticky) "# Quick sticky\n- [ ] " else ""
            val direction = if (isVerticalDefault) WritingDirection.VERTICAL else WritingDirection.HORIZONTAL
            val note = noteRepository.createNote(
                body = body,
                emojiUnicode = emoji,
                stickyColor = color,
                isPinned = isQuickSticky,
                status = NoteStatus.ACTIVE,
                writingDirection = direction
            )
            createdEmptyNoteId = if (initialBody == null && !isQuickSticky) note.id else null
            navEditorState.value = NavAndEditorState(
                currentScreen = AppScreen.EDITOR,
                activeNoteId = note.id,
                activeNoteDraftBody = note.body,
                isDirty = false,
                editorMode = if (isVerticalDefault) EditorMode.SPLIT else EditorMode.EDIT,
                saveStatusText = "Saved"
            )
        }
    }

    fun setEditorMode(mode: EditorMode) {
        navEditorState.value = navEditorState.value.copy(editorMode = mode)
    }

    fun onEditorBodyChanged(newBody: String) {
        val id = navEditorState.value.activeNoteId ?: return
        navEditorState.value = navEditorState.value.copy(
            activeNoteDraftBody = newBody,
            isDirty = true,
            saveStatusText = "Saving…"
        )
        if (newBody.isNotBlank() && createdEmptyNoteId == id) {
            createdEmptyNoteId = null
        }
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(320L)
            saveJob = null
            persistDraft()
        }
    }

    fun flushPendingSave() {
        if (saveJob == null) return
        saveJob?.cancel()
        saveJob = null
        viewModelScope.launch { persistDraft() }
    }

    private suspend fun persistDraft() {
        val current = navEditorState.value
        val id = current.activeNoteId ?: return
        val body = current.activeNoteDraftBody
        val previous = uiState.value.activeNote?.body
        noteRepository.updateBody(id, body)
        // Keep edits authoritative while Room is still emitting the previous snapshot.
        uiState.first {
            it.activeNoteId != id || it.activeNote?.body == body || it.activeNote?.body != previous
        }
        val latest = navEditorState.value
        if (latest.activeNoteId == id && latest.activeNoteDraftBody == body && saveJob == null) {
            navEditorState.value = latest.copy(isDirty = false, saveStatusText = "Saved")
        }
    }

    private fun flushPendingSaveAndDiscardEmpty() {
        val current = navEditorState.value
        val id = current.activeNoteId ?: return
        val draftBody = current.activeNoteDraftBody
        if (createdEmptyNoteId == id && draftBody.isBlank()) {
            saveJob?.cancel()
            saveJob = null
            // A floating editor may have filled this note since it was created.
            viewModelScope.launch { noteRepository.discardEmptyNote(id, draftBody) }
        } else {
            flushPendingSave()
        }
        createdEmptyNoteId = null
    }

    fun updateNoteEmoji(noteId: String, unicode: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            noteRepository.updateEmoji(noteId, unicode)
        }
    }

    fun updateNoteStickyColor(noteId: String, color: StickyColor) {
        viewModelScope.launch(Dispatchers.IO) {
            noteRepository.updateStickyColor(noteId, color)
        }
    }

    fun togglePin(noteId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val note = noteRepository.getNoteById(noteId) ?: return@launch
            noteRepository.updatePinned(noteId, !note.isPinned)
        }
    }

    fun toggleBookmark(noteId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val note = noteRepository.getNoteById(noteId) ?: return@launch
            noteRepository.updateBookmarked(noteId, !note.isBookmarked)
        }
    }

    fun toggleWritingDirection(noteId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            noteRepository.toggleWritingDirection(noteId)
        }
    }

    fun setVerticalFontStyle(style: VerticalFontStyle) {
        viewModelScope.launch { preferencesRepository.setVerticalFontStyle(style) }
    }

    fun setVerticalPaperStyle(style: VerticalPaperStyle) {
        viewModelScope.launch { preferencesRepository.setVerticalPaperStyle(style) }
    }

    fun setVerticalTextSize(size: VerticalTextSize) {
        viewModelScope.launch { preferencesRepository.setVerticalTextSize(size) }
    }

    fun toggleTaskByLine(noteId: String, lineIndex: Int) {
        val current = navEditorState.value
        if (current.activeNoteId == noteId) {
            val latestDbBody = uiState.value.notes.firstOrNull { it.id == noteId }?.body
            val base = NoteEditorStateReducer.resolveEffectiveDraftBody(
                isDirty = current.isDirty,
                localDraftBody = current.activeNoteDraftBody,
                latestDbBody = latestDbBody
            )
            val updated = MarkdownUtils.toggleTaskAtLine(base, lineIndex)
            if (updated == base) return
            onEditorBodyChanged(updated)
            flushPendingSave()
        } else {
            viewModelScope.launch(Dispatchers.IO) {
                noteRepository.toggleTaskAtLine(noteId, lineIndex)
            }
        }
    }

    fun toggleTaskByOccurrence(noteId: String, occurrenceIndex: Int) {
        val current = navEditorState.value
        if (current.activeNoteId == noteId) {
            val latestDbBody = uiState.value.notes.firstOrNull { it.id == noteId }?.body
            val base = NoteEditorStateReducer.resolveEffectiveDraftBody(
                isDirty = current.isDirty,
                localDraftBody = current.activeNoteDraftBody,
                latestDbBody = latestDbBody
            )
            val updated = MarkdownUtils.toggleTaskAtOccurrence(base, occurrenceIndex)
            if (updated == base) return
            onEditorBodyChanged(updated)
            flushPendingSave()
        } else {
            viewModelScope.launch(Dispatchers.IO) {
                noteRepository.toggleTaskAtOccurrence(noteId, occurrenceIndex)
            }
        }
    }

    fun moveToTrash(noteId: String, fromEditor: Boolean = false) {
        if (fromEditor) flushPendingSave()
        viewModelScope.launch {
            val note = noteRepository.getNoteById(noteId) ?: return@launch
            val prevStatus = note.noteStatus
            noteRepository.updateStatus(noteId, NoteStatus.TRASH)
            noteRepository.updateBookmarked(noteId, false)
            if (fromEditor && navEditorState.value.activeNoteId == noteId) {
                createdEmptyNoteId = null
                navEditorState.value = navEditorState.value.copy(
                    currentScreen = AppScreen.HOME,
                    activeNoteId = null,
                    isDirty = false
                )
            }
            val title = MarkdownUtils.extractTitle(note.body, "Note")
            snackbarState.value = SnackbarEvent(
                message = "\"$title\" moved to Trash",
                undoNoteId = noteId,
                previousStatus = prevStatus,
                wasBookmarked = note.isBookmarked
            )
        }
    }

    fun restoreNote(noteId: String, status: NoteStatus = NoteStatus.ACTIVE, wasBookmarked: Boolean = false) {
        viewModelScope.launch(Dispatchers.IO) {
            if (wasBookmarked) noteRepository.updateBookmarked(noteId, true)
            noteRepository.updateStatus(noteId, status)
            snackbarState.value = SnackbarEvent(message = "Note restored")
        }
    }

    fun deletePermanently(noteId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            noteRepository.deleteNotePermanently(noteId)
            snackbarState.value = SnackbarEvent(message = "Note permanently deleted")
        }
    }

    fun undoSnackbar() {
        val event = snackbarState.value ?: return
        snackbarState.value = null
        val id = event.undoNoteId ?: return
        val prev = event.previousStatus ?: NoteStatus.ACTIVE
        restoreNote(id, prev, event.wasBookmarked)
    }

    fun dismissSnackbar() {
        snackbarState.value = null
    }

    fun importTextContent(content: String) {
        if (content.isBlank()) {
            snackbarState.value = SnackbarEvent(message = "Selected file is empty")
            return
        }
        createAndOpenNote(isQuickSticky = false, initialBody = content)
    }

    fun importBackupJson(rawJson: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val decoded = NoteBackupCodec.decodeBackupJson(rawJson, gson)
            if (decoded.isEmpty()) {
                snackbarState.value = SnackbarEvent(message = "No valid notes found in JSON")
                return@launch
            }
            noteRepository.upsertNotes(decoded)
            snackbarState.value = SnackbarEvent(message = "Imported ${decoded.size} notes")
        }
    }

    suspend fun buildBackupJson(): String {
        val active = noteRepository.getAllNotesOnce().filter { it.noteStatus != NoteStatus.TRASH }
        return NoteBackupCodec.encodeBackupJson(active, gson)
    }

    fun showMessage(message: String) {
        snackbarState.value = SnackbarEvent(message = message)
    }

    override fun onCleared() {
        saveJob?.cancel()
        super.onCleared()
    }
}
