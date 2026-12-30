package com.kazumaproject.markdownnote.floating

import android.app.PendingIntent
import android.content.Intent
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.service.quicksettings.PendingIntentActivityWrapper
import androidx.core.service.quicksettings.TileServiceCompat
import com.kazumaproject.markdownnote.MainActivity

class FloatingNoteTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            state = if (Settings.canDrawOverlays(this@FloatingNoteTileService)) {
                Tile.STATE_ACTIVE
            } else {
                Tile.STATE_INACTIVE
            }
            label = "Quick Sticky"
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        if (Settings.canDrawOverlays(this)) {
            FloatingStickyService.startQuickSticky(this)
        } else {
            val intent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_CREATE_QUICK_STICKY, true)
                putExtra(MainActivity.EXTRA_LAUNCH_FLOATING_QUICK, true)
            }
            val launch = PendingIntentActivityWrapper(
                this, 2001, intent, PendingIntent.FLAG_UPDATE_CURRENT, false
            )
            TileServiceCompat.startActivityAndCollapse(this, launch)
        }
    }
}
