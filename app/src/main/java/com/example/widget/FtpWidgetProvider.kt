package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.core.datastore.SettingsDataStore
import com.example.core.filesystem.LocalFileSystemProvider
import com.example.core.network.FtpServerEngine
import com.example.core.network.FtpServerForegroundService
import com.example.core.security.KeystoreCredentialVault
import com.example.ui.OpenFileDestination
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Quick start/stop toggle for the local Wi-Fi FTP server. */
class FtpWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        appWidgetIds.forEach { updateWidget(context, appWidgetManager, it) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_TOGGLE) {
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    toggleServer(context)
                } finally {
                    pendingResult.finish()
                }
            }
            return
        }
        super.onReceive(context, intent)
    }

    companion object {
        const val ACTION_TOGGLE = "com.example.widget.action.TOGGLE_FTP"

        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            manager.getAppWidgetIds(ComponentName(context, FtpWidgetProvider::class.java))
                .forEach { updateWidget(context, manager, it) }
        }

        fun updateWidget(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val state = FtpServerEngine.state.value
            val views = RemoteViews(context.packageName, R.layout.widget_ftp)
            views.setTextViewText(
                R.id.widget_ftp_status,
                if (state.isRunning) "${state.connectionUrl} • ${state.activeClientsCount} client(s)" else "Stopped - tap Start to begin"
            )
            views.setTextViewText(R.id.widget_ftp_toggle, if (state.isRunning) "Stop" else "Start")
            views.setOnClickPendingIntent(
                R.id.widget_ftp_toggle,
                PendingIntent.getBroadcast(
                    context,
                    widgetId,
                    Intent(context, FtpWidgetProvider::class.java).setAction(ACTION_TOGGLE),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            views.setOnClickPendingIntent(
                R.id.widget_ftp_root,
                WidgetIntents.openDestination(context, OpenFileDestination.NETWORK, widgetId + 10_000)
            )
            manager.updateAppWidget(widgetId, views)
        }

        private suspend fun toggleServer(context: Context) {
            if (FtpServerEngine.state.value.isRunning) {
                runCatching {
                    context.stopService(Intent(context, FtpServerForegroundService::class.java))
                }
            } else {
                val settings = runCatching { SettingsDataStore(context).settingsFlow.first() }.getOrNull()
                val password = runCatching {
                    KeystoreCredentialVault(context).retrieveSecret(settings?.ftpSecretAlias)
                }.getOrNull().orEmpty()
                val primaryPath = runCatching {
                    LocalFileSystemProvider(context).getPrimaryRootDirectory().absolutePath
                }.getOrNull().orEmpty()
                val configuredRoot = settings?.ftpRootPath.orEmpty()
                val rootPath = if (configuredRoot.isBlank() || configuredRoot == primaryPath) "ALL" else configuredRoot

                val anonymous = settings?.ftpAnonymousAllowed ?: false
                if (!anonymous && password.isBlank()) {
                    // No usable credentials yet: open the Network screen instead of
                    // starting a server nobody can log into.
                    runCatching {
                        context.startActivity(Intent(context, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                            putExtra(WidgetIntents.EXTRA_OPEN_DESTINATION, OpenFileDestination.NETWORK.name)
                        })
                    }
                    delay(300)
                    updateAll(context)
                    return
                }

                val serviceIntent = Intent(context, FtpServerForegroundService::class.java).apply {
                    action = FtpServerForegroundService.ACTION_START
                    putExtra(FtpServerForegroundService.EXTRA_PORT, settings?.ftpPort ?: 2121)
                    putExtra(FtpServerForegroundService.EXTRA_PASV_START, settings?.ftpPassivePortStart ?: 50000)
                    putExtra(FtpServerForegroundService.EXTRA_PASV_END, settings?.ftpPassivePortEnd ?: 50050)
                    putExtra(FtpServerForegroundService.EXTRA_ROOT_PATH, rootPath)
                    putExtra(
                        FtpServerForegroundService.EXTRA_USERNAME,
                        settings?.ftpUsername?.trim()?.ifBlank { "openfile" } ?: "openfile"
                    )
                    putExtra(FtpServerForegroundService.EXTRA_PASSWORD, password)
                    putExtra(FtpServerForegroundService.EXTRA_ANONYMOUS, settings?.ftpAnonymousAllowed ?: false)
                    putExtra(FtpServerForegroundService.EXTRA_ALLOW_WRITE, settings?.ftpAllowWrite ?: true)
                    putExtra(FtpServerForegroundService.EXTRA_USE_TLS, settings?.ftpUseExplicitTls ?: false)
                    putExtra(FtpServerForegroundService.EXTRA_TIMEOUT_MIN, settings?.ftpIdleTimeoutMinutes ?: 15)
                }
                val started = runCatching {
                    ContextCompat.startForegroundService(context, serviceIntent)
                }.isSuccess
                if (!started) {
                    // Android may block a background foreground-service start; open the
                    // Network screen so the server can be started from the foreground.
                    runCatching {
                        context.startActivity(Intent(context, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                            putExtra(WidgetIntents.EXTRA_OPEN_DESTINATION, OpenFileDestination.NETWORK.name)
                        })
                    }
                }
            }
            delay(900)
            updateAll(context)
        }
    }
}
