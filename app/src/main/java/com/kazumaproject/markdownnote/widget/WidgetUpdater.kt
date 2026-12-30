package com.kazumaproject.markdownnote.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import timber.log.Timber

object WidgetUpdater {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun scheduleRefresh(context: Context) {
        val appContext = context.applicationContext
        scope.launch {
            refreshNow(appContext)
        }
    }

    suspend fun refreshNow(context: Context) {
        val appContext = context.applicationContext
        runCatching { SingleStickyWidget().updateAll(appContext) }
            .onFailure { Timber.w(it, "Failed updating SingleStickyWidget") }
        runCatching { QuickBoardWidget().updateAll(appContext) }
            .onFailure { Timber.w(it, "Failed updating QuickBoardWidget") }
    }
}
