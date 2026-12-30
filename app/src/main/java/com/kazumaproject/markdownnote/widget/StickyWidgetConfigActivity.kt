package com.kazumaproject.markdownnote.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kazumaproject.markdownnote.database.v2.UnifiedNoteEntity
import com.kazumaproject.markdownnote.model.NoteStatus
import com.kazumaproject.markdownnote.model.StickyColor
import com.kazumaproject.markdownnote.other.MarkdownUtils
import com.kazumaproject.markdownnote.preferences.AppPreferencesRepository
import com.kazumaproject.markdownnote.repositories.NoteRepository
import com.kazumaproject.markdownnote.ui.theme.LocalStickyPalette
import com.kazumaproject.markdownnote.ui.theme.MarkdownNoteTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class StickyWidgetConfigActivity : ComponentActivity() {

    @Inject
    lateinit var noteRepository: NoteRepository

    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setResult(RESULT_CANCELED)
        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        setContent {
            MarkdownNoteTheme {
                val scope = rememberCoroutineScope()
                var notes by remember { mutableStateOf<List<UnifiedNoteEntity>>(emptyList()) }

                LaunchedEffect(Unit) {
                    noteRepository.ensureLegacyMigrated()
                    notes = noteRepository.getAllNotesOnce().filter { it.noteStatus != NoteStatus.TRASH }
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(16.dp)
                    ) {
                        Text(
                            text = "Choose a Sticky Note",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "This note will stay pinned on your home screen.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = {
                                scope.launch {
                                    val created = noteRepository.createNote(
                                        body = "# Sticky Note\n- [ ] Task 1\n- [ ] Task 2",
                                        emojiUnicode = 0x1F4CC,
                                        stickyColor = StickyColor.CREAM,
                                        isPinned = true
                                    )
                                    finishWithNote(created.id)
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("+ Create New Sticky Note")
                        }
                        Spacer(Modifier.height(12.dp))
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(notes, key = { it.id }) { note ->
                                val tokens = LocalStickyPalette.current.get(note.stickyColorEnum)
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            scope.launch { finishWithNote(note.id) }
                                        },
                                    shape = RoundedCornerShape(16.dp),
                                    color = tokens.container,
                                    border = BorderStroke(1.dp, tokens.border)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = MarkdownUtils.safeEmojiString(note.emojiUnicode),
                                            fontSize = 22.sp
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = MarkdownUtils.extractTitle(note.body, "Untitled"),
                                                style = MaterialTheme.typography.titleSmall,
                                                color = tokens.content,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            val excerpt = MarkdownUtils.extractExcerpt(note.body, 60)
                                            if (excerpt.isNotEmpty()) {
                                                Text(
                                                    text = excerpt,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = tokens.subContent,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private suspend fun finishWithNote(noteId: String) {
        AppPreferencesRepository.saveWidgetNoteId(applicationContext, appWidgetId, noteId)
        WidgetUpdater.refreshNow(applicationContext)
        val resultValue = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        setResult(RESULT_OK, resultValue)
        finish()
    }
}
