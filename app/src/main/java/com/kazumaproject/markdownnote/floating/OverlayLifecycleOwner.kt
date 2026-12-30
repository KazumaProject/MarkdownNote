package com.kazumaproject.markdownnote.floating

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner

/**
 * Self-contained Lifecycle / ViewModelStore / SavedState owner for Compose overlays
 * attached directly to WindowManager outside an Activity.
 */
class OverlayLifecycleOwner(
    useUnsafeForTesting: Boolean = false
) : LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    private val lifecycleRegistry = if (useUnsafeForTesting) {
        LifecycleRegistry.createUnsafe(this)
    } else {
        LifecycleRegistry(this)
    }
    private val savedStateController = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()

    private var restored = false
    var isDestroyed: Boolean = false
        private set

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    override val viewModelStore: ViewModelStore
        get() = store

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateController.savedStateRegistry

    fun onAttach() {
        check(!isDestroyed) { "OverlayLifecycleOwner cannot be reused after destroy" }
        if (!restored) {
            savedStateController.performAttach()
            savedStateController.performRestore(null)
            restored = true
        }
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    fun onDetach() {
        if (isDestroyed) return
        val current = lifecycleRegistry.currentState
        if (current.isAtLeast(Lifecycle.State.RESUMED)) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        }
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        }
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.CREATED)) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        }
        store.clear()
        isDestroyed = true
    }
}
