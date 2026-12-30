package com.kazumaproject.markdownnote.floating

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.kazumaproject.markdownnote.MainActivity
import com.kazumaproject.markdownnote.R
import com.kazumaproject.markdownnote.database.v2.UnifiedNoteEntity
import com.kazumaproject.markdownnote.model.AppThemeMode
import com.kazumaproject.markdownnote.model.FloatingWindowConfig
import com.kazumaproject.markdownnote.model.StickyColor
import com.kazumaproject.markdownnote.model.WritingDirection
import com.kazumaproject.markdownnote.preferences.AppPreferencesRepository
import com.kazumaproject.markdownnote.repositories.NoteRepository
import com.kazumaproject.markdownnote.ui.theme.MarkdownNoteTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject
import kotlin.math.roundToInt

@AndroidEntryPoint
class FloatingStickyService : LifecycleService() {

    @Inject
    lateinit var noteRepository: NoteRepository

    @Inject
    lateinit var preferencesRepository: AppPreferencesRepository

    private lateinit var windowManager: WindowManager
    private lateinit var manager: FloatingWindowManager
    private val themeState = MutableStateFlow(AppThemeMode.SYSTEM)

    private class OverlayEntry(
        val composeView: ComposeView,
        val lifecycleOwner: OverlayLifecycleOwner,
        val params: WindowManager.LayoutParams,
        val noteState: MutableStateFlow<UnifiedNoteEntity?>,
        val configState: MutableStateFlow<FloatingWindowConfig>,
        var saveJob: Job? = null,
        var pendingBody: String? = null
    )

    private val entries = LinkedHashMap<String, OverlayEntry>()

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        ensureNotificationChannel()

        lifecycleScope.launch {
            preferencesRepository.themeMode.collect { mode ->
                themeState.value = mode
            }
        }

        manager = FloatingWindowManager(
            host = object : FloatingWindowHost {
                override fun attachWindow(config: FloatingWindowConfig) {
                    attachComposeWindow(config)
                }

                override fun updateLayout(config: FloatingWindowConfig) {
                    updateComposeWindowLayout(config)
                }

                override fun detachWindow(noteId: String) {
                    detachComposeWindow(noteId)
                }

                override fun disposeAll() {
                    val keys = entries.keys.toList()
                    keys.forEach { detachComposeWindow(it) }
                }
            },
            onAllClosed = {
                stopForegroundAndSelf()
            }
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)

        if (!Settings.canDrawOverlays(this)) {
            Timber.w("Overlay permission missing; stopping FloatingStickyService")
            stopForegroundAndSelf()
            return START_NOT_STICKY
        }

        when (intent?.action) {
            ACTION_CLOSE_ALL -> {
                manager.disposeAll()
                stopForegroundAndSelf()
                return START_NOT_STICKY
            }
            ACTION_CREATE_QUICK_STICKY -> {
                startOverlayForeground()
                lifecycleScope.launch(Dispatchers.IO) {
                    val note = noteRepository.createNote(
                        body = "# Quick Sticky\n- [ ] Check item",
                        emojiUnicode = 0x1F4CC,
                        stickyColor = StickyColor.CREAM,
                        isPinned = true
                    )
                    launch(Dispatchers.Main) {
                        showNoteWindow(note.id, note)
                    }
                }
            }
            ACTION_SHOW_NOTE -> {
                val noteId = intent.getStringExtra(EXTRA_NOTE_ID)
                if (noteId.isNullOrBlank()) {
                    if (manager.windowCount == 0) stopForegroundAndSelf()
                    return START_NOT_STICKY
                }
                startOverlayForeground()
                lifecycleScope.launch(Dispatchers.IO) {
                    val note = noteRepository.getNoteById(noteId)
                    if (note == null) {
                        launch(Dispatchers.Main) {
                            if (manager.windowCount == 0) stopForegroundAndSelf()
                        }
                        return@launch
                    }
                    launch(Dispatchers.Main) {
                        showNoteWindow(noteId, note)
                    }
                }
            }
            else -> {
                if (manager.windowCount == 0) {
                    stopForegroundAndSelf()
                }
            }
        }

        return START_NOT_STICKY
    }

    private fun tanzakuSizeDp(density: Float): Pair<Int, Int> {
        val screenHeightDp = (resources.displayMetrics.heightPixels / density).roundToInt()
        val wDp = 200
        val hDp = 420.coerceAtMost((screenHeightDp - 64).coerceAtLeast(180))
        return wDp to hDp
    }

    private fun showNoteWindow(noteId: String, initialNote: UnifiedNoteEntity) {
        val nextIdx = manager.windowCount
        val density = resources.displayMetrics.density
        val isVertical = initialNote.writingDirectionEnum == WritingDirection.VERTICAL
        val desiredConfig = if (isVertical) {
            // Slim Tanzaku vertical sticky docked neatly on the right edge from frame 0
            val (wDp, hDp) = tanzakuSizeDp(density)
            val rightX = (resources.displayMetrics.widthPixels - ((wDp + 12) * density).roundToInt())
                .coerceAtLeast(16)
            val startY = (96 * density).roundToInt() + (nextIdx % 3) * (48 * density).roundToInt()
            val maxY = (resources.displayMetrics.heightPixels - (hDp * density).roundToInt()).coerceAtLeast(80)
            FloatingWindowConfig(
                noteId = noteId,
                x = rightX,
                y = startY.coerceAtMost(maxY),
                widthDp = wDp,
                heightDp = hDp
            )
        } else {
            val startX = (16 * density).roundToInt() + (nextIdx % 2) * (110 * density).roundToInt()
            val startY = (76 * density).roundToInt() + (nextIdx % 3) * (250 * density).roundToInt()
            FloatingWindowConfig(
                noteId = noteId,
                x = startX.coerceAtMost((resources.displayMetrics.widthPixels - (220 * density).roundToInt()).coerceAtLeast(16)),
                y = startY.coerceAtMost((resources.displayMetrics.heightPixels - (260 * density).roundToInt()).coerceAtLeast(120)),
                widthDp = 248,
                heightDp = 236
            )
        }
        manager.openOrFocus(noteId, initialConfig = desiredConfig) {
            entries[noteId]?.noteState?.value = initialNote
            lifecycleScope.launch {
                noteRepository.observeNoteById(noteId).collect { latest ->
                    if (latest == null) {
                        manager.closeWindow(noteId)
                    } else {
                        entries[noteId]?.noteState?.value = latest
                    }
                }
            }
        }
        entries[noteId]?.noteState?.value = initialNote
    }

    private fun attachComposeWindow(config: FloatingWindowConfig) {
        val density = resources.displayMetrics.density
        val params = WindowManager.LayoutParams(
            (config.widthDp * density).roundToInt(),
            (config.heightDp * density).roundToInt(),
            overlayWindowType(),
            overlayFlags(focusable = config.editMode && !config.minimized),
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = config.x
            y = config.y
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN
        }

        val owner = OverlayLifecycleOwner()
        val noteState = MutableStateFlow<UnifiedNoteEntity?>(null)
        val configState = MutableStateFlow(config)

        val composeView = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent {
                val note by noteState.collectAsState()
                val currentConfig by configState.collectAsState()
                val currentTheme by themeState.collectAsState()
                val currentNote = note
                if (currentNote != null) {
                    MarkdownNoteTheme(themeMode = currentTheme) {
                        FloatingStickyCard(
                            note = currentNote,
                            config = currentConfig,
                            onDrag = { dx, dy ->
                                manager.updateConfig(config.noteId) { c ->
                                    val maxX = (resources.displayMetrics.widthPixels - 80).coerceAtLeast(0)
                                    val maxY = (resources.displayMetrics.heightPixels - 120).coerceAtLeast(0)
                                    c.copy(
                                        x = (c.x + dx.roundToInt()).coerceIn(0, maxX),
                                        y = (c.y + dy.roundToInt()).coerceIn(0, maxY)
                                    )
                                }
                            },
                            onResize = { dw, dh ->
                                manager.updateConfig(config.noteId) { c ->
                                    val dwDp = (dw / density).roundToInt()
                                    val dhDp = (dh / density).roundToInt()
                                    c.copy(
                                        widthDp = (c.widthDp + dwDp).coerceIn(148, 380),
                                        heightDp = (c.heightDp + dhDp).coerceIn(150, 560)
                                    )
                                }
                            },
                            onCycleOpacity = {
                                manager.updateConfig(config.noteId) { c ->
                                    c.copy(opacity = c.nextOpacity())
                                }
                            },
                            onCycleColor = {
                                lifecycleScope.launch(Dispatchers.IO) {
                                    noteRepository.cycleStickyColor(config.noteId)
                                }
                            },
                            onToggleDirection = {
                                lifecycleScope.launch(Dispatchers.IO) {
                                    val next = noteRepository.toggleWritingDirection(config.noteId) ?: return@launch
                                    launch(Dispatchers.Main) {
                                        manager.updateConfig(config.noteId) { c ->
                                            if (next == WritingDirection.VERTICAL) {
                                                val (wDp, hDp) = tanzakuSizeDp(density)
                                                val rightX = (resources.displayMetrics.widthPixels - ((wDp + 12) * density).roundToInt())
                                                    .coerceAtLeast(16)
                                                val maxY = (resources.displayMetrics.heightPixels - (hDp * density).roundToInt())
                                                    .coerceAtLeast(80)
                                                c.copy(widthDp = wDp, heightDp = hDp, x = rightX, y = c.y.coerceAtMost(maxY))
                                            } else {
                                                val wDp = 248
                                                val hDp = 236
                                                val maxY = (resources.displayMetrics.heightPixels - (hDp * density).roundToInt())
                                                    .coerceAtLeast(80)
                                                c.copy(widthDp = wDp, heightDp = hDp, x = 24, y = c.y.coerceAtMost(maxY))
                                            }
                                        }
                                    }
                                }
                            },
                            onToggleEditMode = {
                                flushPendingSave(config.noteId)
                                manager.updateConfig(config.noteId) { c ->
                                    c.copy(editMode = !c.editMode)
                                }
                            },
                            onToggleMinimize = {
                                flushPendingSave(config.noteId)
                                manager.updateConfig(config.noteId) { c ->
                                    val nextMin = !c.minimized
                                    val edgeX = if (nextMin) {
                                        (resources.displayMetrics.widthPixels - (64 * density).roundToInt()).coerceAtLeast(0)
                                    } else {
                                        ((resources.displayMetrics.widthPixels - (c.widthDp * density).roundToInt()) / 2).coerceAtLeast(16)
                                    }
                                    c.copy(minimized = nextMin, editMode = false, x = edgeX)
                                }
                            },
                            onClose = {
                                flushPendingSave(config.noteId)
                                manager.closeWindow(config.noteId)
                            },
                            onOpenInApp = {
                                flushPendingSave(config.noteId)
                                val openIntent = Intent(this@FloatingStickyService, MainActivity::class.java).apply {
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                    putExtra(MainActivity.EXTRA_OPEN_NOTE_ID, config.noteId)
                                }
                                startActivity(openIntent)
                                manager.updateConfig(config.noteId) { it.copy(minimized = true, editMode = false) }
                            },
                            onToggleTaskLine = { lineIndex ->
                                lifecycleScope.launch(Dispatchers.IO) {
                                    noteRepository.toggleTaskAtLine(config.noteId, lineIndex)
                                }
                            },
                            onBodyChange = { newBody ->
                                scheduleDebouncedSave(config.noteId, newBody)
                            }
                        )
                    }
                }
            }
        }

        owner.onAttach()
        entries[config.noteId] = OverlayEntry(composeView, owner, params, noteState, configState)
        runCatching {
            windowManager.addView(composeView, params)
        }.onFailure {
            Timber.e(it, "Failed to attach floating sticky window")
            detachComposeWindow(config.noteId)
        }
    }

    private fun updateComposeWindowLayout(config: FloatingWindowConfig) {
        val entry = entries[config.noteId] ?: return
        val density = resources.displayMetrics.density
        entry.configState.value = config
        entry.params.apply {
            x = config.x
            y = config.y
            if (config.minimized) {
                width = (56 * density).roundToInt()
                height = (56 * density).roundToInt()
            } else {
                width = (config.widthDp * density).roundToInt()
                height = (config.heightDp * density).roundToInt()
            }
            flags = overlayFlags(focusable = config.editMode && !config.minimized)
        }
        if (entry.composeView.isAttachedToWindow) {
            runCatching { windowManager.updateViewLayout(entry.composeView, entry.params) }
                .onFailure { Timber.w(it, "updateViewLayout failed for ${config.noteId}") }
        }
    }

    private fun scheduleDebouncedSave(noteId: String, newBody: String) {
        val entry = entries[noteId] ?: return
        entry.pendingBody = newBody
        entry.saveJob?.cancel()
        entry.saveJob = lifecycleScope.launch(Dispatchers.IO) {
            delay(300L)
            val bodyToSave = entry.pendingBody ?: return@launch
            entry.pendingBody = null
            noteRepository.updateBody(noteId, bodyToSave)
        }
    }

    private fun flushPendingSave(noteId: String) {
        val entry = entries[noteId] ?: return
        entry.saveJob?.cancel()
        entry.saveJob = null
        val bodyToSave = entry.pendingBody ?: return
        entry.pendingBody = null
        lifecycleScope.launch(Dispatchers.IO) {
            noteRepository.updateBody(noteId, bodyToSave)
        }
    }

    private fun detachComposeWindow(noteId: String) {
        val entry = entries.remove(noteId) ?: return
        entry.saveJob?.cancel()
        entry.saveJob = null
        val pending = entry.pendingBody
        entry.pendingBody = null
        if (pending != null) {
            // Use an independent scope so pending edits survive Service.onDestroy() lifecycleScope cancellation
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                runCatching { noteRepository.updateBody(noteId, pending) }
                    .onFailure { Timber.w(it, "Failed flushing pending edit for $noteId on detach") }
            }
        }
        // Deterministic leak-safe teardown order
        runCatching { entry.lifecycleOwner.onDetach() }
        runCatching { entry.composeView.disposeComposition() }
        runCatching {
            entry.composeView.setViewTreeLifecycleOwner(null)
            entry.composeView.setViewTreeViewModelStoreOwner(null)
            entry.composeView.setViewTreeSavedStateRegistryOwner(null)
        }
        if (entry.composeView.isAttachedToWindow) {
            runCatching { windowManager.removeViewImmediate(entry.composeView) }
                .onFailure { Timber.w(it, "removeViewImmediate failed for $noteId") }
        }
        entry.noteState.value = null
    }

    private fun overlayWindowType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

    private fun overlayFlags(focusable: Boolean): Int {
        var flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        if (!focusable) {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        return flags
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Floating Sticky Notes",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Active floating sticky note overlays"
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun startOverlayForeground() {
        val closeIntent = Intent(this, FloatingStickyService::class.java).apply {
            action = ACTION_CLOSE_ALL
        }
        val closePending = PendingIntent.getService(
            this,
            1001,
            closeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            1002,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.baseline_insert_drive_file_24)
            .setContentTitle("Floating Sticky Note active")
            .setContentText("Tap Close all to dismiss overlays")
            .setContentIntent(openPending)
            .setOngoing(true)
            .addAction(0, "Close all", closePending)
            .build()

        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
    }

    private fun stopForegroundAndSelf() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        manager.disposeAll()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "floating_sticky_channel"
        private const val NOTIFICATION_ID = 4201
        const val ACTION_SHOW_NOTE = "com.kazumaproject.markdownnote.action.SHOW_FLOATING_NOTE"
        const val ACTION_CREATE_QUICK_STICKY = "com.kazumaproject.markdownnote.action.CREATE_QUICK_FLOATING_STICKY"
        const val ACTION_CLOSE_ALL = "com.kazumaproject.markdownnote.action.CLOSE_ALL_FLOATING"
        const val EXTRA_NOTE_ID = "extra_note_id"

        fun startWithNote(context: Context, noteId: String) {
            val intent = Intent(context, FloatingStickyService::class.java).apply {
                action = ACTION_SHOW_NOTE
                putExtra(EXTRA_NOTE_ID, noteId)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun startQuickSticky(context: Context) {
            val intent = Intent(context, FloatingStickyService::class.java).apply {
                action = ACTION_CREATE_QUICK_STICKY
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stopAll(context: Context) {
            val intent = Intent(context, FloatingStickyService::class.java).apply {
                action = ACTION_CLOSE_ALL
            }
            context.startService(intent)
        }
    }
}
