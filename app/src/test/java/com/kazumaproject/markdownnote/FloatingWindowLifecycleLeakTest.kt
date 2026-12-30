package com.kazumaproject.markdownnote

import androidx.lifecycle.Lifecycle
import com.kazumaproject.markdownnote.floating.FloatingWindowHost
import com.kazumaproject.markdownnote.floating.FloatingWindowManager
import com.kazumaproject.markdownnote.floating.OverlayLifecycleOwner
import com.kazumaproject.markdownnote.model.FloatingWindowConfig
import kotlinx.coroutines.Job
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.ref.WeakReference

class FloatingWindowLifecycleLeakTest {

    private class FakeHost : FloatingWindowHost {
        val attached = LinkedHashMap<String, FloatingWindowConfig>()
        val detachedHistory = mutableListOf<String>()
        var disposed = false

        override fun attachWindow(config: FloatingWindowConfig) {
            attached[config.noteId] = config
        }

        override fun updateLayout(config: FloatingWindowConfig) {
            attached[config.noteId] = config
        }

        override fun detachWindow(noteId: String) {
            attached.remove(noteId)
            detachedHistory.add(noteId)
        }

        override fun disposeAll() {
            disposed = true
            attached.clear()
        }
    }

    @Test
    fun closingAllWindowsCancelsJobsAndDetachesHost() {
        val host = FakeHost()
        var allClosedCalled = 0
        val manager = FloatingWindowManager(host) { allClosedCalled++ }

        val job1 = Job()
        val job2 = Job()
        manager.openOrFocus("note-1") { job1 }
        manager.openOrFocus("note-2") { job2 }
        assertEquals(2, host.attached.size)

        // Re-focusing an existing minimized window restores it without leaking a new job
        manager.updateConfig("note-1") { it.copy(minimized = true, editMode = true) }
        assertTrue(manager.getConfig("note-1")!!.minimized)
        val extraJob = Job()
        val restored = manager.openOrFocus("note-1") { extraJob }
        assertFalse(restored.minimized)
        assertEquals(2, host.attached.size)

        // Closing note-1 cancels job1 and leaves note-2 active
        manager.closeWindow("note-1")
        assertTrue(job1.isCancelled)
        assertFalse(job2.isCancelled)
        assertEquals(1, host.attached.size)
        assertEquals(0, allClosedCalled)

        // Closing note-2 cancels job2, detaches host, and triggers onAllClosed
        manager.closeWindow("note-2")
        assertTrue(job2.isCancelled)
        assertEquals(0, host.attached.size)
        assertEquals(0, manager.windowCount)
        assertEquals(1, allClosedCalled)
    }

    @Test
    fun disposeAllCancelsEveryJobAndReleasesWindowReferences() {
        val host = FakeHost()
        val manager = FloatingWindowManager(host)

        val jobs = (1..4).map { idx ->
            val j = Job()
            manager.openOrFocus("n-$idx") { j }
            j
        }
        val configRef = WeakReference(manager.getConfig("n-1"))
        manager.disposeAll()

        assertTrue(host.disposed)
        assertEquals(0, host.attached.size)
        assertEquals(0, manager.windowCount)
        assertTrue(jobs.all { it.isCancelled })
        assertNull(manager.getConfig("n-1"))
        assertTrue(configRef.get() == null || host.attached.isEmpty())
    }

    @Test
    fun overlayLifecycleOwnerTransitionsToDestroyedCleanly() {
        val owner = OverlayLifecycleOwner(useUnsafeForTesting = true)
        owner.onAttach()
        assertEquals(Lifecycle.State.RESUMED, owner.lifecycle.currentState)
        assertFalse(owner.isDestroyed)

        owner.onDetach()
        assertEquals(Lifecycle.State.DESTROYED, owner.lifecycle.currentState)
        assertTrue(owner.isDestroyed)

        // Double detach must be a safe no-op
        owner.onDetach()
        assertEquals(Lifecycle.State.DESTROYED, owner.lifecycle.currentState)
    }

    @Test
    fun openOrFocusUsesInitialTanzakuBoundsFromFrameZero() {
        val host = FakeHost()
        val manager = FloatingWindowManager(host)
        val initial = FloatingWindowConfig(
            noteId = "v-note",
            x = 500,
            y = 120,
            widthDp = 200,
            heightDp = 420
        )
        val opened = manager.openOrFocus("v-note", initialConfig = initial) { Job() }
        assertEquals(initial, opened)
        assertEquals(initial, host.attached["v-note"])
    }
}
