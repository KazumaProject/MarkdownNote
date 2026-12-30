package com.kazumaproject.markdownnote.floating

import com.kazumaproject.markdownnote.model.FloatingWindowConfig
import kotlinx.coroutines.Job

/**
 * Abstraction over WindowManager so lifecycle, teardown, and leak prevention
 * can be verified cleanly on the JVM.
 */
interface FloatingWindowHost {
    fun attachWindow(config: FloatingWindowConfig)
    fun updateLayout(config: FloatingWindowConfig)
    fun detachWindow(noteId: String)
    fun disposeAll()
}

class FloatingWindowManager(
    private val host: FloatingWindowHost,
    private val onAllClosed: () -> Unit = {}
) {
    private val windows = LinkedHashMap<String, FloatingWindowConfig>()
    private val observeJobs = HashMap<String, Job>()

    val activeWindowIds: Set<String>
        get() = windows.keys.toSet()

    val windowCount: Int
        get() = windows.size

    fun getConfig(noteId: String): FloatingWindowConfig? = windows[noteId]

    fun openOrFocus(
        noteId: String,
        initialOffsetIndex: Int = windows.size,
        initialConfig: FloatingWindowConfig? = null,
        startObserve: () -> Job
    ): FloatingWindowConfig {
        val existing = windows[noteId]
        if (existing != null) {
            val restored = existing.copy(minimized = false)
            windows[noteId] = restored
            host.updateLayout(restored)
            return restored
        }

        val offset = (initialOffsetIndex % 5) * 140
        val config = initialConfig ?: FloatingWindowConfig(
            noteId = noteId,
            x = 24 + (initialOffsetIndex % 3) * 120,
            y = 180 + offset,
            widthDp = 248,
            heightDp = 236,
            opacity = 1.0f,
            minimized = false,
            editMode = false
        )
        windows[noteId] = config
        host.attachWindow(config)
        observeJobs[noteId]?.cancel()
        observeJobs[noteId] = startObserve()
        return config
    }

    fun updateConfig(noteId: String, transform: (FloatingWindowConfig) -> FloatingWindowConfig): FloatingWindowConfig? {
        val current = windows[noteId] ?: return null
        val updated = transform(current)
        windows[noteId] = updated
        host.updateLayout(updated)
        return updated
    }

    fun closeWindow(noteId: String) {
        val hadWindow = windows.remove(noteId) != null
        observeJobs.remove(noteId)?.cancel()
        if (hadWindow) {
            host.detachWindow(noteId)
            if (windows.isEmpty()) {
                onAllClosed()
            }
        }
    }

    fun disposeAll() {
        val ids = windows.keys.toList()
        windows.clear()
        observeJobs.values.forEach { it.cancel() }
        observeJobs.clear()
        ids.forEach { host.detachWindow(it) }
        host.disposeAll()
    }
}
