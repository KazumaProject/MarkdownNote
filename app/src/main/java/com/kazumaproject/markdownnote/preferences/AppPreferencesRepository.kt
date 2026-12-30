package com.kazumaproject.markdownnote.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.kazumaproject.markdownnote.model.AppThemeMode
import com.kazumaproject.markdownnote.model.HomeLayoutMode
import com.kazumaproject.markdownnote.model.VerticalFontStyle
import com.kazumaproject.markdownnote.model.VerticalPaperStyle
import com.kazumaproject.markdownnote.model.VerticalTextSize
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.markdownNoteDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "markdown_note_prefs"
)

@Singleton
class AppPreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val themeKey = stringPreferencesKey("app_theme_mode")
    private val layoutKey = stringPreferencesKey("home_layout_mode")
    private val migratedKey = booleanPreferencesKey("legacy_migrated_v2")
    private val verticalFontKey = stringPreferencesKey("vertical_font_style")
    private val verticalPaperKey = stringPreferencesKey("vertical_paper_style")
    private val verticalSizeKey = stringPreferencesKey("vertical_text_size")

    private fun widgetNoteKey(appWidgetId: Int) =
        stringPreferencesKey("widget_note_id_$appWidgetId")

    val themeMode: Flow<AppThemeMode> = context.markdownNoteDataStore.data.map { prefs ->
        AppThemeMode.fromId(prefs[themeKey])
    }

    val homeLayoutMode: Flow<HomeLayoutMode> = context.markdownNoteDataStore.data.map { prefs ->
        HomeLayoutMode.fromId(prefs[layoutKey])
    }

    val legacyMigratedV2: Flow<Boolean> = context.markdownNoteDataStore.data.map { prefs ->
        prefs[migratedKey] ?: false
    }

    val verticalFontStyle: Flow<VerticalFontStyle> = context.markdownNoteDataStore.data.map { prefs ->
        VerticalFontStyle.fromId(prefs[verticalFontKey])
    }

    val verticalPaperStyle: Flow<VerticalPaperStyle> = context.markdownNoteDataStore.data.map { prefs ->
        VerticalPaperStyle.fromId(prefs[verticalPaperKey])
    }

    val verticalTextSize: Flow<VerticalTextSize> = context.markdownNoteDataStore.data.map { prefs ->
        VerticalTextSize.fromId(prefs[verticalSizeKey])
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.markdownNoteDataStore.edit { it[themeKey] = mode.id }
    }

    suspend fun setHomeLayoutMode(mode: HomeLayoutMode) {
        context.markdownNoteDataStore.edit { it[layoutKey] = mode.id }
    }

    suspend fun setLegacyMigratedV2(done: Boolean) {
        context.markdownNoteDataStore.edit { it[migratedKey] = done }
    }

    suspend fun setVerticalFontStyle(style: VerticalFontStyle) {
        context.markdownNoteDataStore.edit { it[verticalFontKey] = style.id }
    }

    suspend fun setVerticalPaperStyle(style: VerticalPaperStyle) {
        context.markdownNoteDataStore.edit { it[verticalPaperKey] = style.id }
    }

    suspend fun setVerticalTextSize(size: VerticalTextSize) {
        context.markdownNoteDataStore.edit { it[verticalSizeKey] = size.id }
    }

    suspend fun getWidgetNoteId(appWidgetId: Int): String? {
        return context.markdownNoteDataStore.data.first()[widgetNoteKey(appWidgetId)]
    }

    suspend fun setWidgetNoteId(appWidgetId: Int, noteId: String) {
        context.markdownNoteDataStore.edit { it[widgetNoteKey(appWidgetId)] = noteId }
    }

    suspend fun clearWidgetNoteId(appWidgetId: Int) {
        context.markdownNoteDataStore.edit { it.remove(widgetNoteKey(appWidgetId)) }
    }

    companion object {
        fun observeWidgetNoteId(context: Context, appWidgetId: Int): Flow<String?> {
            val key = stringPreferencesKey("widget_note_id_$appWidgetId")
            return context.markdownNoteDataStore.data.map { it[key] }.distinctUntilChanged()
        }

        suspend fun readWidgetNoteId(context: Context, appWidgetId: Int): String? {
            return observeWidgetNoteId(context, appWidgetId).first()
        }

        suspend fun saveWidgetNoteId(context: Context, appWidgetId: Int, noteId: String) {
            context.markdownNoteDataStore.edit {
                it[stringPreferencesKey("widget_note_id_$appWidgetId")] = noteId
            }
        }

        suspend fun deleteWidgetNoteId(context: Context, appWidgetId: Int) {
            context.markdownNoteDataStore.edit {
                it.remove(stringPreferencesKey("widget_note_id_$appWidgetId"))
            }
        }
    }
}
