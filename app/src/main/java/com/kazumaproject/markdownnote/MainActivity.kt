package com.kazumaproject.markdownnote

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.kazumaproject.markdownnote.di.MarkwonProvider
import com.kazumaproject.markdownnote.floating.FloatingStickyService
import com.kazumaproject.markdownnote.model.EditorMode
import com.kazumaproject.markdownnote.model.WritingDirection
import com.kazumaproject.markdownnote.other.VerticalMarkdownHtmlBuilder
import com.kazumaproject.markdownnote.other.VerticalStyleConfig
import com.kazumaproject.markdownnote.ui.AppScreen
import com.kazumaproject.markdownnote.ui.MainViewModel
import com.kazumaproject.markdownnote.ui.editor.UnifiedEditorScreen
import com.kazumaproject.markdownnote.ui.home.HomeScreen
import com.kazumaproject.markdownnote.ui.settings.SettingsScreen
import com.kazumaproject.markdownnote.ui.theme.MarkdownNoteTheme
import com.kazumaproject.markdownnote.widget.SingleStickyWidgetReceiver
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    @Inject
    lateinit var markwonProvider: MarkwonProvider

    private var pendingExportContent: String? = null
    private var pendingFloatingNoteId: String? = null
    private var pendingFloatingQuick: Boolean = false

    private val importTextLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri ?: return@registerForActivityResult
            lifecycleScope.launch(Dispatchers.IO) {
                val text = readUriText(uri)
                withContext(Dispatchers.Main) {
                    viewModel.importTextContent(text)
                }
            }
        }

    private val importJsonLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri ?: return@registerForActivityResult
            lifecycleScope.launch(Dispatchers.IO) {
                val text = readUriText(uri)
                withContext(Dispatchers.Main) {
                    viewModel.importBackupJson(text)
                }
            }
        }

    private val saveBackupLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            uri ?: return@registerForActivityResult
            lifecycleScope.launch(Dispatchers.IO) {
                val json = viewModel.buildBackupJson()
                val ok = writeUriText(uri, json)
                withContext(Dispatchers.Main) {
                    viewModel.showMessage(if (ok) "Backup saved" else "Failed to save backup")
                }
            }
        }

    private val exportNoteLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val content = pendingExportContent
            pendingExportContent = null
            if (result.resultCode != RESULT_OK) return@registerForActivityResult
            val uri = result.data?.data ?: return@registerForActivityResult
            if (content == null) return@registerForActivityResult
            lifecycleScope.launch(Dispatchers.IO) {
                val ok = writeUriText(uri, content)
                withContext(Dispatchers.Main) {
                    viewModel.showMessage(if (ok) "Note exported" else "Export failed")
                }
            }
        }

    private val overlayPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (Settings.canDrawOverlays(this)) {
                val noteId = pendingFloatingNoteId
                val quick = pendingFloatingQuick
                pendingFloatingNoteId = null
                pendingFloatingQuick = false
                if (noteId != null) {
                    FloatingStickyService.startWithNote(this, noteId)
                } else if (quick) {
                    FloatingStickyService.startQuickSticky(this)
                }
            } else {
                pendingFloatingNoteId = null
                pendingFloatingQuick = false
                viewModel.showMessage("Overlay permission denied")
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleIncomingIntent(intent)

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            val editorId = uiState.activeNoteId
            val missingNote = editorId != null && uiState.activeNote == null
            LaunchedEffect(editorId, missingNote) {
                if (editorId != null && missingNote) viewModel.closeIfDeleted(editorId)
            }

            MarkdownNoteTheme(themeMode = uiState.themeMode) {
                when (uiState.currentScreen) {
                    AppScreen.HOME -> {
                        HomeScreen(
                            uiState = uiState,
                            onSearchQueryChange = viewModel::setSearchQuery,
                            onSelectFilter = viewModel::setFilter,
                            onToggleLayout = viewModel::toggleHomeLayout,
                            onCycleTheme = viewModel::cycleThemeMode,
                            onOpenNote = { id -> viewModel.openNote(id, EditorMode.PREVIEW) },
                            onCreateNote = { viewModel.createAndOpenNote(isQuickSticky = false) },
                            onCreateQuickSticky = { viewModel.createAndOpenNote(isQuickSticky = true) },
                            onFloatNote = { id -> launchFloatingForNote(id) },
                            onTogglePin = viewModel::togglePin,
                            onToggleBookmark = viewModel::toggleBookmark,
                            onMoveToTrash = { id -> viewModel.moveToTrash(id, fromEditor = false) },
                            onRestoreNote = { id -> viewModel.restoreNote(id) },
                            onDeletePermanently = viewModel::deletePermanently,
                            onImportTextFile = {
                                importTextLauncher.launch(arrayOf("text/*", "application/octet-stream"))
                            },
                            onImportJsonBackup = {
                                importJsonLauncher.launch(arrayOf("application/json", "text/*"))
                            },
                            onSaveJsonBackup = {
                                saveBackupLauncher.launch("markdown_note_backup_${System.currentTimeMillis()}.json")
                            },
                            onLaunchQuickFloating = { launchQuickFloating() },
                            onOpenSettings = viewModel::openSettings,
                            onUndoSnackbar = viewModel::undoSnackbar,
                            onDismissSnackbar = viewModel::dismissSnackbar
                        )
                    }
                    AppScreen.EDITOR -> {
                        val note = uiState.activeNote
                        if (note != null) {
                            UnifiedEditorScreen(
                                note = note,
                                draftBody = uiState.activeNoteDraftBody,
                                editorMode = uiState.editorMode,
                                saveStatusText = uiState.saveStatusText,
                                markwonProvider = markwonProvider,
                                verticalFontStyle = uiState.verticalFontStyle,
                                verticalPaperStyle = uiState.verticalPaperStyle,
                                verticalTextSize = uiState.verticalTextSize,
                                onBack = viewModel::navigateHome,
                                onBodyChange = viewModel::onEditorBodyChanged,
                                onModeChange = viewModel::setEditorMode,
                                onToggleDirection = { viewModel.toggleWritingDirection(note.id) },
                                onVerticalFontChange = viewModel::setVerticalFontStyle,
                                onVerticalPaperChange = viewModel::setVerticalPaperStyle,
                                onVerticalSizeChange = viewModel::setVerticalTextSize,
                                onEmojiChange = { code -> viewModel.updateNoteEmoji(note.id, code) },
                                onStickyColorChange = { color -> viewModel.updateNoteStickyColor(note.id, color) },
                                onTogglePin = { viewModel.togglePin(note.id) },
                                onToggleBookmark = { viewModel.toggleBookmark(note.id) },
                                onToggleTaskOccurrence = { idx -> viewModel.toggleTaskByOccurrence(note.id, idx) },
                                onToggleTaskLine = { lineIdx -> viewModel.toggleTaskByLine(note.id, lineIdx) },
                                onFloatNote = { launchFloatingForNote(note.id) },
                                onPinToWidget = { requestPinStickyWidget() },
                                onExport = { ext, mime ->
                                    pendingExportContent = if (ext == "html" && note.writingDirectionEnum == WritingDirection.VERTICAL) {
                                        VerticalMarkdownHtmlBuilder.buildDocument(
                                            markdown = uiState.activeNoteDraftBody,
                                            style = VerticalStyleConfig(
                                                fontStyle = uiState.verticalFontStyle,
                                                paperStyle = uiState.verticalPaperStyle,
                                                textSizePx = uiState.verticalTextSize.px,
                                                isDark = false,
                                                backgroundHex = "#FFFFFF",
                                                textHex = "#1C242C",
                                                subTextHex = "#5B6B7A",
                                                accentHex = "#1A8FE3",
                                                borderHex = "#D5E2EF"
                                            )
                                        )
                                    } else {
                                        uiState.activeNoteDraftBody
                                    }
                                    val createIntent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                                        addCategory(Intent.CATEGORY_OPENABLE)
                                        type = mime
                                        putExtra(Intent.EXTRA_TITLE, "markdown_note_${System.currentTimeMillis()}.$ext")
                                    }
                                    exportNoteLauncher.launch(createIntent)
                                },
                                onMoveToTrash = { viewModel.moveToTrash(note.id, fromEditor = true) }
                            )
                        }
                    }
                    AppScreen.SETTINGS -> {
                        SettingsScreen(
                            themeMode = uiState.themeMode,
                            onSelectTheme = viewModel::setThemeMode,
                            onBack = viewModel::navigateHome,
                            onSaveBackup = {
                                saveBackupLauncher.launch("markdown_note_backup_${System.currentTimeMillis()}.json")
                            },
                            onLoadBackup = {
                                importJsonLauncher.launch(arrayOf("application/json", "text/*"))
                            },
                            onRequestOverlayPermission = { openOverlayPermissionSettings() },
                            onLaunchQuickFloating = { launchQuickFloating() },
                            onShowMessage = viewModel::showMessage
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onStop() {
        viewModel.flushPendingSave()
        super.onStop()
    }

    private fun handleIncomingIntent(intent: Intent?) {
        intent ?: return
        when {
            intent.action == Intent.ACTION_SEND && intent.type?.startsWith("text/") == true -> {
                val shared = intent.getStringExtra(Intent.EXTRA_TEXT)
                if (!shared.isNullOrBlank()) {
                    viewModel.createAndOpenNote(isQuickSticky = false, initialBody = shared)
                }
            }
            intent.hasExtra(EXTRA_LAUNCH_FLOATING_NOTE_ID) -> {
                val noteId = intent.getStringExtra(EXTRA_LAUNCH_FLOATING_NOTE_ID)
                intent.removeExtra(EXTRA_LAUNCH_FLOATING_NOTE_ID)
                if (!noteId.isNullOrBlank()) launchFloatingForNote(noteId)
            }
            intent.getBooleanExtra(EXTRA_LAUNCH_FLOATING_QUICK, false) -> {
                intent.removeExtra(EXTRA_LAUNCH_FLOATING_QUICK)
                launchQuickFloating()
            }
            intent.hasExtra(EXTRA_OPEN_NOTE_ID) -> {
                val noteId = intent.getStringExtra(EXTRA_OPEN_NOTE_ID)
                intent.removeExtra(EXTRA_OPEN_NOTE_ID)
                if (!noteId.isNullOrBlank()) viewModel.openNote(noteId, EditorMode.PREVIEW)
            }
            intent.getBooleanExtra(EXTRA_CREATE_QUICK_STICKY, false) -> {
                intent.removeExtra(EXTRA_CREATE_QUICK_STICKY)
                viewModel.createAndOpenNote(isQuickSticky = true)
            }
            intent.getBooleanExtra(EXTRA_CREATE_NEW_NOTE, false) -> {
                intent.removeExtra(EXTRA_CREATE_NEW_NOTE)
                viewModel.createAndOpenNote(isQuickSticky = false)
            }
        }
    }

    private fun launchFloatingForNote(noteId: String) {
        viewModel.flushPendingSave()
        if (Settings.canDrawOverlays(this)) {
            FloatingStickyService.startWithNote(this, noteId)
            viewModel.showMessage("Floating sticky opened")
        } else {
            pendingFloatingNoteId = noteId
            pendingFloatingQuick = false
            openOverlayPermissionSettings()
        }
    }

    private fun launchQuickFloating() {
        if (Settings.canDrawOverlays(this)) {
            FloatingStickyService.startQuickSticky(this)
            viewModel.showMessage("Quick floating sticky opened")
        } else {
            pendingFloatingNoteId = null
            pendingFloatingQuick = true
            openOverlayPermissionSettings()
        }
    }

    private fun openOverlayPermissionSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName")
        )
        overlayPermissionLauncher.launch(intent)
    }

    private fun requestPinStickyWidget() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = AppWidgetManager.getInstance(this)
            val provider = ComponentName(this, SingleStickyWidgetReceiver::class.java)
            if (mgr.isRequestPinAppWidgetSupported) {
                mgr.requestPinAppWidget(provider, null, null)
            } else {
                viewModel.showMessage("Add the widget from your launcher")
            }
        } else {
            viewModel.showMessage("Add the widget from your launcher")
        }
    }

    private fun readUriText(uri: Uri): String {
        return runCatching {
            contentResolver.openInputStream(uri)?.use { stream ->
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                    reader.readText()
                }
            }.orEmpty()
        }.getOrDefault("")
    }

    private fun writeUriText(uri: Uri, content: String): Boolean {
        return runCatching {
            contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(content.toByteArray(Charsets.UTF_8))
                stream.flush()
            } ?: return false
            true
        }.getOrDefault(false)
    }

    companion object {
        const val EXTRA_OPEN_NOTE_ID = "extra_open_note_id"
        const val EXTRA_CREATE_NEW_NOTE = "extra_create_new_note"
        const val EXTRA_CREATE_QUICK_STICKY = "extra_create_quick_sticky"
        const val EXTRA_LAUNCH_FLOATING_NOTE_ID = "extra_launch_floating_note_id"
        const val EXTRA_LAUNCH_FLOATING_QUICK = "extra_launch_floating_quick"
    }
}
