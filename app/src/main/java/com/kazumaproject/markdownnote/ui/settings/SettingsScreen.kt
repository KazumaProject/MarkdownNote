package com.kazumaproject.markdownnote.ui.settings

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.kazumaproject.markdownnote.R
import com.kazumaproject.markdownnote.model.AppThemeMode
import com.kazumaproject.markdownnote.widget.QuickBoardWidgetReceiver
import com.kazumaproject.markdownnote.widget.SingleStickyWidgetReceiver

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    themeMode: AppThemeMode,
    onSelectTheme: (AppThemeMode) -> Unit,
    onBack: () -> Unit,
    onSaveBackup: () -> Unit,
    onLoadBackup: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onLaunchQuickFloating: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val isJapanese = LocalConfiguration.current.locales[0].language == "ja"
    var canDrawOverlays by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var showLicenses by remember { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        canDrawOverlays = Settings.canDrawOverlays(context)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        TopAppBar(
            title = { Text(stringResource(R.string.main_menu_setting)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.back_button)
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background
            )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Theme Section
            SettingsCard(title = if (isJapanese) "テーマ" else "Appearance") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppThemeMode.entries.forEach { mode ->
                        val selected = mode == themeMode
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectTheme(mode) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.background
                            },
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                }
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isJapanese) mode.labelJa else mode.labelEn,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                                if (selected) {
                                    Text(
                                        text = "✓",
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Sticky Notes & Widgets Section
            SettingsCard(title = if (isJapanese) "付箋・Widget・Floating メモ" else "Sticky Notes & Widgets") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (canDrawOverlays) {
                            if (isJapanese) "オーバーレイ権限: 許可済み" else "Overlay permission: Granted"
                        } else {
                            if (isJapanese) "オーバーレイ権限: 未許可（Floating付箋に必要）" else "Overlay permission: Needed for floating sticky notes"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!canDrawOverlays) {
                            Button(onClick = onRequestOverlayPermission) {
                                Text(if (isJapanese) "権限を許可" else "Grant Permission")
                            }
                        }
                        OutlinedButton(onClick = onLaunchQuickFloating) {
                            Icon(Icons.Rounded.Layers, contentDescription = null)
                            Spacer(Modifier.height(0.dp))
                            Text(if (isJapanese) " 付箋を浮かべる" else " Launch Floating")
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    val mgr = AppWidgetManager.getInstance(context)
                                    val provider = ComponentName(context, SingleStickyWidgetReceiver::class.java)
                                    if (mgr.isRequestPinAppWidgetSupported) {
                                        mgr.requestPinAppWidget(provider, null, null)
                                    } else {
                                        onShowMessage("Add the widget from your launcher")
                                    }
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.Widgets, contentDescription = null)
                            Text(if (isJapanese) " 2×2 付箋" else " Pin 2×2")
                        }
                        OutlinedButton(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    val mgr = AppWidgetManager.getInstance(context)
                                    val provider = ComponentName(context, QuickBoardWidgetReceiver::class.java)
                                    if (mgr.isRequestPinAppWidgetSupported) {
                                        mgr.requestPinAppWidget(provider, null, null)
                                    } else {
                                        onShowMessage("Add the widget from your launcher")
                                    }
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.Widgets, contentDescription = null)
                            Text(if (isJapanese) " 4×2 ボード" else " Pin 4×2")
                        }
                    }
                }
            }

            // Backup & Restore Section
            SettingsCard(title = stringResource(R.string.backup_string)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isJapanese) {
                            "v1 時代の JSON バックアップもそのまま読み込めます。"
                        } else {
                            "Fully compatible with legacy v1 JSON backups."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(onClick = onSaveBackup) {
                            Icon(Icons.Rounded.Save, contentDescription = null)
                            Text("  " + stringResource(R.string.start_backup))
                        }
                        OutlinedButton(onClick = onLoadBackup) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                            Text("  " + stringResource(R.string.load_backup))
                        }
                    }
                }
            }

            // About Section
            SettingsCard(title = if (isJapanese) "アプリについて" else "About") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("MarkdownNote v2.0.0", fontWeight = FontWeight.SemiBold)
                        Text(
                            text = if (isJapanese) "Compose · Material 3 · Glance · Markwon" else "Compose · Material 3 · Glance · Markwon",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = { showLicenses = true }) {
                        Text(if (isJapanese) "ライセンス" else "Licenses")
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    if (showLicenses) {
        AlertDialog(
            onDismissRequest = { showLicenses = false },
            title = { Text("Open Source Licenses") },
            text = {
                Text(
                    text = "Markwon (Apache 2.0)\nPrism4j (MIT)\nJetpack Compose / Glance / Room / DataStore (Apache 2.0)\nDagger Hilt (Apache 2.0)\nGson (Apache 2.0)\nTimber (Apache 2.0)\nandroid-gif-drawable (MIT)\nAndroidSVG (Apache 2.0)",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                TextButton(onClick = { showLicenses = false }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}
