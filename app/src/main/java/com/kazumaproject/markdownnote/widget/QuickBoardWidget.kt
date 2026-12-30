package com.kazumaproject.markdownnote.widget

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.kazumaproject.markdownnote.MainActivity
import com.kazumaproject.markdownnote.model.AppThemeMode
import com.kazumaproject.markdownnote.model.NoteStatus
import com.kazumaproject.markdownnote.other.MarkdownUtils
import com.kazumaproject.markdownnote.ui.theme.stickyPaletteFor
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class QuickBoardWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val dao = EntryPointAccessors.fromApplication(
            context.applicationContext,
            WidgetDatabaseEntryPoint::class.java
        ).markdownNoteDatabase().unifiedNoteDao()

        // The DAO orders pinned notes first, then most recently updated.
        val boardNotes = dao.observeAllNotes().map { notes ->
            notes.asSequence().filter { it.noteStatus == NoteStatus.ACTIVE }.take(2).toList()
        }
        val initialNotes = boardNotes.first()

        val isDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val palette = stickyPaletteFor(AppThemeMode.SYSTEM, isDark)
        val surfaceTokens = palette.get(com.kazumaproject.markdownnote.model.StickyColor.NONE)
        val surfaceBg = ColorProvider(surfaceTokens.container)
        val surfaceFg = ColorProvider(surfaceTokens.content)
        val surfaceSub = ColorProvider(surfaceTokens.subContent)
        val accent = ColorProvider(surfaceTokens.accent)

        val newNoteIntent = Intent(context, MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_CREATE_NEW_NOTE, true)
        }
        val quickStickyIntent = Intent(context, MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_CREATE_QUICK_STICKY, true)
        }

        provideContent {
            val previewNotes = boardNotes.collectAsState(initialNotes).value
            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .cornerRadius(24.dp)
                    .background(surfaceBg)
                    .padding(12.dp)
            ) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "📌 Sticky Board",
                        style = TextStyle(color = surfaceFg, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                        modifier = GlanceModifier.defaultWeight()
                    )
                    Text(
                        text = "MarkdownNote",
                        style = TextStyle(color = surfaceSub, fontSize = 11.sp)
                    )
                }

                Spacer(GlanceModifier.height(8.dp))

                Row(
                    modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (previewNotes.isEmpty()) {
                        Text(
                            text = "No notes yet. Create your first Markdown note or sticky.",
                            style = TextStyle(color = surfaceSub, fontSize = 12.sp)
                        )
                    } else {
                        previewNotes.forEachIndexed { idx, note ->
                            val t = palette.get(note.stickyColorEnum)
                            val openIntent = Intent(context, MainActivity::class.java).apply {
                                putExtra(MainActivity.EXTRA_OPEN_NOTE_ID, note.id)
                            }
                            Column(
                                modifier = GlanceModifier
                                    .defaultWeight()
                                    .cornerRadius(16.dp)
                                    .background(ColorProvider(t.container))
                                    .clickable(actionStartActivity(openIntent))
                                    .padding(10.dp)
                            ) {
                                Text(
                                    text = "${MarkdownUtils.safeEmojiString(note.emojiUnicode)} ${MarkdownUtils.extractTitle(note.body, "Note")}",
                                    style = TextStyle(
                                        color = ColorProvider(t.content),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    maxLines = 1
                                )
                                Spacer(GlanceModifier.height(3.dp))
                                Text(
                                    text = MarkdownUtils.extractExcerpt(note.body, 48).ifBlank { "Tap to open" },
                                    style = TextStyle(color = ColorProvider(t.subContent), fontSize = 11.sp),
                                    maxLines = 2
                                )
                            }
                            if (idx == 0 && previewNotes.size > 1) {
                                Spacer(GlanceModifier.width(8.dp))
                            }
                        }
                    }
                }

                Spacer(GlanceModifier.height(8.dp))

                Row(modifier = GlanceModifier.fillMaxWidth()) {
                    Column(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .cornerRadius(12.dp)
                            .background(accent)
                            .clickable(actionStartActivity(newNoteIntent))
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "+ Markdown Note",
                            style = TextStyle(
                                color = ColorProvider(androidx.compose.ui.graphics.Color.White),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                    Spacer(GlanceModifier.width(8.dp))
                    Column(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .cornerRadius(12.dp)
                            .background(ColorProvider(palette.get(com.kazumaproject.markdownnote.model.StickyColor.CREAM).container))
                            .clickable(actionStartActivity(quickStickyIntent))
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "📌 Quick Sticky",
                            style = TextStyle(
                                color = ColorProvider(palette.get(com.kazumaproject.markdownnote.model.StickyColor.CREAM).content),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
            }
        }
    }
}

class QuickBoardWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = QuickBoardWidget()
}
