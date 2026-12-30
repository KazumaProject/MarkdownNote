package com.kazumaproject.markdownnote.widget

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextDecoration
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.kazumaproject.markdownnote.MainActivity
import com.kazumaproject.markdownnote.model.NoteStatus
import com.kazumaproject.markdownnote.model.StickyColor
import com.kazumaproject.markdownnote.other.MarkdownUtils
import com.kazumaproject.markdownnote.preferences.AppPreferencesRepository
import com.kazumaproject.markdownnote.ui.theme.stickyPaletteFor
import com.kazumaproject.markdownnote.model.AppThemeMode
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SingleStickyWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = runCatching {
            GlanceAppWidgetManager(context).getAppWidgetId(id)
        }.getOrDefault(-1)

        val dao = EntryPointAccessors.fromApplication(
            context.applicationContext,
            WidgetDatabaseEntryPoint::class.java
        ).markdownNoteDatabase().unifiedNoteDao()

        val assignedId = if (appWidgetId >= 0) {
            AppPreferencesRepository.readWidgetNoteId(context, appWidgetId)
        } else null

        val note = assignedId?.let { dao.getNoteById(it) }
            ?.takeIf { it.noteStatus != NoteStatus.TRASH }
            ?: dao.getAllNotesOnce().firstOrNull { it.noteStatus == NoteStatus.ACTIVE }

        val isDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val palette = stickyPaletteFor(AppThemeMode.SYSTEM, isDark)
        val stickyColor = note?.stickyColorEnum?.let {
            if (it == StickyColor.NONE) StickyColor.CREAM else it
        } ?: StickyColor.CREAM
        val tokens = palette.get(stickyColor)

        val bg = ColorProvider(tokens.container)
        val fg = ColorProvider(tokens.content)
        val sub = ColorProvider(tokens.subContent)
        val accent = ColorProvider(tokens.accent)

        provideContent {
            if (note == null) {
                val openIntent = Intent(context, MainActivity::class.java).apply {
                    putExtra(MainActivity.EXTRA_CREATE_QUICK_STICKY, true)
                }
                Column(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .cornerRadius(22.dp)
                        .background(bg)
                        .clickable(actionStartActivity(openIntent))
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(text = "📌", style = TextStyle(fontSize = 26.sp))
                    Spacer(GlanceModifier.height(6.dp))
                    Text(
                        text = "Tap to create sticky",
                        style = TextStyle(color = fg, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    )
                }
            } else {
                val title = MarkdownUtils.extractTitle(note.body, "Sticky Note")
                val emoji = MarkdownUtils.safeEmojiString(note.emojiUnicode)
                val blocks = MarkdownUtils.parseStickyPreviewBlocks(note.body, skipFirstLine = true, maxBlocks = 5)
                val stats = MarkdownUtils.countTasks(note.body)
                val editIntent = Intent(context, MainActivity::class.java).apply {
                    putExtra(MainActivity.EXTRA_OPEN_NOTE_ID, note.id)
                }

                Column(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .cornerRadius(22.dp)
                        .background(bg)
                        .padding(12.dp)
                ) {
                    // Header
                    Row(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .clickable(actionStartActivity(editIntent)),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = emoji, style = TextStyle(fontSize = 16.sp))
                        Spacer(GlanceModifier.width(5.dp))
                        Text(
                            text = title,
                            style = TextStyle(color = fg, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            modifier = GlanceModifier.defaultWeight()
                        )
                        Box(
                            modifier = GlanceModifier
                                .size(16.dp)
                                .cornerRadius(8.dp)
                                .background(accent)
                                .clickable(
                                    actionRunCallback<CycleWidgetColorAction>(
                                        actionParametersOf(WidgetActionKeys.NoteId to note.id)
                                    )
                                )
                        ) {}
                    }

                    Spacer(GlanceModifier.height(6.dp))

                    // Body blocks
                    Column(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .defaultWeight()
                    ) {
                        if (blocks.isEmpty()) {
                            Text(
                                text = "Tap to edit…",
                                style = TextStyle(color = sub, fontSize = 12.sp),
                                modifier = GlanceModifier.clickable(actionStartActivity(editIntent))
                            )
                        } else {
                            blocks.forEach { block ->
                                when (block) {
                                    is MarkdownUtils.StickyPreviewBlock.TaskItem -> {
                                        Row(
                                            modifier = GlanceModifier
                                                .fillMaxWidth()
                                                .clickable(
                                                    actionRunCallback<ToggleWidgetTaskAction>(
                                                        actionParametersOf(
                                                            WidgetActionKeys.NoteId to note.id,
                                                            WidgetActionKeys.LineIndex to block.lineIndex
                                                        )
                                                    )
                                                )
                                                .padding(vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = if (block.checked) "☑" else "☐",
                                                style = TextStyle(
                                                    color = if (block.checked) accent else fg,
                                                    fontSize = 13.sp
                                                )
                                            )
                                            Spacer(GlanceModifier.width(5.dp))
                                            Text(
                                                text = block.text,
                                                style = TextStyle(
                                                    color = if (block.checked) sub else fg,
                                                    fontSize = 12.sp,
                                                    textDecoration = if (block.checked) {
                                                        TextDecoration.LineThrough
                                                    } else {
                                                        TextDecoration.None
                                                    }
                                                ),
                                                maxLines = 1
                                            )
                                        }
                                    }
                                    is MarkdownUtils.StickyPreviewBlock.Heading -> {
                                        Text(
                                            text = block.text,
                                            style = TextStyle(
                                                color = fg,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            maxLines = 1,
                                            modifier = GlanceModifier
                                                .padding(vertical = 1.dp)
                                                .clickable(actionStartActivity(editIntent))
                                        )
                                    }
                                    is MarkdownUtils.StickyPreviewBlock.Paragraph -> {
                                        Text(
                                            text = block.text,
                                            style = TextStyle(color = sub, fontSize = 12.sp),
                                            maxLines = 2,
                                            modifier = GlanceModifier
                                                .padding(vertical = 1.dp)
                                                .clickable(actionStartActivity(editIntent))
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Footer
                    Row(
                        modifier = GlanceModifier.fillMaxWidth().padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (stats.total > 0) "✓ ${stats.done}/${stats.total}" else "Sticky",
                            style = TextStyle(color = sub, fontSize = 11.sp, fontWeight = FontWeight.Medium),
                            modifier = GlanceModifier.defaultWeight()
                        )
                        Text(
                            text = "⧉",
                            style = TextStyle(color = fg, fontSize = 14.sp, fontWeight = FontWeight.Bold),
                            modifier = GlanceModifier
                                .clickable(
                                    actionRunCallback<LaunchFloatingFromWidgetAction>(
                                        actionParametersOf(WidgetActionKeys.NoteId to note.id)
                                    )
                                )
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                        Text(
                            text = "✎",
                            style = TextStyle(color = fg, fontSize = 14.sp),
                            modifier = GlanceModifier
                                .clickable(actionStartActivity(editIntent))
                                .padding(start = 4.dp, top = 2.dp, bottom = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

class SingleStickyWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SingleStickyWidget()

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val ids = appWidgetIds.copyOf()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ids.forEach { appWidgetId ->
                    runCatching { AppPreferencesRepository.deleteWidgetNoteId(appContext, appWidgetId) }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
