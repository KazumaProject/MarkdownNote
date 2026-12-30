package com.kazumaproject.markdownnote.di

import android.content.Context
import android.text.Spanned
import android.widget.TextView
import androidx.room.Room
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.kazumaproject.markdownnote.database.v2.MarkdownNoteDatabase
import com.kazumaproject.markdownnote.database.v2.UnifiedNoteDao
import com.kazumaproject.markdownnote.other.GrammarLocatorDef
import com.kazumaproject.markdownnote.other.TaskListToggleSpan
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.noties.markwon.AbstractMarkwonPlugin
import io.noties.markwon.Markwon
import io.noties.markwon.MarkwonPlugin
import io.noties.markwon.MarkwonSpansFactory
import io.noties.markwon.ext.latex.JLatexMathPlugin
import io.noties.markwon.ext.strikethrough.StrikethroughPlugin
import io.noties.markwon.ext.tables.TablePlugin
import io.noties.markwon.ext.tasklist.TaskListItem
import io.noties.markwon.ext.tasklist.TaskListPlugin
import io.noties.markwon.ext.tasklist.TaskListSpan
import io.noties.markwon.html.HtmlPlugin
import io.noties.markwon.image.ImagesPlugin
import io.noties.markwon.image.file.FileSchemeHandler
import io.noties.markwon.image.gif.GifMediaDecoder
import io.noties.markwon.image.svg.SvgPictureMediaDecoder
import io.noties.markwon.inlineparser.MarkwonInlineParserPlugin
import io.noties.markwon.linkify.LinkifyPlugin
import io.noties.markwon.syntax.Prism4jTheme
import io.noties.markwon.syntax.Prism4jThemeDarkula
import io.noties.markwon.syntax.Prism4jThemeDefault
import io.noties.markwon.syntax.SyntaxHighlightPlugin
import io.noties.prism4j.Prism4j
import org.commonmark.ext.gfm.tables.internal.TableBlockParser
import org.commonmark.parser.Parser
import org.commonmark.parser.block.BlockStart
import javax.inject.Singleton

data class MarkwonProvider(
    val light: Markwon,
    val dark: Markwon
) {
    fun forTheme(isDark: Boolean): Markwon = if (isDark) dark else light
}

// CommonMark 0.13 copies the entire growing paragraph for every possible
// header. Only a single-line header followed by a pipe separator can match.
// Keep Markwon’s table rendering and let the original factory validate the syntax.
private class NoteTablePlugin(context: Context) : MarkwonPlugin by TablePlugin.create(context) {
    override fun configureParser(builder: Parser.Builder) {
        val tables = TableBlockParser.Factory()
        builder.customBlockParserFactory { state, matched ->
            val header = matched.paragraphContent
            if (header == null || state.line.indexOf('|', state.index) < 0 || header.lastIndexOf('\n') >= 0) {
                BlockStart.none()
            } else {
                tables.tryStart(state, matched)
            }
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
object AppModules {

    @Provides
    @Singleton
    fun provideGson(): Gson = GsonBuilder().disableHtmlEscaping().create()

    @Provides
    @Singleton
    fun provideMarkwonProvider(@ApplicationContext context: Context): MarkwonProvider =
        MarkwonProvider(
            light = buildMarkwon(context, Prism4jThemeDefault.create(0)),
            dark = buildMarkwon(context, Prism4jThemeDarkula.create(0))
        )

    private fun buildMarkwon(context: Context, syntaxTheme: Prism4jTheme): Markwon =
        Markwon.builder(context)
            .usePlugin(NoteTablePlugin(context))
            .usePlugin(HtmlPlugin.create())
            .usePlugin(TaskListPlugin.create(context))
            .usePlugin(LinkifyPlugin.create())
            .usePlugin(ImagesPlugin.create {
                it.addSchemeHandler(FileSchemeHandler.create())
                it.addMediaDecoder(GifMediaDecoder.create(true))
                it.addMediaDecoder(SvgPictureMediaDecoder.create())
            })
            .usePlugin(
                SyntaxHighlightPlugin.create(
                    Prism4j(GrammarLocatorDef()),
                    syntaxTheme
                )
            )
            .usePlugin(MarkwonInlineParserPlugin.create())
            .usePlugin(JLatexMathPlugin.create(42f) { builder ->
                builder.apply {
                    inlinesEnabled(true)
                    blocksEnabled(true)
                    blocksLegacy(true)
                }
            })
            .usePlugin(StrikethroughPlugin.create())
            .usePlugin(object : AbstractMarkwonPlugin() {
                override fun beforeSetText(textView: TextView, markdown: Spanned) {
                    TaskListToggleSpan.bind(markdown)
                }

                override fun configureSpansFactory(builder: MarkwonSpansFactory.Builder) {
                    super.configureSpansFactory(builder)
                    val origin = builder.getFactory(TaskListItem::class.java) ?: return
                    builder.setFactory(TaskListItem::class.java) { configuration, props ->
                        val span = origin.getSpans(configuration, props) as? TaskListSpan
                            ?: return@setFactory null
                        arrayOf(span, TaskListToggleSpan(span))
                    }
                }
            })
            .build()

    // Single unified v2 Room DB (legacy 4 DBs are opened on-demand and closed immediately inside LegacyDatabaseMigrator)
    @Provides
    @Singleton
    fun provideMarkdownNoteDatabase(@ApplicationContext context: Context): MarkdownNoteDatabase =
        Room.databaseBuilder(
            context,
            MarkdownNoteDatabase::class.java,
            MarkdownNoteDatabase.DATABASE_NAME
        )
            .addMigrations(MarkdownNoteDatabase.MIGRATION_1_2)
            .build()

    @Provides
    @Singleton
    fun provideUnifiedNoteDao(db: MarkdownNoteDatabase): UnifiedNoteDao = db.unifiedNoteDao()
}
