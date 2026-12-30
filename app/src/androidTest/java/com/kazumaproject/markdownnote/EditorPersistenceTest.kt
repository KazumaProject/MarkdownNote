package com.kazumaproject.markdownnote

import android.content.Intent
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kazumaproject.markdownnote.model.NoteStatus
import com.kazumaproject.markdownnote.ui.AppScreen
import com.kazumaproject.markdownnote.ui.MainUiState
import com.kazumaproject.markdownnote.ui.MainViewModel
import com.kazumaproject.markdownnote.widget.WidgetDatabaseEntryPoint
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class EditorPersistenceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val dao = EntryPointAccessors.fromApplication(
        context.applicationContext, WidgetDatabaseEntryPoint::class.java
    ).markdownNoteDatabase().unifiedNoteDao()

    private suspend fun MainViewModel.awaitState(predicate: (MainUiState) -> Boolean) =
        withTimeout(10_000) { uiState.first(predicate) }

    private fun ActivityScenario<MainActivity>.editor(): MainViewModel {
        lateinit var model: MainViewModel
        onActivity { model = ViewModelProvider(it)[MainViewModel::class.java] }
        return model
    }

    @Test
    fun recreatingAfterShareDoesNotInsertAnotherCopy() = runBlocking {
        val body = "Share ${UUID.randomUUID()}"
        val intent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_SEND
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            ActivityScenario.launch<MainActivity>(intent).use { scenario ->
                val model = scenario.editor()
                val id = model.awaitState { it.activeNote?.body == body }.activeNoteId
                scenario.recreate()
                assertEquals(listOf(id), dao.getAllNotesOnce().filter { it.body == body }.map { it.id })
            }
        } finally {
            dao.getAllNotesOnce().filter { it.body == body }.forEach { dao.deleteNoteById(it.id) }
        }
    }

    @Test
    fun closingNewEditorDiscardsOnlyAnEmptyDatabaseRow() = runBlocking {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val model = scenario.editor()
            model.awaitState { it.isReady }
            scenario.onActivity { model.createAndOpenNote() }
            val id = model.awaitState { it.activeNote != null }.activeNoteId!!
            try {
                dao.updateBody(id, "Floating edit", System.currentTimeMillis())
                model.awaitState { it.activeNoteDraftBody == "Floating edit" }
                scenario.onActivity { model.navigateHome() }
                model.awaitState { it.currentScreen == AppScreen.HOME }
                scenario.onActivity { model.createAndOpenNote() }
                val blankId = model.awaitState { it.activeNote != null }.activeNoteId!!
                try {
                    scenario.onActivity { model.navigateHome() }
                    model.awaitState { state -> state.notes.none { it.id == blankId } }
                    assertEquals("Floating edit", dao.getNoteById(id)?.body)
                } finally {
                    dao.deleteNoteById(blankId)
                }
            } finally {
                dao.deleteNoteById(id)
            }
        }
    }

    @Test
    fun undoRestoresPendingTextAndBookmarkAndRapidTogglesKeepBothEdits() = runBlocking {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val model = scenario.editor()
            model.awaitState { it.isReady }
            scenario.onActivity { model.createAndOpenNote(initialBody = "Initial") }
            val id = model.awaitState { it.activeNote != null }.activeNoteId!!
            try {
                dao.updateBookmarked(id, true)
                scenario.onActivity {
                    model.onEditorBodyChanged("Pending")
                    model.moveToTrash(id, fromEditor = true)
                }
                model.awaitState { it.snackbarEvent?.undoNoteId == id }
                scenario.onActivity { model.undoSnackbar() }
                val restored = withTimeout(10_000) {
                    dao.observeNoteById(id).first { it?.noteStatus == NoteStatus.ACTIVE }!!
                }
                assertEquals("Pending", restored.body)
                assertTrue(restored.isBookmarked)

                scenario.onActivity { model.openNote(id) }
                model.awaitState { it.activeNoteId == id }
                scenario.onActivity {
                    model.onEditorBodyChanged("- [ ] First\n- [ ] Second")
                    model.toggleTaskByOccurrence(id, 0)
                    model.toggleTaskByOccurrence(id, 1)
                }
                val expected = "- [x] First\n- [x] Second"
                model.awaitState { it.activeNote?.body == expected && it.saveStatusText == "Saved" }
                assertEquals(expected, dao.getNoteById(id)?.body)
            } finally {
                dao.deleteNoteById(id)
            }
        }
    }
}
